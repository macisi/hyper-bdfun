package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.readFeedVideo
import com.aritxonly.bdfun.infra.bili.mapper.mapFeedVideo
import com.aritxonly.bdfun.infra.bili.mapper.readPopularPage
import com.aritxonly.bdfun.core.model.video.PopularPage
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import kotlin.math.roundToInt
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.core.model.comment.*
import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.core.model.feed.*
import com.aritxonly.bdfun.core.model.message.*
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.infra.bili.mapper.*
import com.aritxonly.bdfun.infra.bili.BILI_API as API
import com.aritxonly.bdfun.infra.bili.BILI_APP_API as APP_API
import com.aritxonly.bdfun.infra.bili.BILI_APP_UA as APP_UA
import com.aritxonly.bdfun.infra.bili.BILI_APP as APP
import com.aritxonly.bdfun.infra.bili.BILI_APP_KEY as APP_KEY
import com.aritxonly.bdfun.infra.bili.BILI_APP_SEC as APP_SEC
import com.aritxonly.bdfun.infra.bili.BILI_TV_APP_KEY as TV_APP_KEY
import com.aritxonly.bdfun.infra.bili.BILI_TV_APP_SEC as TV_APP_SEC
import com.aritxonly.bdfun.infra.bili.BILI_APP_HEADERS as APP_HEADERS
import com.aritxonly.bdfun.infra.bili.BILI_PASSPORT as PASSPORT
import com.aritxonly.bdfun.infra.bili.BILI_VC as VC
import com.aritxonly.bdfun.infra.bili.BILI_UA as UA
import com.aritxonly.bdfun.infra.bili.encodeBiliParameter as encode
import com.aritxonly.bdfun.infra.bili.biliMd5 as md5
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.cleanBiliHtml as cleanHtml
import com.aritxonly.bdfun.infra.bili.biliAidToBvid as aidToBvid
import com.aritxonly.bdfun.infra.bili.parseBiliCountText as parseCountText
import com.aritxonly.bdfun.infra.bili.parseBiliDurationText as parseDurationText
import com.aritxonly.bdfun.infra.bili.biliQualityLabel as qualityLabel

internal fun resolveRecommendRequestIndex(freshIndex: Int, isRefresh: Boolean): Int =
    if (isRefresh) freshIndex.coerceAtLeast(0) else (freshIndex - 1).coerceAtLeast(0)

internal fun buildWebRecommendParams(freshIndex: Int): Map<String, String> = mapOf(
    "version" to "1",
    "fresh_type" to "4",
    "feed_version" to "V8",
    "fresh_idx" to freshIndex.toString(),
    "brush" to freshIndex.toString(),
    "homepage_ver" to "1",
    "ps" to "20",
)

internal fun buildAppRecommendParams(idx: Long, isRefresh: Boolean = false): MutableMap<String, String> =
    mutableMapOf(
        "build" to HdClientIdentity.build.toString(),
        "c_locale" to "zh_CN",
        "channel" to "master",
        "column" to "2",
        "device" to HdClientIdentity.device,
        "device_name" to "android",
        "device_type" to "0",
        "disable_rcmd" to "0",
        "flush" to "8",
        "fnval" to "976",
        "fnver" to "0",
        "force_host" to "2",
        "fourk" to "1",
        "guidance" to "1",
        "https_url_req" to "1",
        "idx" to idx.coerceAtLeast(0L).toString(),
        "mobi_app" to HdClientIdentity.mobiApp,
        "network" to "wifi",
        "platform" to "android",
        "player_net" to "1",
        "pull" to if (isRefresh || idx <= 0L) "true" else "false",
        "qn" to "32",
        "recsys_mode" to "0",
        "s_locale" to "zh_CN",
        "splash_id" to "",
        "statistics" to HdClientIdentity.statistics,
        "voice_balance" to "0",
    )

internal fun buildAppRecommendParams(freshIndex: Int, isRefresh: Boolean = false): MutableMap<String, String> =
    buildAppRecommendParams(freshIndex.toLong(), isRefresh)

/**
 * 已登录且请求 App 推荐时，若缺少 access_key 则先尝试从 Web 会话静默换取；
 * 仍缺少 access_key 时退回 Web 推荐，避免已登录用户收到匿名游客的 App 推荐流。
 */
internal suspend fun resolveEffectiveRecommendWebMode(
    requestedWeb: Boolean,
    isLoggedIn: Boolean,
    hasAccessKey: () -> Boolean,
    tryExchangeAccessKey: suspend () -> Boolean,
): Boolean {
    if (requestedWeb || !isLoggedIn || hasAccessKey()) return requestedWeb
    tryExchangeAccessKey()
    return !hasAccessKey()
}

