package com.aritxonly.bdfun.playback

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.domain.SettingsRepository
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.core.domain.resolveVideoPipAspectRatio
import com.aritxonly.bdfun.core.domain.shouldAutoEnterVideoPip
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import com.aritxonly.bdfun.ui.VideoMediaInput
import com.aritxonly.bdfun.ui.VideoPlayerUiStateHolder
import com.aritxonly.bdfun.ui.findHostActivity

internal const val ACTION_VIDEO_PIP_REWIND = "com.aritxonly.bdfun.action.VIDEO_PIP_REWIND"
internal const val ACTION_VIDEO_PIP_TOGGLE_PLAY = "com.aritxonly.bdfun.action.VIDEO_PIP_TOGGLE_PLAY"
internal const val ACTION_VIDEO_PIP_FORWARD = "com.aritxonly.bdfun.action.VIDEO_PIP_FORWARD"

private const val VIDEO_PIP_SEEK_STEP_MS = 10_000L

/** 普通视频页 PiP 参数与小窗内控制动作（快退 10s / 播停 / 快进 10s）宿主。 */
internal class VideoPipHost : DefaultLifecycleObserver {
    var latestParams: PictureInPictureParams? = null
    var onTogglePlay: (() -> Unit)? = null
    var onRewind: (() -> Unit)? = null
    var onForward: (() -> Unit)? = null

    private var hostActivity: ComponentActivity? = null
    private var receiverRegistered = false

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_VIDEO_PIP_REWIND -> onRewind?.invoke()
                ACTION_VIDEO_PIP_TOGGLE_PLAY -> onTogglePlay?.invoke()
                ACTION_VIDEO_PIP_FORWARD -> onForward?.invoke()
            }
        }
    }

    fun attach(activity: ComponentActivity) {
        if (hostActivity === activity) return
        hostActivity = activity
        activity.lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        val activity = hostActivity ?: return
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_VIDEO_PIP_REWIND)
            addAction(ACTION_VIDEO_PIP_TOGGLE_PLAY)
            addAction(ACTION_VIDEO_PIP_FORWARD)
        }
        ContextCompat.registerReceiver(activity, actionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    override fun onStop(owner: LifecycleOwner) {
        val activity = hostActivity ?: return
        if (!receiverRegistered) return
        runCatching { activity.unregisterReceiver(actionReceiver) }
        receiverRegistered = false
    }
}

internal fun buildVideoPipParams(
    context: Context,
    playing: Boolean,
    autoEnter: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    title: String,
    subtitle: String,
    sourceRect: Rect?,
): PictureInPictureParams {
    val ar = resolveVideoPipAspectRatio(videoWidth, videoHeight)
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(ar.numerator, ar.denominator))
        .setActions(buildVideoPipActions(context, playing))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
        builder.setSeamlessResizeEnabled(true)
    }
    if (sourceRect != null && !sourceRect.isEmpty) {
        builder.setSourceRectHint(sourceRect)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        if (title.isNotBlank()) builder.setTitle(title)
        if (subtitle.isNotBlank()) builder.setSubtitle(subtitle)
    }
    return builder.build()
}

internal fun buildFallbackVideoPipParams(context: Context): PictureInPictureParams =
    buildVideoPipParams(
        context = context,
        playing = true,
        autoEnter = false,
        videoWidth = 16,
        videoHeight = 9,
        title = "",
        subtitle = "",
        sourceRect = null,
    )

