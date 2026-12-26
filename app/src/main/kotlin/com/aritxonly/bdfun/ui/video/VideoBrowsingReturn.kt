package com.aritxonly.bdfun.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Rect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.discardTransitionParents
import com.aritxonly.bdfun.finishBrowsingReplacement
import com.aritxonly.bdfun.returnToTransitionParent
import com.aritxonly.bdfun.VideoBrowsingHandoff
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.feature.video.application.VideoReturnAnchor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal fun captureVideoReturnAnchor(
    activity: VideoActivity, sourceKey: String, bounds: Rect, list: LazyListState,
): VideoReturnAnchor? {
    if (bounds.isEmpty) return null
    val window = activity.windowManager.currentWindowMetrics.bounds
    return VideoReturnAnchor(
        sourceKey, bounds.left, bounds.top, bounds.right, bounds.bottom,
        activity.display?.rotation ?: -1, window.width(), window.height(),
        list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset,
    )
}

@Composable
internal fun rememberBrowsingDetailList(video: VideoItem, anchor: VideoReturnAnchor?): LazyListState =
    key(video.bvid, video.aid) {
        val list = rememberLazyListState(anchor?.firstItem ?: 0, anchor?.itemOffset ?: 0)
        LaunchedEffect(list, anchor) {
            if (anchor == null) return@LaunchedEffect
            // 相关推荐异步填入时，初始索引可能已被短列表夹到顶部。
            val ready = withTimeoutOrNull(1200L) {
                snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > anchor.firstItem }
            }
            if (ready != null && !list.isScrollInProgress) {
                list.scrollToItem(anchor.firstItem, anchor.itemOffset)
            }
        }
        list
    }

internal fun logVideoBackAction(
    log: (String, String) -> Unit,
    path: String,
    bvid: String,
    nextIsNull: Boolean,
    returning: Boolean,
    backStackSize: Int,
    openedFromVideoPage: Boolean,
    hasTransitionParent: Boolean,
) {
    log(
        "VIDEO_EXIT",
        "$path bvid=$bvid nextIsNull=$nextIsNull returning=$returning " +
            "backStackSize=$backStackSize openedFromVideoPage=$openedFromVideoPage " +
            "hasTransitionParent=$hasTransitionParent",
    )
}

@Composable
internal fun BindVideoBrowsingBackHandlers(
    theaterBackEnabled: Boolean,
    onExitTheater: () -> Unit,
    multiWindowFallbackEnabled: Boolean,
    exitLog: ((String, String) -> Unit)?,
    bvid: String,
    backStackSize: Int,
    onBack: () -> Unit,
) {
    androidx.activity.compose.BackHandler(enabled = multiWindowFallbackEnabled) {
        exitLog?.invoke("VIDEO_EXIT", "multiWindowBackFallback bvid=$bvid backStackSize=$backStackSize")
        onBack()
    }
    androidx.activity.compose.BackHandler(enabled = theaterBackEnabled) {
        onExitTheater()
    }
}

internal fun resolveReturnedFromVideoPageExtra(
    snapshotBackStackSize: Int,
    hasTransitionParent: Boolean,
    rootFromVideoPage: Boolean,
): Boolean =
    if (snapshotBackStackSize <= 1 && !hasTransitionParent) rootFromVideoPage
    else true

/**
 * Replacement launch via [finishBrowsingReplacement] discards all [transitionParent] activities,
 * so the replacement activity must never inherit a stale parent-video expectation from them.
 */
internal fun resolveSystemReturnFromVideoPageExtra(
    snapshotBackStackSize: Int,
    rootFromVideoPage: Boolean,
): Boolean = resolveReturnedFromVideoPageExtra(
    snapshotBackStackSize = snapshotBackStackSize,
    hasTransitionParent = false,
    rootFromVideoPage = rootFromVideoPage,
)

internal fun navigateBackInVideoSession(
    activity: VideoActivity?, snapshot: VideoBrowsingState,
    log: (String, String) -> Unit = { _, _ -> }, fallback: () -> Unit,
) {
    val anchor = if (activity != null) snapshot.restoredAnchor?.takeIf { it.matchesWindow(activity) } else null
    log(
        "VIDEO_EXIT",
        "navigateBackInVideoSession bvid=${snapshot.current?.video?.bvid} " +
            "backStackSize=${snapshot.backStack.size} hasAnchor=${anchor != null} " +
            "activityFromVideoPage=${activity?.intent?.getBooleanExtra("fromVideoPage", false) == true} " +
            "hasTransitionParent=${activity?.browsing?.transitionParent?.get() != null}",
    )
    if (activity == null || activity.isInPictureInPictureMode || activity.isFinishing) {
        log("VIDEO_EXIT", "navigateBackInVideoSession->earlyFallback")
        fallback()
        return
    }
    if (anchor != null && activity.returnToTransitionParent(snapshot)) {
        log("VIDEO_EXIT", "navigateBackInVideoSession->returnToTransitionParent")
        return
    }
    val systemReturn = {
        val rootFromVideo = activity.intent?.getBooleanExtra("rootFromVideoPage", false) == true
        val nextFromVideo = resolveSystemReturnFromVideoPageExtra(snapshot.backStack.size, rootFromVideo)
        val destination = Intent(activity, VideoActivity::class.java).apply {
            activity.intent?.extras?.let { putExtras(it) }
            if (nextFromVideo) putExtra("fromVideoPage", true) else removeExtra("fromVideoPage")
            VideoBrowsingHandoff.attach(this, snapshot.copy(restoredAnchor = anchor))
        }
        log(
            "VIDEO_EXIT",
            "navigateBackInVideoSession->systemReturn copiedFromVideoPage=${destination.getBooleanExtra("fromVideoPage", false)} rootFromVideo=$rootFromVideo",
        )
        try {
            activity.startActivity(destination)
            activity.finishBrowsingReplacement()
        } catch (_: ActivityNotFoundException) {
            fallback()
        }
    }
    systemReturn()
}

private fun VideoReturnAnchor.matchesWindow(activity: VideoActivity): Boolean {
    val viewport = activity.windowManager.currentWindowMetrics.bounds
    return rotation == (activity.display?.rotation ?: -1) &&
        windowWidth == viewport.width() && windowHeight == viewport.height()
}