internal suspend fun fetchRecommendWithFallback(
    freshIndex: Int,
    web: Boolean,
    isRefresh: Boolean,
    fetchWeb: suspend (Int) -> List<VideoItem>,
    fetchApp: suspend (Int, Boolean) -> List<VideoItem>,
    onResolved: (source: String, requestIndex: Int, items: List<VideoItem>) -> Unit = { _, _, _ -> },
): List<VideoItem> {
    val requestIndex = resolveRecommendRequestIndex(freshIndex, isRefresh)
    var primaryError: Exception? = null
    val primary = try {
        if (web) fetchWeb(requestIndex) else fetchApp(requestIndex, isRefresh)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        primaryError = e
        emptyList()
    }
    if (primary.isNotEmpty()) {
        onResolved(if (web) "web" else "app", requestIndex, primary)
        return primary
    }

    // 纯网络错误说明整个网络都不通，立刻报错，避免再用另一个接口白等一轮。
    val netError = primaryError
    if (netError is BiliException && netError.code == -1) throw netError

    // Web 推荐失败/为空时用 App 推荐兜底，反之亦然；总比整页空白强。
    val fallback = try {
        if (web) fetchApp(requestIndex, isRefresh) else fetchWeb(requestIndex)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }
    if (fallback.isNotEmpty()) {
        onResolved(if (web) "web->app-fallback" else "app->web-fallback", requestIndex, fallback)
        return fallback
    }
    if (primaryError != null) throw primaryError
    return emptyList()
}

internal suspend fun BiliApiContext.recommend(
    freshIndex: Int = 1,
    web: Boolean = true,
    isRefresh: Boolean = false,
): List<VideoItem> = withContext(Dispatchers.IO) {
    val effectiveWeb = resolveEffectiveRecommendWebMode(
        requestedWeb = web,
        isLoggedIn = isLoggedIn,
        hasAccessKey = { cookieJar.value("access_key").isNotBlank() },
        tryExchangeAccessKey = { ensureAppAccessKeyFromWebSession() },
    )
    fetchRecommendWithFallback(
        freshIndex = freshIndex,
        web = effectiveWeb,
        isRefresh = isRefresh,
        fetchWeb = { idx -> webRecommend(idx) },
        fetchApp = { idx, refresh -> appRecommend(idx, refresh) },
        onResolved = { source, idx, items ->
            log(
                "FEED",
                "source=$source requestedWeb=$web effectiveWeb=$effectiveWeb refresh=$isRefresh " +
                    "idx=$idx hasAccessKey=${cookieJar.value("access_key").isNotBlank()} " +
                    "count=${items.size} first=${items.firstOrNull()?.bvid}",
            )
            prefetchVideoDimensions(items)
        },
    )
}

internal suspend fun BiliApiContext.webRecommend(freshIndex: Int): List<VideoItem> {
    val data = dataRequest(
        "/x/web-interface/wbi/index/top/feed/rcmd",
        buildWebRecommendParams(freshIndex),
        signed = true,
    )
    return mapFeedVideos(data, "item", this@webRecommend::parseFeedVideo)
}

internal suspend fun BiliApiContext.appRecommend(freshIndex: Int, isRefresh: Boolean = false): List<VideoItem> {
    // 先确保 buvid3 已就绪，再构造请求头，避免冷启动首刷带上空 buvid。
    ensureBuvid()
    val currentMid = mid
    val cursorIdx = appFeedCursor.nextIdx(freshIndex, isRefresh, currentMid)
    val params = buildAppRecommendParams(cursorIdx, isRefresh)
    signAppParams(params)
    val data = dataRequest(
        "/x/v2/feed/index",
        params,
        base = APP,
        userAgent = HdClientIdentity.userAgent,
        headers = appRecommendHeaders(),
    )
    val mapped = mapAppRecommendations(data, ::cleanHtml)
    appFeedCursor.record(
        minIdx = mapped.minIdx,
        maxIdx = mapped.maxIdx,
        isRefresh = isRefresh,
        isInitial = !isRefresh && freshIndex == 0,
        currentMid = currentMid,
    )
    log(
        "FEED",
        "app-raw=${mapped.rawCount} kept=${mapped.items.size} reqIdx=$cursorIdx " +
            "minIdx=${mapped.minIdx} maxIdx=${mapped.maxIdx}",
    )
    return mapped.items
}

