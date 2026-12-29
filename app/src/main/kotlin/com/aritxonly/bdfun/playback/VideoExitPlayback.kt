package com.aritxonly.bdfun.playback

import androidx.activity.OnBackPressedCallback
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.domain.shouldContinueOnVideoExit
import com.aritxonly.bdfun.core.domain.shouldDeferPipToSystemAutoEnter
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.ui.BackgroundPlayback

internal enum class VideoExitAction {
    PauseAndFinish,
    EnterPip,
    HandOffAndFinish,
}

internal fun resolveVideoExitAction(
    continueAfterVideoExit: Boolean,
    returningToVideo: Boolean,
    exitVideoControl: Int,
    pipEntered: () -> Boolean,
): VideoExitAction {
    if (!shouldContinueOnVideoExit(continueAfterVideoExit, returningToVideo)) {
        return VideoExitAction.PauseAndFinish
    }
    if (exitVideoControl == 0 && pipEntered()) {
        return VideoExitAction.EnterPip
    }
    return VideoExitAction.HandOffAndFinish
}

/** 统一视频页、直播间与收起态「回首页」的退出编排：续播时在 finish 前预启保活，关闭时立即停播。 */
internal fun androidx.activity.ComponentActivity.applyPlaybackPageExit(
    continueAfterExit: Boolean,
    returningToPlayer: Boolean,
    exitVideoControl: Int,
    pause: () -> Unit,
    enterPip: () -> Boolean,
    onAction: (VideoExitAction, Boolean) -> Unit = { _, _ -> },
    finishAfterExit: () -> Unit = { finish() },
) {
    val willContinue = shouldContinueOnVideoExit(continueAfterExit, returningToPlayer)
    if (willContinue) BackgroundPlayback.startKeepAlive(this)
    val action = resolveVideoExitAction(
        continueAfterVideoExit = continueAfterExit,
        returningToVideo = returningToPlayer,
        exitVideoControl = exitVideoControl,
        pipEntered = enterPip,
    )
    onAction(action, willContinue)
    when (action) {
        VideoExitAction.PauseAndFinish -> {
            BackgroundPlayback.cancelHandOff()
            pause()
            finishAfterExit()
        }
        VideoExitAction.EnterPip -> {
            BackgroundPlayback.cancelHandOff()
        }
        VideoExitAction.HandOffAndFinish -> {
            BackgroundPlayback.requestHandOff()
            finishAfterExit()
        }
    }
}

internal fun resolveReturningToVideoPage(
    hasTransitionParent: Boolean,
    backStackSize: Int,
    intentFromVideoPage: Boolean,
): Boolean = hasTransitionParent || backStackSize > 1 || intentFromVideoPage

internal fun VideoActivity.isReturningToVideoPage(): Boolean = resolveReturningToVideoPage(
    hasTransitionParent = browsing.transitionParent?.get()?.takeUnless { it.isFinishing || it.isDestroyed } != null,
    backStackSize = browsing.stateHolder.state.value.backStack.size,
    intentFromVideoPage = intent?.getBooleanExtra("fromVideoPage", false) == true,
)

internal fun VideoActivity.registerVideoExitBackFallback(onUnhandledBack: () -> Unit) {
    onBackPressedDispatcher.addCallback(
        this,
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                logVideoExitState("systemBackFallback")
                onUnhandledBack()
            }
        },
    )
}

internal fun VideoActivity.logVideoExitState(event: String) {
    LogCollector.record(
        "VIDEO_EXIT",
        "$event bvid=${intent?.getStringExtra("bvid")} " +
            "fromVideoPage=${intent?.getBooleanExtra("fromVideoPage", false) == true} " +
            "finishing=$isFinishing changingConfig=$isChangingConfigurations " +
            "inPip=$isInPictureInPictureMode multiWindow=$isInMultiWindowMode " +
            "continueOnExit=${AppGraph.settings.continueAfterVideoExit} " +
            "bgPlay=${AppGraph.settings.backgroundPlay} " +
            "exitControl=${AppGraph.settings.exitVideoControl} " +
            "backStackSize=${browsing.stateHolder.state.value.backStack.size} " +
            "hasTransitionParent=${browsing.transitionParent?.get() != null} " +
            "handOffRequested=${BackgroundPlayback.shouldHandOff()}",
    )
}

