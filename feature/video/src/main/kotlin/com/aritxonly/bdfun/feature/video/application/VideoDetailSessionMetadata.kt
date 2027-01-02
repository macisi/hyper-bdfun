package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.video.VideoDetail
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val META_READY_FALLBACK_MS = 175L

private data class InteractionCacheKey(
    val bvid: String,
    val liked: Boolean,
    val coined: Boolean,
    val favorited: Boolean,
    val likeCount: Long,
    val coinCount: Long,
    val favoriteCount: Long,
)

/** 跨持有者元数据协调器：按详情/分 P/账号变更驱动标签、UP 主关系、在看数、字幕、收藏预取与缓存回写。 */
internal class SessionMetadataCoordinator(private val session: VideoDetailSession) {
    var skipPortraitTagsKey: Pair<String, Long>? = null
    var skipPortraitAuthorMid: Long? = null
    var skipPortraitPageKey: Pair<Long, Long>? = null

    private var metaTimerJob: Job? = null
    private var lastTagsKey: Pair<String, Long>? = null
    private var lastAuthorKey: List<Any?>? = null
    private var lastTimerBvid: String? = null
    private var lastSeasonKey: List<Any?>? = null
    private var lastPageKey: Pair<Long, Long>? = null
    private var lastFavKey: Pair<Long, Boolean>? = null
    private var lastCacheKey: InteractionCacheKey? = null

    fun start() {
        session.sessionScope.launch {
            combine(
                session.detailHolder.state,
                session.selectionHolder.state,
                session.interactionHolder.state,
                ::Triple,
            ).collect { (read, selection, interaction) ->
                coordinateDetailMetadata(read, selection.cid)
                syncInteractionCache(interaction)
            }
        }
    }

    fun cancelTimer() {
        metaTimerJob?.cancel()
    }

    private fun coordinateDetailMetadata(read: VideoDetailReadState, currentCid: Long) {
        val d = read.detail
        coordinateAuthorAndTags(d, currentCid)
        val deps = session.deps
        val loggedIn = deps.isLoggedIn()
        val localCollection = read.localItems.isNotEmpty()
        val seasonKey = listOf(d?.bvid, d?.ugcSeasonId ?: 0L, loggedIn, localCollection)
        if (seasonKey != lastSeasonKey) {
            lastSeasonKey = seasonKey
            if (d == null || !loggedIn || localCollection || d.isPgc || d.ugcSeasonId <= 0) {
                session.interactionHolder.clearSeasonFavorite()
            } else {
                session.interactionHolder.bind(d)
                session.sessionScope.launch { session.interactionHolder.loadSeasonFavorite() }
            }
        }
        val pageKey = (d?.aid ?: 0L) to currentCid
        if (d != null && d.aid > 0 && currentCid > 0 && pageKey != lastPageKey) {
            lastPageKey = pageKey
            if (skipPortraitPageKey == pageKey) {
                skipPortraitPageKey = null
            } else {
                session.sessionScope.launch { session.metadataHolder.loadOnline(d.aid, currentCid) }
                session.sessionScope.launch {
                    session.metadataHolder.loadSubtitles(
                        aid = d.aid,
                        cid = currentCid,
                        autoSelectPreferred = deps.settings().subtitlesEnabled,
                    )
                }
            }
        }
        val favKey = (d?.aid ?: 0L) to loggedIn
        if (d != null && d.aid > 0 && loggedIn && favKey != lastFavKey) {
            lastFavKey = favKey
            session.interactionHolder.bind(d)
            session.sessionScope.launch { session.interactionHolder.loadFavorites() }
        }
    }

    private fun coordinateAuthorAndTags(d: VideoDetail?, currentCid: Long) {
        val bvid = d?.bvid.orEmpty()
        if (d != null) session.interactionHolder.bind(d)
        val cid = currentCid.takeIf { it > 0L } ?: d?.cid ?: 0L
        val tagsKey = bvid to cid
        if (bvid.startsWith("BV", ignoreCase = true) && tagsKey != lastTagsKey) {
            lastTagsKey = tagsKey
            if (skipPortraitTagsKey == tagsKey) {
                skipPortraitTagsKey = null
            } else {
                session.sessionScope.launch { session.metadataHolder.loadTags(bvid, cid) }
            }
        }
        val timerKey = bvid.ifBlank { null }
        if (timerKey != lastTimerBvid) {
            lastTimerBvid = timerKey
            metaTimerJob?.cancel()
            if (d == null) {
                session.mutableMetaReady.value = false
            } else {
                metaTimerJob = session.sessionScope.launch {
                    session.deps.metaReadyDelay(META_READY_FALLBACK_MS)
                    session.mutableMetaReady.value = true
                }
            }
        }
        val mid = d?.ownerMid ?: 0L
        val loggedIn = session.deps.isLoggedIn()
        val staffMids = d?.staff.orEmpty().map { it.mid }
        val authorKey = listOf(d?.bvid, mid, loggedIn, staffMids)
        if (d != null && mid > 0L && authorKey != lastAuthorKey) {
            lastAuthorKey = authorKey
            if (skipPortraitAuthorMid == mid) {
                skipPortraitAuthorMid = null
                session.mutableMetaReady.value = true
            } else {
                val token = session.interactionHolder.relationToken()
                val staffToken = session.interactionHolder.staffRelationToken()
                session.sessionScope.launch {
                    val memberRelations = session.metadataHolder.loadAuthor(
                        mid, loggedIn, d.isFollowed, staffMids = staffMids,
                    ) { followed, mutual ->
                        session.interactionHolder.restoreFollowed(followed, token, mutual)
                    }
                    session.interactionHolder.restoreStaffRelations(memberRelations, staffToken)
                    session.mutableMetaReady.value = true
                }
            }
        }
    }

    private fun syncInteractionCache(interaction: VideoInteractionState) {
        val d = interaction.detail ?: return
        val deps = session.depsOrNull ?: return
        val key = InteractionCacheKey(
            bvid = d.bvid,
            liked = interaction.liked,
            coined = interaction.coined,
            favorited = interaction.favorited,
            likeCount = interaction.likeCount,
            coinCount = interaction.coinCount,
            favoriteCount = interaction.favoriteCount,
        )
        if (key == lastCacheKey) return
        lastCacheKey = key
        deps.readCache.updateVideo(d.bvid) { cached ->
            cached.copy(
                interaction = cached.interaction.copy(
                    liked = interaction.liked,
                    coined = interaction.coined,
                    favorited = interaction.favorited,
                ),
                counts = cached.counts.copy(
                    like = interaction.likeCount,
                    coin = interaction.coinCount,
                    favorite = interaction.favoriteCount,
                ),
            )
        }
    }
}
