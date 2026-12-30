package com.aritxonly.bdfun.playback

import androidx.activity.OnBackPressedCallback
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.ui.BackgroundPlayback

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
    val routeBvid = (intent?.let { readRouteIntent(it) } as? Route.Video)
        ?.bvid?.takeIf { it.isNotBlank() }
    LogCollector.record(
        "VIDEO_EXIT",
        "$event bvid=${routeBvid ?: intent?.getStringExtra("bvid")} " +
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

internal fun VideoActivity.handleVideoNewIntent(
    newIntent: android.content.Intent,
    currentIntent: android.content.Intent?,
) {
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
        startActivity(createRouteIntent(this, Route.LiveRoom(roomId = capsuleTarget.roomId)))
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
