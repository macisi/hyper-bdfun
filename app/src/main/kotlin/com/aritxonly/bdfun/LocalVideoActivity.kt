package com.aritxonly.bdfun

import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.aritxonly.bdfun.cast.CastDevice
import com.aritxonly.bdfun.cast.CastDialog
import com.aritxonly.bdfun.cast.DlnaCaster
import com.aritxonly.bdfun.cast.LocalCastForegroundService
import com.aritxonly.bdfun.cast.LocalCastHttpServer
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.resolveLocalVideoAspectRatio
import com.aritxonly.bdfun.core.domain.shouldAutoLandscape
import com.aritxonly.bdfun.design.releaseWindowBrightness
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.playback.LocalVideoPlayerController
import com.aritxonly.bdfun.presentation.localvideo.LocalVideoScreen
import com.aritxonly.bdfun.ui.BackgroundPlayback
import com.aritxonly.bdfun.ui.showToast
import kotlinx.coroutines.launch

class LocalVideoActivity : BdFunActivity() {
    override val managesOrientationOnConfigurationChange = true
    override val managesEdgeToEdge = true

    private lateinit var controller: LocalVideoPlayerController
    private lateinit var castServer: LocalCastHttpServer
    private var pipMode by mutableStateOf(false)
    private var castDialogVisible by mutableStateOf(false)
    private var castHttpUrl by mutableStateOf<String?>(null)
    private var castingDevice by mutableStateOf<CastDevice?>(null)
    private var launchedAutoPicker = false
    private var orientedMediaKey = ""

    private val castStopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == LocalCastForegroundService.ACTION_CAST_STOPPED) stopCasting(resumeLocal = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyHyperEdgeToEdge(darkStatusBar = true, darkNavigationBar = true)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        BackgroundPlayback.stopDetached()
        AppGraph.pictureInPicturePages.closeOthers(this)
        controller = LocalVideoPlayerController(this)
        castServer = LocalCastHttpServer(this)
        registerReceiver(castStopReceiver, IntentFilter(LocalCastForegroundService.ACTION_CAST_STOPPED), RECEIVER_NOT_EXPORTED)
        val hasInitialMedia = loadFromIntent(intent)
        val settings = AppGraph.settings
        setContent {
            val state by controller.state.collectAsStateWithLifecycle()
            val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) openPickedVideo(uri)
            }
            val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) controller.attachExternalSubtitle(uri, queryFileMeta(uri).first)
            }
            LaunchedEffect(hasInitialMedia) {
                if (!hasInitialMedia && !launchedAutoPicker && savedInstanceState == null) {
                    launchedAutoPicker = true
                    videoPicker.launch(arrayOf("video/*"))
                }
            }
            LaunchedEffect(state.mediaKey, state.videoWidth, state.videoHeight) {
                applyAutoOrientationIfNeeded(state.mediaKey, state.videoWidth, state.videoHeight)
            }
            LiveRoomTheme(settings) {
                LocalVideoScreen(
                    controller = controller,
                    pipMode = pipMode,
                    castingDeviceName = castingDevice?.friendlyName,
                    smartRefreshEnabled = settings.smartRefresh,
                    onBack = { finish() },
                    onPickVideo = { videoPicker.launch(arrayOf("video/*")) },
                    onPickSubtitle = { subtitlePicker.launch(arrayOf("*/*")) },
                    onToggleOrientation = ::toggleOrientation,
                    onEnterPip = ::tryEnterLocalPip,
                    onOpenCast = ::openCastDialog,
                    onStopCast = { stopCasting(resumeLocal = true) },
                )
                CastDialog(
                    visible = castDialogVisible,
                    url = castHttpUrl,
                    onDismiss = {
                        castDialogVisible = false
                        if (castingDevice == null) {
                            castServer.stop()
                            castHttpUrl = null
                        }
                    },
                    onCasted = { device ->
                        castingDevice = device
                        controller.pause()
                        LocalCastForegroundService.start(this@LocalVideoActivity, device.friendlyName, state.title)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadFromIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::controller.isInitialized && controller.state.value.playing && !isInPictureInPictureMode && castingDevice == null) {
            tryEnterLocalPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
    }

    override fun onStop() {
        if (::controller.isInitialized) {
            controller.persistProgress()
            if (!isInPictureInPictureMode && !isChangingConfigurations && castingDevice == null) controller.pause()
        }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(castStopReceiver) }
        LocalCastForegroundService.stop(this)
        if (::castServer.isInitialized) castServer.stop()
        window.releaseWindowBrightness()
        if (::controller.isInitialized) controller.release()
        super.onDestroy()
    }

    private fun openPickedVideo(uri: Uri) {
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        if (castingDevice != null) stopCasting(resumeLocal = false)
        val (name, size) = queryFileMeta(uri)
        controller.load(uri, name, size)
    }

    private fun loadFromIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: intent?.getParcelableExtra(EXTRA_LOCAL_VIDEO_URI, Uri::class.java) ?: return false
        if (castingDevice != null) stopCasting(resumeLocal = false)
        val (name, size) = queryFileMeta(uri)
        controller.load(uri, name, size)
        return true
    }

    private fun applyAutoOrientationIfNeeded(mediaKey: String, width: Int, height: Int) {
        if (mediaKey.isBlank() || mediaKey == orientedMediaKey) return
        val autoLandscape = shouldAutoLandscape(width, height, isTabletDevice(resources.configuration.smallestScreenWidthDp)) ?: return
        orientedMediaKey = mediaKey
        requestedOrientation = if (autoLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun openCastDialog() {
        val uri = controller.currentMediaUri() ?: run { showToast("当前没有可投屏的视频"); return }
        val url = castServer.start(uri, controller.state.value.title)
        if (url == null) { showToast("请先连接与电视相同的 Wi-Fi"); return }
        castHttpUrl = url
        castDialogVisible = true
    }

    private fun stopCasting(resumeLocal: Boolean) {
        val device = castingDevice
        castingDevice = null
        castDialogVisible = false
        castHttpUrl = null
        LocalCastForegroundService.stop(this)
        if (::castServer.isInitialized) castServer.stop()
        if (device != null) {
            lifecycleScope.launch {
                val caster = DlnaCaster(applicationContext)
                try { caster.stopPlayback(device) } finally { caster.close() }
            }
        }
        if (resumeLocal && ::controller.isInitialized) controller.play()
    }

    private fun queryFileMeta(uri: Uri): Pair<String?, Long> = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null to -1L
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
            name to size
        } ?: (null to -1L)
    }.getOrDefault(null to -1L)

    private fun toggleOrientation() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun tryEnterLocalPip() {
        val current = controller.state.value
        val (w, h) = resolveLocalVideoAspectRatio(current.videoWidth, current.videoHeight)
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(w, h)).build())
        }
    }

    companion object {
        const val EXTRA_LOCAL_VIDEO_URI = "extra_local_video_uri"
    }
}