internal suspend fun BiliApiContext.portraitBatch(
    cursor: Long, page: Int, sessionId: String, seedAid: Long,
) = withContext(Dispatchers.IO) {
    ensureBuvid()
    // Story 以 display_id 翻页。进入新的视频流时重新生成会话，不复用平板首页的固定请求头。
    val params = mutableMapOf(
        "build" to "8430300", "mobi_app" to "android", "platform" to "android",
        "device" to "android", "display_id" to page.toString(), "bvid" to "",
        "statistics" to BILI_APP_STATISTICS, "c_locale" to "zh_CN",
    )
    if (seedAid > 0) params["aid"] = seedAid.toString()
    signAppParams(params)
    val headers = APP_HEADERS + mapOf("session_id" to sessionId, "buvid" to cookieJar.value("buvid3"))
    val data = dataRequest("/x/v2/feed/index/story", params, base = APP,
        userAgent = APP_UA, headers = headers)
    val batch = com.aritxonly.bdfun.infra.bili.mapper.readPortraitBatch(data, cursor)
    log("FEED", "story page=$page idx=$cursor next=${batch.cursor} raw=${data.optJSONArray("items")?.length()} kept=${batch.items.size}")
    batch
}

internal fun BiliApiContext.appRecommendHeaders(): Map<String, String> {
    val buvid = cookieJar.value("buvid3")
    val fp = appRecommendSession.fingerprint(buvid)
    return mapOf(
        "buvid" to buvid,
        "fp_local" to fp,
        "fp_remote" to fp,
        "session_id" to appRecommendSession.sessionId,
        "env" to "prod",
        "app-key" to HdClientIdentity.mobiApp,
        "x-bili-trace-id" to appRecommendSession.traceId(),
        "x-bili-aurora-eid" to encodeAuroraEid(mid),
        "x-bili-aurora-zone" to "",
        "bili-http-engine" to "cronet",
    )
}

internal suspend fun BiliApiContext.dislikeRecommendation(video: VideoItem, reason: RecommendationReason) {
    if (video.appRecommendation) {
        check(cookieJar.value("access_key").isNotBlank()) { "请重新扫码登录以提交 App 推荐反馈" }
        val params = mutableMapOf("goto" to "av", "id" to video.aid.toString(),
            "reason_id" to reason.id.toString(), "build" to "1", "mobi_app" to "android")
        signAppParams(params)
        dataRequest("/x/feed/dislike", params, base = APP)
    } else {
        postRequest("/x/web-interface/feedback/dislike", mapOf(
            "app_id" to "100", "platform" to "5", "from_spmid" to "", "spmid" to "333.1007.0.0",
            "goto" to "av", "id" to video.aid.toString(), "mid" to video.ownerMid.toString(),
            "track_id" to video.recommendationTrackId, "feedback_page" to "1",
            "reason_id" to reason.id.toString(), "csrf" to csrf), tolerateEmptyBody = false)
    }
}

/**
 * 撤销 App 推荐的“不感兴趣”反馈；参数与提交时一致（reason_id 也要带上），
 * 否则服务端会按“缺少来源反馈”返回参数错误。
 */
internal suspend fun BiliApiContext.cancelDislikeRecommendation(
    video: VideoItem, reason: RecommendationReason,
) {
    check(cookieJar.value("access_key").isNotBlank()) { "请重新扫码登录以撤销推荐反馈" }
    val params = mutableMapOf(
        "goto" to "av", "id" to video.aid.toString(),
        "reason_id" to reason.id.toString(),
        "build" to "1", "mobi_app" to "android",
    )
    signAppParams(params)
    dataRequest("/x/feed/dislike/cancel", params, base = APP)
}

internal suspend fun BiliApiContext.popular(page: Int = 1): PopularPage = withContext(Dispatchers.IO) {
    val data = dataRequest(
        "/x/web-interface/popular",
        mapOf("pn" to page.toString(), "ps" to "20"),
    )
    val pageData = readPopularPage(data)
    prefetchVideoDimensions(pageData.videos)
    pageData
}

internal suspend fun BiliApiContext.ranking(rid: Int = 0): List<VideoItem> = withContext(Dispatchers.IO) {
    val data = dataRequest(
        "/x/web-interface/ranking/v2",
        mapOf("rid" to rid.toString(), "type" to "all"),
        signed = true,
    )
    val videos = mapFeedVideos(data, "list", this@ranking::parseFeedVideo)
    prefetchVideoDimensions(videos)
    videos
}

// ---------------------------------------------------------------- video

internal fun BiliApiContext.parseFeedVideo(item: JSONObject): VideoItem? =
    readFeedVideo(item)?.let { mapFeedVideo(it, ::cleanHtml) }
