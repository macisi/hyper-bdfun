package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.infra.bili.BILI_API as API
import com.aritxonly.bdfun.infra.bili.BILI_APP_KEY as APP_KEY
import com.aritxonly.bdfun.infra.bili.BILI_APP_SEC as APP_SEC
import com.aritxonly.bdfun.infra.bili.BILI_PASSPORT as PASSPORT
import com.aritxonly.bdfun.infra.bili.BILI_UA as UA
import com.aritxonly.bdfun.infra.bili.encodeBiliParameter as encode
import com.aritxonly.bdfun.infra.bili.mapper.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import okhttp3.OkHttpClient
import org.json.JSONObject

internal class BiliApiContext(
    val cookieJar: BiliCookieJar,
    internal val client: OkHttpClient,
    val webSocketClient: OkHttpClient,
    internal val host: BiliHost = BiliHost.JvmDefault,
    internal val debug: Boolean = false,
    internal val log: (String, String) -> Unit = { _, _ -> },
    internal val cdnResolver: (String) -> CdnService = { id ->
        CdnServices.firstOrNull { it.id == id } ?: CdnServices.first()
    },
    initialWbiKeys: Pair<String, String>? = null,
) {

    internal val http = com.aritxonly.bdfun.infra.bili.BiliHttpClient(
        client = client,
        debug = debug,
        log = log,
    )

    internal val imHttp = BiliHttpClient(
        client = com.aritxonly.bdfun.infra.bili.message.imTransportClient(client),
        debug = debug,
        log = log,
    )

    internal val buvidMutex = Mutex()
    internal val wbiSigner = com.aritxonly.bdfun.infra.bili.WbiSigner(
        loadKeys = {
            val root = rawRequest("/x/web-interface/nav", emptyMap())
            root.optJSONObject("data")?.optJSONObject("wbi_img")?.let { wbi ->
                wbi.s("img_url").substringAfterLast('/').substringBefore('.') to
                    wbi.s("sub_url").substringAfterLast('/').substringBefore('.')
            }
        },
        encode = ::encode,
    )
    internal val appSigner = com.aritxonly.bdfun.infra.bili.AppRequestSigner(::encode)

    internal val requests by lazy {
        com.aritxonly.bdfun.infra.bili.BiliRequestGateway(
            http = http,
            beforeRequest = { ensureBuvid() },
            signQuery = wbiSigner::signQuery,
            refreshSigningKeys = { wbiSigner.forceRefresh() },
            encode = ::encode,
            debug = debug,
            apiBase = API,
            passportBase = PASSPORT,
            defaultUserAgent = UA,
            log = log,
        )
    }

    /** 消息会话昵称/头像后台补全：不阻塞首屏列表。 */
    internal val backgroundScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO,
    )
    /** 历史记录补播放量/弹幕数的缓存：bvid -> (play, danmaku, isCharge)，最多 300 条。 */
    internal val videoStatCache = object : LinkedHashMap<String, Triple<Long, Long, Boolean>>(300, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Triple<Long, Long, Boolean>>?,
        ): Boolean = size > 300
    }

    internal fun cachedVideoStat(bvid: String): Triple<Long, Long, Boolean>? =
        synchronized(videoStatCache) { videoStatCache[bvid] }

    internal fun putVideoStat(bvid: String, stat: Triple<Long, Long, Boolean>) {
        synchronized(videoStatCache) { videoStatCache[bvid] = stat }
    }

    /** 列表预取的视频画面尺寸：bvid -> dimension，最多 512 条；供进详情页前同步查询。 */
    internal val videoDimensionCache = object : LinkedHashMap<String, VideoDimension>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, VideoDimension>?,
        ): Boolean = size > 512
    }
    internal val videoDimensionPending = HashSet<String>()
    /** 紧贴上限的全局并发闸门：多个列表同时预取也不会超过 5 路请求。 */
    internal val videoDimensionLimiter = Semaphore(5)
    /** 预取失败的 bvid -> 失败时间；冷却期内不在刷新/翻页时反复重试。 */
    internal val videoDimensionFailedAt = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Long>?,
        ): Boolean = size > 512
    }

    internal fun cachedVideoDimension(bvid: String): VideoDimension? =
        synchronized(videoDimensionCache) { videoDimensionCache[bvid.trim()] }

    internal fun putVideoDimension(bvid: String, dimension: VideoDimension) {
        synchronized(videoDimensionCache) {
            videoDimensionCache[bvid.trim()] = dimension
            videoDimensionFailedAt.remove(bvid.trim())
        }
    }

    /** 消息卡片补封面 / UP 主用的小缓存：bvid -> (封面, UP 主 mid)。 */

    internal val messageVideoCache =
        object : LinkedHashMap<String, MessageVideoBrief>(64, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, MessageVideoBrief>?,
            ): Boolean = size > 64
        }

    /** buvid 获取失败后的冷却时间，避免每个请求都重新卡在一次失败请求上。 */
    @Volatile
    internal var buvidRetryAt = 0L

    internal val appFeedCursor = AppFeedCursorTracker()
    internal val appRecommendSession = AppRecommendSessionIdentity()

    internal val session by lazy {
        BiliSessionCoordinator(
            cookieJar = cookieJar,
            oauthGateway = BiliOAuthTokenGateway(this),
            webExchangeGateway = BiliWebToAppTokenGateway(this),
            onFullAccountReset = ::resetAccountScopedRuntimeState,
            onTokenCommitted = ::resetTokenScopedRuntimeState,
            onLog = { msg -> if (debug) log("AUTH", msg) },
        )
    }

    internal val imClient by lazy {
        com.aritxonly.bdfun.infra.bili.message.BiliImClient(
            com.aritxonly.bdfun.infra.bili.message.OkHttpImTransport(this),
        )
    }
    val isLoggedIn: Boolean get() = cookieJar.hasSession
    val mid: Long get() = cookieJar.mid
    val csrf: String get() = cookieJar.csrf

    internal fun cdnServiceById(id: String) = cdnResolver(id)
    internal val messageUsers = MessageUserCache()
    internal val sponsorSegments = SponsorSegmentCache()
    internal val followResults = kotlinx.coroutines.flow.MutableSharedFlow<Pair<Long, Boolean>>(extraBufferCapacity = 16)

    /**
     * 分段弹幕缓存：cid + 段号 -> 该段已解析的弹幕。
     *
     * 只保留最近 12 段（约一支两小时视频的大半），和 BiliPai 的缓存策略一致；
     * 来回拖动进度条时不会重复下载同一段。
     */
    internal val danmakuSegmentCache = DanmakuSegmentCache()

    init {
        initialWbiKeys?.let { (img, sub) -> wbiSigner.update(img, sub) }
        BiliMemoryCaches.register(this)
    }

    internal fun resetTokenScopedRuntimeState() {
        wbiSigner.clear()
        appFeedCursor.reset()
    }

    internal fun resetAccountScopedRuntimeState(clearBuvidCooldown: Boolean = false) {
        wbiSigner.clear()
        if (clearBuvidCooldown) buvidRetryAt = 0L
        appFeedCursor.reset()
        appRecommendSession.reset()
        danmakuSegmentCache.clearAll()
        messageUsers.clear()
    }

    internal fun trimCaches(maxDanmakuSegments: Int, maxMetaEntries: Int, clearFailures: Boolean) {
        danmakuSegmentCache.trimToSize(maxDanmakuSegments)
        synchronized(videoStatCache) { trimLruMap(videoStatCache, maxMetaEntries) }
        synchronized(videoDimensionCache) {
            trimLruMap(videoDimensionCache, maxMetaEntries)
            if (clearFailures) videoDimensionFailedAt.clear()
        }
        synchronized(messageVideoCache) { trimLruMap(messageVideoCache, maxMetaEntries.coerceAtMost(64)) }
    }
}

