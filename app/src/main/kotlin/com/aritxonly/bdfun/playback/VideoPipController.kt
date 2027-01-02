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

import java.util.UUID

private const val VIDEO_PIP_SEEK_STEP_MS = 10_000L

internal data class VideoPipActionIds(val rewind: String, val togglePlay: String, val forward: String) {
    companion object {
        fun forInstance(token: String = UUID.randomUUID().toString()): VideoPipActionIds = VideoPipActionIds(
            rewind = "com.aritxonly.bdfun.action.VIDEO_PIP_REWIND.$token",
            togglePlay = "com.aritxonly.bdfun.action.VIDEO_PIP_TOGGLE_PLAY.$token",
            forward = "com.aritxonly.bdfun.action.VIDEO_PIP_FORWARD.$token",
        )
    }
}

internal fun dispatchVideoPipAction(
    ids: VideoPipActionIds,
    receivedAction: String?,
    onRewind: () -> Unit,
    onTogglePlay: () -> Unit,
    onForward: () -> Unit,
) {
    when (receivedAction) {
        ids.rewind -> onRewind()
        ids.togglePlay -> onTogglePlay()
        ids.forward -> onForward()
    }
}

/** 普通视频页 PiP 参数与小窗内控制动作（快退 10s / 播停 / 快进 10s）宿主，按 Activity 实例隔离广播。 */
internal class VideoPipHost : DefaultLifecycleObserver {
    var latestParams: PictureInPictureParams? = null
    var onTogglePlay: (() -> Unit)? = null
    var onRewind: (() -> Unit)? = null
    var onForward: (() -> Unit)? = null

    val actionIds: VideoPipActionIds = VideoPipActionIds.forInstance()

    private var hostActivity: ComponentActivity? = null
    private var receiverRegistered = false

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val activity = hostActivity ?: return
            if (!com.aritxonly.bdfun.ui.BackgroundPlayback.ownsForeground(activity)) return
            dispatchVideoPipAction(
                ids = actionIds,
                receivedAction = intent?.action,
                onRewind = { onRewind?.invoke() },
                onTogglePlay = { onTogglePlay?.invoke() },
                onForward = { onForward?.invoke() },
            )
        }
    }

    fun attach(activity: ComponentActivity) {
        if (hostActivity === activity) return
        hostActivity = activity
        activity.lifecycle.addObserver(this)
    }

    fun ensureReceiverRegistered(): Boolean {
        val activity = hostActivity ?: return false
        if (receiverRegistered) return true
        val filter = IntentFilter().apply {
            addAction(actionIds.rewind)
            addAction(actionIds.togglePlay)
            addAction(actionIds.forward)
        }
        return runCatching {
            ContextCompat.registerReceiver(activity, actionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
            true
        }.getOrDefault(false)
    }

    private fun releaseReceiver() {
        val activity = hostActivity ?: return
        if (!receiverRegistered) return
        receiverRegistered = false
        runCatching { activity.unregisterReceiver(actionReceiver) }
    }

    override fun onStop(owner: LifecycleOwner) {
        releaseReceiver()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        releaseReceiver()
        hostActivity = null
    }

    fun actionsReady(): Boolean = receiverRegistered || ensureReceiverRegistered()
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
    actionIds: VideoPipActionIds? = null,
): PictureInPictureParams {
    val ar = resolveVideoPipAspectRatio(videoWidth, videoHeight)
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(ar.numerator, ar.denominator))
    if (actionIds != null) {
        builder.setActions(buildVideoPipActions(context, playing, actionIds))
    }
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
        actionIds = null,
    )

internal fun readViewVisibleRect(view: View?): Rect? {
    if (view == null || !view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return null
    val rect = Rect()
    return if (view.getGlobalVisibleRect(rect) && !rect.isEmpty) rect else null
}

private fun buildVideoPipActions(
    context: Context,
    playing: Boolean,
    actionIds: VideoPipActionIds,
): List<RemoteAction> {
    val rewindAction = createPipRemoteAction(
        context = context,
        requestCode = 4201,
        action = actionIds.rewind,
        iconRes = R.drawable.ic_pip_rewind_10,
        title = "快退10秒",
        description = "视频快退 10 秒",
    )
    val playAction = createPipRemoteAction(
        context = context,
        requestCode = 4202,
        action = actionIds.togglePlay,
        iconRes = if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
        title = if (playing) "暂停" else "播放",
        description = if (playing) "暂停视频" else "继续播放",
    )
    val forwardAction = createPipRemoteAction(
        context = context,
        requestCode = 4203,
        action = actionIds.forward,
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
        val owned = com.aritxonly.bdfun.ui.BackgroundPlayback.ownsForeground(activity)
        val ids = if (owned && activity.pipHost.actionsReady()) activity.pipHost.actionIds else null
        val params = buildVideoPipParams(
            context = activity,
            playing = intentPlaying,
            autoEnter = autoEnter,
            videoWidth = telemetry.videoWidth,
            videoHeight = telemetry.videoHeight,
            title = media.title,
            subtitle = media.author,
            sourceRect = readViewVisibleRect(videoOutput?.view),
            actionIds = ids,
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
