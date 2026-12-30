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
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.cast.CastDevice
import com.aritxonly.bdfun.cast.CastDialog
import com.aritxonly.bdfun.cast.DlnaCaster
import com.aritxonly.bdfun.cast.LocalCastForegroundService
import com.aritxonly.bdfun.cast.LocalCastHttpServer
import com.aritxonly.bdfun.core.application.PipCloseReason
import com.aritxonly.bdfun.core.application.PipWindowHostPort
import com.aritxonly.bdfun.core.application.PipWindowLifecycle
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.resolveLocalVideoAspectRatio
import com.aritxonly.bdfun.core.domain.shouldAutoLandscape
import com.aritxonly.bdfun.design.releaseWindowBrightness
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.playback.LocalVideoPlayerController
import com.aritxonly.bdfun.presentation.localvideo.LocalVideoScreen
import com.aritxonly.bdfun.ui.BackgroundPlayback
import com.aritxonly.bdfun.ui.showToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class LocalVideoSessionState(
    val castDialogVisible: Boolean = false,
    val castHttpUrl: String? = null,
    val castingDevice: CastDevice? = null,
)

class LocalVideoActivity : BdFunActivity() {
    override val managesOrientationOnConfigurationChange = true
    override val managesEdgeToEdge = true

    private lateinit var controller: LocalVideoPlayerController
    private lateinit var castServer: LocalCastHttpServer
    private val sessionState = MutableStateFlow(LocalVideoSessionState())
    private var orientedMediaKey = ""
    private val pipWindow by lazy {
        PipWindowLifecycle(
            owner = this,
            registry = AppGraph.pictureInPicturePages,
            host = object : PipWindowHostPort {
                override val isAlive: Boolean get() = !isFinishing && !isDestroyed
                override fun onPrepareClose(reason: PipCloseReason) {
                    stopCasting(resumeLocal = false)
                    if (::controller.isInitialized) {
                        controller.persistProgress()
                        controller.pause()
                    }
                }
                override fun onFinishForClose(reason: PipCloseReason) {
                    if (reason.removeTask) finishAndRemoveTask() else finish()
                }
            },
        )
    }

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
        pipWindow.onPageCreated()
        controller = LocalVideoPlayerController(this)
        castServer = LocalCastHttpServer(this)
        registerReceiver(castStopReceiver, IntentFilter(LocalCastForegroundService.ACTION_CAST_STOPPED), RECEIVER_NOT_EXPORTED)
        loadFromIntent(intent)
        val settings = AppGraph.settings
        setContent {
            val state by controller.state.collectAsStateWithLifecycle()
            val session by sessionState.collectAsStateWithLifecycle()
            val pipState by pipWindow.state.collectAsStateWithLifecycle()
            val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) openPickedVideo(uri)
            }
            val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) controller.attachExternalSubtitle(uri, queryFileMeta(uri).first)
            }
            LaunchedEffect(state.mediaKey, state.videoWidth, state.videoHeight) {
                applyAutoOrientationIfNeeded(state.mediaKey, state.videoWidth, state.videoHeight)
            }
            LiveRoomTheme(settings) {
                LocalVideoScreen(
                    controller = controller,
                    pipMode = pipState.inPip,
                    castingDeviceName = session.castingDevice?.friendlyName,
                    smartRefreshEnabled = settings.smartRefresh,
                    onBack = {
                        stopCasting(resumeLocal = false)
                        finish()
                    },
                    onPickVideo = { videoPicker.launch(arrayOf("video/*")) },
                    onPickSubtitle = { subtitlePicker.launch(arrayOf("*/*")) },
                    onToggleOrientation = ::toggleOrientation,
                    onEnterPip = ::tryEnterLocalPip,
                    onOpenCast = ::openCastDialog,
                    onStopCast = { stopCasting(resumeLocal = true) },
                )
                CastDialog(
                    visible = session.castDialogVisible,
                    url = session.castHttpUrl,
                    onDismiss = ::dismissCastDialog,
                    onCasted = { device -> onDeviceCasted(device, state.title) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadFromIntent(intent)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) window.releaseWindowBrightness()
        pipWindow.onModeChanged(
            inPictureInPicture = isInPictureInPictureMode,
            isActivityStopped = lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED,
        )
    }

    override fun onStop() {
        window.releaseWindowBrightness()
        if (::controller.isInitialized) {
            controller.persistProgress()
            val casting = sessionState.value.castingDevice != null
            if (!pipWindow.state.value.inPip && !isChangingConfigurations && !casting) controller.pause()
        }
        super.onStop()
    }

    override fun onDestroy() {
        pipWindow.onPageDestroyed()
        try { unregisterReceiver(castStopReceiver) } catch (_: IllegalArgumentException) {}
        val activeDevice = sessionState.value.castingDevice
        if (activeDevice != null) {
            sessionState.update { it.copy(castingDevice = null) }
            sendStopToDevice(activeDevice)
        }
        LocalCastForegroundService.stop(this)
        if (::castServer.isInitialized) castServer.stop()
        window.releaseWindowBrightness()
        if (::controller.isInitialized) controller.release()
        super.onDestroy()
    }

    private fun openPickedVideo(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
        }
        if (sessionState.value.castingDevice != null) stopCasting(resumeLocal = false)
        val (name, size) = queryFileMeta(uri)
        controller.load(uri, name, size)
    }

    private fun loadFromIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: intent?.getParcelableExtra(EXTRA_LOCAL_VIDEO_URI, Uri::class.java) ?: return false
        if (sessionState.value.castingDevice != null) stopCasting(resumeLocal = false)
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
        val url = castServer.currentUrlFor(uri) ?: castServer.start(uri, controller.state.value.title)
        if (url == null) { showToast("请先连接与电视相同的 Wi-Fi"); return }
        sessionState.update { it.copy(castHttpUrl = url, castDialogVisible = true) }
    }

    private fun dismissCastDialog() {
        val keepServer = sessionState.value.castingDevice != null
        sessionState.update {
            it.copy(castDialogVisible = false, castHttpUrl = if (keepServer) it.castHttpUrl else null)
        }
        if (!keepServer && ::castServer.isInitialized) castServer.stop()
    }

    private fun onDeviceCasted(device: CastDevice, title: String) {
        val previous = sessionState.value.castingDevice
        if (previous != null && previous.controlUrl != device.controlUrl) sendStopToDevice(previous)
        sessionState.update { it.copy(castingDevice = device) }
        controller.pause()
        LocalCastForegroundService.start(this, device.friendlyName, title)
    }

    private fun stopCasting(resumeLocal: Boolean) {
        val device = sessionState.value.castingDevice
        sessionState.update { it.copy(castingDevice = null, castDialogVisible = false, castHttpUrl = null) }
        LocalCastForegroundService.stop(this)
        if (::castServer.isInitialized) castServer.stop()
        if (device != null) sendStopToDevice(device)
        if (resumeLocal && ::controller.isInitialized) controller.play()
    }

    private fun sendStopToDevice(device: CastDevice) {
        val appContext = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val caster = DlnaCaster(appContext)
            try { caster.stopPlayback(device) } finally { caster.close() }
        }
    }

    private fun queryFileMeta(uri: Uri): Pair<String?, Long> = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null to -1L
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
            name to size
        } ?: (null to -1L)
    } catch (_: SecurityException) {
        null to -1L
    } catch (_: IllegalArgumentException) {
        null to -1L
    }

    private fun toggleOrientation() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun tryEnterLocalPip() {
        val current = controller.state.value
        val (w, h) = resolveLocalVideoAspectRatio(current.videoWidth, current.videoHeight)
        pipWindow.requestEnter {
            try {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(w, h)).build())
                true
            } catch (_: IllegalStateException) {
                false
            }
        }
    }

    companion object {
        const val EXTRA_LOCAL_VIDEO_URI = "extra_local_video_uri"
    }
}