/**
 * 退出视频页：关掉「退出视频页后继续播放」就暂停并关闭；
 * 开着则先在窗口可见时启动后台保活，再按「播放控件」进画中画或交给唱片。
 */
internal fun VideoActivity.applyVideoExitPlayback(pause: () -> Unit) {
    val settings = AppGraph.settings
    applyPlaybackPageExit(
        continueAfterExit = settings.continueAfterVideoExit,
        returningToPlayer = isReturningToVideoPage(),
        exitVideoControl = settings.exitVideoControl,
        pause = pause,
        enterPip = {
            val params = pipHost.latestParams ?: buildFallbackVideoPipParams(this)
            val ok = requestVideoPip(params)
            LogCollector.record("VIDEO_EXIT", "applyVideoExitPlayback pipAttempt ok=$ok")
            ok
        },
        onAction = { action, willContinue ->
            logVideoExitState("applyVideoExitPlayback action=$action willContinue=$willContinue")
        },
    )
}

/**
 * 后台播放开着、且勾了「后台播放默认开启画中画」时，用户离开 App 自动进画中画。
 *
 * 退出视频页（finish）不触发；暂停/播完也不触发，免得小窗里是个停住的画面。
 */
internal fun VideoActivity.handleVideoNewIntent(newIntent: android.content.Intent, currentIntent: android.content.Intent?) {
    // 当前页面本身就是活跃前台播放宿主时，点击超级岛只需回前台，不能用旧快照或切集间隙触发 recreate() 打断播放。
    if (newIntent.getBooleanExtra(com.aritxonly.bdfun.ui.BackgroundPlaybackService.EXTRA_FROM_PLAYBACK_CAPSULE, false) &&
        BackgroundPlayback.ownsForeground(this)
    ) {
        return
    }
    val prevVideo = browsing.stateHolder.state.value.current?.video
    val prevBvid = prevVideo?.bvid?.takeIf { it.isNotBlank() } ?: currentIntent?.getStringExtra("bvid")
    val intentRoute = com.aritxonly.bdfun.handoff.resolveVideoHandoffRoute(
        newIntent,
        com.aritxonly.bdfun.navigation.readRouteIntent(newIntent) as? com.aritxonly.bdfun.core.navigation.Route.Video,
    )
    val capsuleTarget = com.aritxonly.bdfun.ui.BackgroundPlaybackService.resolveLiveCapsuleRoute(newIntent, intentRoute)
    if (capsuleTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Live) {
        startActivity(
            android.content.Intent(this, com.aritxonly.bdfun.LiveRoomActivity::class.java)
                .putExtra(com.aritxonly.bdfun.LiveRoomActivity.EXTRA_ROOM_ID, capsuleTarget.roomId),
        )
        return
    }
    val nextRoute = (capsuleTarget as com.aritxonly.bdfun.ui.LiveCapsuleTarget.Video).route
    val nextBvid = nextRoute?.bvid?.takeIf { it.isNotBlank() } ?: newIntent.getStringExtra("bvid")
    val nextAid = nextRoute?.aid ?: newIntent.getLongExtra("aid", 0L)
    val switchesVideo = (!nextBvid.isNullOrBlank() && nextBvid != prevBvid) ||
        (nextBvid.isNullOrBlank() && nextAid > 0L && nextAid != (prevVideo?.aid ?: 0L))
    val detachedSameVideo = !nextBvid.isNullOrBlank() && BackgroundPlayback.matchesDetachedVideo(nextBvid)
    if (switchesVideo && !detachedSameVideo) BackgroundPlayback.stopDetached()
    if (switchesVideo || detachedSameVideo) recreate()
}

internal fun VideoActivity.tryEnterBackgroundPip() {
    val settings = AppGraph.settings
    if (!settings.backgroundPlay || !settings.backgroundPip) return
    if (isFinishing || isInPictureInPictureMode) return
    val session = BackgroundPlayback.state.value
    if (!BackgroundPlayback.ownsForeground(this) || !session.active ||
        !session.playback.playWhenReady || session.playback.ended) return
    val params = pipHost.latestParams ?: buildFallbackVideoPipParams(this)
    // 系统已声明跟手自动进小窗时不再手动请求，否则会打断系统的缩窗动画。
    if (shouldDeferPipToSystemAutoEnter(params.isAutoEnterEnabled)) return
    requestVideoPip(params)
}
