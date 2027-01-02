package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigation.commentVideoRoute
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.videoRoute
import com.aritxonly.bdfun.core.model.video.VideoDimension
import android.content.Context
import android.content.Intent
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.bdfun.ui.teakTapHaptic

/** 页面跳转集中在这里：全部走独立 Activity（系统过渡 + 系统返回栈）。 */
fun navigateToSettings(context: Context) {
    context.startActivity(Intent(context, SettingsActivity::class.java))
}

fun navigateToLibrary(context: Context) {
    context.startActivity(Intent(context, LibraryActivity::class.java))
}

fun navigateToHistory(context: Context) {
    context.startActivity(Intent(context, HistoryActivity::class.java))
}

fun navigateToWatchLater(context: Context) {
    context.startActivity(Intent(context, WatchLaterActivity::class.java))
}

fun navigateToCache(context: Context) {
    context.startActivity(Intent(context, CacheActivity::class.java))
}

fun navigateToMessages(context: Context) {
    context.startActivity(Intent(context, MessageActivity::class.java))
}

fun navigateToMessageFeed(context: Context, kind: String) {
    context.startActivity(createRouteIntent(context, Route.MessageDetail(kind)))
}

fun navigateToLogin(context: Context) {
    context.startActivity(Intent(context, LoginActivity::class.java))
}

fun navigateToChangelog(context: Context) {
    context.startActivity(Intent(context, ChangelogActivity::class.java))
}

/** 从设置里重新看一遍开始页 / 引导。 */
fun navigateToOnboarding(context: Context) {
    context.startActivity(createRouteIntent(context, Route.Terms(replay = true)))
}

fun navigateToHelp(context: Context) {
    context.startActivity(Intent(context, HelpActivity::class.java))
}

fun navigateToDonation(context: Context) {
    context.startActivity(Intent(context, DonationActivity::class.java))
}

fun navigateToCredits(context: Context) {
    context.startActivity(Intent(context, CreditsActivity::class.java))
}

fun navigateToMySent(context: Context) {
    context.startActivity(Intent(context, MySentActivity::class.java))
}

internal fun navigateToSubmissions(context: Context, mid: Long) {
    if (mid > 0) context.startActivity(createRouteIntent(context, Route.Space(mid, submissions = true)))
}

fun navigateToSpace(context: Context, mid: Long) {
    if (mid <= 0) return
    context.startActivity(createRouteIntent(context, Route.Space(mid)))
}

fun navigateToFeed(
    context: Context, dynamic: com.aritxonly.bdfun.data.FeedItem,
    commentRoot: Long = 0L, commentTarget: Long = 0L,
) {
    context.startActivity(createRouteIntent(
        context, Route.Feed(dynamic.id, dynamic, commentRoot, commentTarget),
    ))
}

fun navigateToTopic(context: Context, topicId: Long, topicName: String = "") {
    if (topicId <= 0L) return
    context.teakTapHaptic()
    context.startActivity(createRouteIntent(context, Route.Topic(topicId, topicName)))
}

/** 列表项没带画面尺寸时，用后台预取缓存补上，详情页首帧就能按真实横竖屏排布。 */
internal fun VideoItem.withKnownVideoDimension(): VideoItem {
    if (videoWidth > 0 && videoHeight > 0) return this
    val dimension = runCatching { AppGraph.cachedVideoDimension(bvid) }.getOrNull() ?: return this
    return copy(extras = extras.copy(videoDimension = VideoDimension(dimension.width, dimension.height)))
}

fun navigateToVideo(context: Context, video: VideoItem, openedFromPlayer: Boolean = false) {
    context.teakTapHaptic()
    val snapshot = video.withKnownVideoDimension()
    context.startActivity(createRouteIntent(context, videoRoute(snapshot, openedFromPlayer)))
}

/** 只有 BV 号时直接开播放页，由 VideoActivity 自己拉详情。 */
fun navigateToVideoByBvid(context: Context, bvid: String) {
    context.teakTapHaptic()
    context.startActivity(createRouteIntent(context, videoRoute(bvid)))
}

/**
 * 从消息页的回复 / 点赞通知回到原视频，并定位到对应评论。
 * 消息接口只给 aid 时，用本地 AV→BV 规则换算，避免再发一次网络请求。
 */
fun navigateToVideoAtComment(
    context: Context,
    aid: Long,
    bvid: String,
    title: String,
    rootRpid: Long,
    targetRpid: Long,
    seekMs: Long = 0L,
) {
    val route = commentVideoRoute(
        aid = aid,
        bvid = bvid,
        title = title,
        rootRpid = rootRpid,
        targetRpid = targetRpid,
        seekMs = seekMs,
        dimensionLookup = { runCatching { AppGraph.cachedVideoDimension(it) }.getOrNull() },
    )
    com.aritxonly.bdfun.data.LogCollector.record(
        "MSGVIDEO",
        "aid=$aid inBvid=$bvid resolved=${route?.bvid.orEmpty()} root=$rootRpid target=$targetRpid",
    )
    if (route == null) {
        context.showToast("这条消息没有可打开的视频")
        return
    }
    context.teakTapHaptic()
    context.startActivity(createRouteIntent(context, route))
}
/** roomId为0时沿用main的热门房间/本地占位回退。 */
fun navigateToLiveRoom(context: Context, roomId: Long = 0L) {
    context.startActivity(createRouteIntent(context, Route.LiveRoom(roomId = roomId)))
}

fun navigateToPgcFollow(context: Context, initialTab: Int = 0) {
    context.teakTapHaptic()
    context.startActivity(createRouteIntent(context, Route.PgcFollow(initialTab = initialTab.coerceIn(0, 1))))
}

internal fun navigateToLocalVideo(context: Context, uri: android.net.Uri) {
    context.teakTapHaptic()
    val intent = Intent(Intent.ACTION_VIEW, uri, context, LocalVideoActivity::class.java)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(intent)
}