private fun trimLruMap(map: MutableMap<*, *>, maxEntries: Int) {
    val limit = maxEntries.coerceAtLeast(0)
    if (limit == 0) {
        map.clear()
        return
    }
    val iterator = map.entries.iterator()
    while (map.size > limit && iterator.hasNext()) {
        iterator.next()
        iterator.remove()
    }
}

/** cid+段号 的分段弹幕 LRU。 */
internal class DanmakuSegmentCache : LinkedHashMap<Pair<Long, Int>, List<DanmakuItem>>(16, 0.75f, true) {
    override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<Pair<Long, Int>, List<DanmakuItem>>?,
    ): Boolean = size > 12

    @Synchronized
    fun get(cid: Long, index: Int): List<DanmakuItem>? = this[cid to index]

    @Synchronized
    fun put(cid: Long, index: Int, items: List<DanmakuItem>) {
        this[cid to index] = items
    }

    @Synchronized
    fun trimToSize(maxEntries: Int) {
        trimLruMap(this, maxEntries)
    }

    @Synchronized
    fun clearAll() {
        clear()
    }
}

internal data class MessageVideoBrief(val cover: String, val ownerMid: Long, val bvid: String = "")

internal fun useWebIm(hasSession: Boolean, accessKey: String): Boolean =
    com.aritxonly.bdfun.infra.bili.message.ImCredentials(0L, "", hasSession, accessKey).mode ==
        com.aritxonly.bdfun.infra.bili.message.ImAuthMode.WebOnly

internal suspend fun BiliApiContext.dataRequest(
    path: String,
    params: Map<String, String>,
    signed: Boolean = false,
    base: String = API,
    method: String = "GET",
    referer: String? = null,
    userAgent: String? = null,
    headers: Map<String, String> = emptyMap(),
): JSONObject =
    requests.dataRequest(path, params, signed, base, method, referer, userAgent, headers)

internal suspend fun BiliApiContext.rawRequest(
    path: String,
    params: Map<String, String>,
    signed: Boolean = false,
    base: String = API,
    method: String = "GET",
    referer: String? = null,
    tolerateEmptyBody: Boolean = false,
    userAgent: String? = null,
    headers: Map<String, String> = emptyMap(),
): JSONObject =
    requests.rawRequest(path, params, signed, base, method, referer, tolerateEmptyBody, userAgent, headers)

internal suspend fun BiliApiContext.postRequest(
    path: String,
    params: Map<String, String>,
    tolerateEmptyBody: Boolean = true,
): JSONObject =
    requests.postRequest(path, params, tolerateEmptyBody)

/**
 * 给 app.bilibili.com 的接口补上 App 签名。
 * 规则：params 按 key 排序 → 拼成 a=b&c=d → 末尾接 appsec → MD5。
 */
internal fun BiliApiContext.signAppParams(
    params: MutableMap<String, String>,
    appKey: String = APP_KEY,
    appSec: String = APP_SEC,
    includeAccessKey: Boolean = true,
) {
    appSigner.sign(
        params, appKey, appSec,
        if (includeAccessKey) cookieJar.value("access_key") else null,
    )
}
