package com.aritxonly.bdfun

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.domain.update.AppVersion
import com.aritxonly.bdfun.core.domain.update.UpdateDownloadMode
import com.aritxonly.bdfun.core.domain.update.UpdateDownloadState
import com.aritxonly.bdfun.feature.update.application.UpdateStateHolder
import com.aritxonly.bdfun.infra.bili.HttpClients
import com.aritxonly.bdfun.infra.bili.update.GithubUpdateRepository
import com.aritxonly.bdfun.infra.storage.update.UpdateApkInstaller
import com.aritxonly.bdfun.infra.storage.update.UpdateDownloader
import com.aritxonly.bdfun.infra.storage.update.UpdateInstallResult
import com.aritxonly.bdfun.presentation.update.UpdatePage
import com.aritxonly.bdfun.presentation.update.UpdatePageActions
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Activity 和设置右栏共用同一页面装配，安装权限回调仍由所在 Activity 持有。 */
@Composable
internal fun UpdateScreenRoute(
    forced: Boolean = false,
    initialForceMessage: String = "",
    onForcedChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val settings = AppGraph.settings
    val controller = remember {
        UpdateStateHolder(
            GithubUpdateRepository(),
            AppVersion(BuildConfig.VERSION_NAME.removeSuffix("-debug"), BuildConfig.VERSION_CODE),
        )
    }
    val downloadClient = rememberUpdateDownloadClient()
    val downloader = remember(downloadClient) { UpdateDownloader(context.applicationContext, downloadClient) }
    val state by controller.state.collectAsStateWithLifecycle()
    val download by downloader.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val launchInstall = rememberUpdateInstallerLauncher()
    var lastAutoInstalledPath by remember { mutableStateOf<String?>(null) }
    val startDownload: (UpdateDownloadMode) -> Unit = { mode ->
        controller.state.value.release?.let {
            lastAutoInstalledPath = null
            downloader.start(scope, it, controller.state.value.mirrorPrefixes, mode)
        }
    }
    LaunchedEffect(download) {
        val ready = download as? UpdateDownloadState.ReadyToInstall ?: return@LaunchedEffect
        if (lastAutoInstalledPath != ready.filePath) {
            lastAutoInstalledPath = ready.filePath
            launchInstall(ready.filePath)
        }
    }
    var autoCheckUpdate by remember { mutableStateOf(settings.autoCheckUpdate) }
    BindForceUpdateCacheSync(context, state)
    val effectiveForced = if (state.checked && state.error == null) state.forced else forced
    val effectiveForceMessage = state.forceMessage.ifBlank { initialForceMessage }
    LaunchedEffect(effectiveForced) { onForcedChanged(effectiveForced) }
    BackHandler(enabled = state.history || effectiveForced) {
        if (state.history) controller.showHistory(false)
    }
    LaunchedEffect(Unit) { controller.check() }
    val actions = UpdatePageActions(
        onCheck = { scope.launch { controller.check() } },
        onDownload = { startDownload(state.downloadMode) },
        onRetryDirect = {
            controller.setDownloadMode(UpdateDownloadMode.DIRECT_GITHUB)
            startDownload(UpdateDownloadMode.DIRECT_GITHUB)
        },
        onCancelDownload = { downloader.cancel() },
        onInstall = { (download as? UpdateDownloadState.ReadyToInstall)?.let { launchInstall(it.filePath) } },
        onSelectDownloadMode = { controller.setDownloadMode(it) },
        onHistory = {
            controller.showHistory(!state.history)
            if (!state.history && state.releases.isEmpty()) scope.launch { controller.check() }
        },
        onBrowser = { url -> openExternalUrl(context, url) },
        onAutoCheckUpdateChange = { enabled ->
            autoCheckUpdate = enabled
            settings.autoCheckUpdate = enabled
        },
    )
    UpdatePage(
        current = BuildConfig.VERSION_NAME,
        state = state.copy(
            force = state.force.copy(forced = effectiveForced, message = effectiveForceMessage),
        ),
        download = download,
        actions = actions,
        animationsEnabled = settings.animationsEnabled,
        autoCheckUpdate = autoCheckUpdate,
    )
}

@Composable
private fun rememberUpdateDownloadClient() = remember {
    HttpClients.base.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@Composable
private fun BindForceUpdateCacheSync(
    context: android.content.Context,
    state: com.aritxonly.bdfun.feature.update.application.UpdateUiState,
) {
    LaunchedEffect(state.checked, state.error, state.forced, state.minSupportedVersion) {
        if (!state.checked || state.error != null) return@LaunchedEffect
        val minVer = state.minSupportedVersion
        if (state.forced && minVer != null) {
            UpdateEnforcementStore.persist(context, minVer.code, minVer.name, state.forceMessage)
        } else {
            UpdateEnforcementStore.clear(context)
        }
    }
}

@Composable
private fun rememberUpdateInstallerLauncher(): (String) -> Unit {
    val context = LocalContext.current
    var pendingInstallPath by remember { mutableStateOf<String?>(null) }
    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val path = pendingInstallPath ?: return@rememberLauncherForActivityResult
        pendingInstallPath = null
        if (context.packageManager.canRequestPackageInstalls()) {
            val res = UpdateApkInstaller.install(context, path)
            if (res is UpdateInstallResult.Failed) Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "需要允许「安装未知应用」权限后才能安装更新", Toast.LENGTH_SHORT).show()
        }
    }
    return { path ->
        when (val result = UpdateApkInstaller.install(context, path)) {
            UpdateInstallResult.Launched -> Unit
            is UpdateInstallResult.NeedsPermission -> {
                pendingInstallPath = path
                Toast.makeText(context, "请开启「允许安装未知应用」以完成更新", Toast.LENGTH_SHORT).show()
                try {
                    unknownSourcesLauncher.launch(result.settingsIntent)
                } catch (_: Exception) {
                    pendingInstallPath = null
                    Toast.makeText(context, "无法打开安装权限设置页", Toast.LENGTH_SHORT).show()
                }
            }
            is UpdateInstallResult.Failed -> Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        }
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
    }
}