internal fun readViewVisibleRect(view: View?): Rect? {
    if (view == null || !view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return null
    val rect = Rect()
    return if (view.getGlobalVisibleRect(rect) && !rect.isEmpty) rect else null
}

private fun buildVideoPipActions(context: Context, playing: Boolean): List<RemoteAction> {
    val rewindAction = createPipRemoteAction(
        context = context,
        requestCode = 4201,
        action = ACTION_VIDEO_PIP_REWIND,
        iconRes = R.drawable.ic_pip_rewind_10,
        title = "快退10秒",
        description = "视频快退 10 秒",
    )
    val playAction = createPipRemoteAction(
        context = context,
        requestCode = 4202,
        action = ACTION_VIDEO_PIP_TOGGLE_PLAY,
        iconRes = if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
        title = if (playing) "暂停" else "播放",
        description = if (playing) "暂停视频" else "继续播放",
    )
    val forwardAction = createPipRemoteAction(
        context = context,
        requestCode = 4203,
        action = ACTION_VIDEO_PIP_FORWARD,
        iconRes = R.drawable.ic_pip_forward_10,
        title = "快进10秒",
        description = "视频快进 10 秒",
    )
    return listOf(rewindAction, playAction, forwardAction)
}

private fun createPipRemoteAction(
    context: Context,
    requestCode: Int,
    action: String,
    iconRes: Int,
    title: String,
    description: String,
): RemoteAction {
    val pending = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(action).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return RemoteAction(Icon.createWithResource(context, iconRes), title, description, pending)
}

@Composable
internal fun BindVideoPipParams(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    ui: VideoPlayerUiStateHolder,
    settings: SettingsRepository,
) {
    val activity = LocalContext.current.findHostActivity() as? VideoActivity ?: return
    val playbackState by playback.state.collectAsStateWithLifecycle()
    val telemetry by playback.telemetry.collectAsStateWithLifecycle()
    val videoOutput by ui.playerViewRef
    val audioOnly by ui.fsAudioOnly
    var boundsTick by remember { mutableIntStateOf(0) }

    DisposableEffect(videoOutput) {
        val view = videoOutput?.view
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> boundsTick++ }
        view?.addOnLayoutChangeListener(listener)
        onDispose { view?.removeOnLayoutChangeListener(listener) }
    }

    DisposableEffect(activity, playback) {
        val host = activity.pipHost
        host.onTogglePlay = {
            toggleVideoPipPlayback(playback)
        }
        host.onRewind = {
            val target = (playback.currentPositionMs() - VIDEO_PIP_SEEK_STEP_MS).coerceAtLeast(0L)
            playback.seekTo(target)
        }
        host.onForward = {
            val duration = playback.state.value.durationMs
            val target = playback.currentPositionMs() + VIDEO_PIP_SEEK_STEP_MS
            playback.seekTo(if (duration > 0L) target.coerceAtMost(duration) else target)
        }
        onDispose {
            host.onTogglePlay = null
            host.onRewind = null
            host.onForward = null
        }
    }

    val intentPlaying = playbackIntentIsPlaying(playbackState.ended, playbackState.playWhenReady)
    LaunchedEffect(
        activity,
        intentPlaying,
        playbackState.ended,
        telemetry.videoWidth,
        telemetry.videoHeight,
        media.title,
        media.author,
        settings.backgroundPlay,
        settings.backgroundPip,
        audioOnly,
        videoOutput,
        boundsTick,
    ) {
        val autoEnter = shouldAutoEnterVideoPip(
            backgroundPlay = settings.backgroundPlay,
            backgroundPip = settings.backgroundPip,
            audioOnly = audioOnly,
            playing = intentPlaying,
            ended = playbackState.ended,
        )
        val params = buildVideoPipParams(
            context = activity,
            playing = intentPlaying,
            autoEnter = autoEnter,
            videoWidth = telemetry.videoWidth,
            videoHeight = telemetry.videoHeight,
            title = media.title,
            subtitle = media.author,
            sourceRect = readViewVisibleRect(videoOutput?.view),
        )
        activity.pipHost.latestParams = params
        runCatching { activity.setPictureInPictureParams(params) }
    }
}

internal enum class VideoPipToggleAction { Pause, Play, ReplayFromStart }

internal fun resolveVideoPipToggleAction(ended: Boolean, playWhenReady: Boolean): VideoPipToggleAction = when {
    ended -> VideoPipToggleAction.ReplayFromStart
    playbackIntentIsPlaying(ended, playWhenReady) -> VideoPipToggleAction.Pause
    else -> VideoPipToggleAction.Play
}

private fun toggleVideoPipPlayback(playback: VideoPlaybackPlatform) {
    val st = playback.state.value
    when (resolveVideoPipToggleAction(st.ended, st.playWhenReady)) {
        VideoPipToggleAction.ReplayFromStart -> {
            playback.seekTo(0L)
            playback.play()
        }
        VideoPipToggleAction.Pause -> playback.pause()
        VideoPipToggleAction.Play -> playback.play()
    }
}
