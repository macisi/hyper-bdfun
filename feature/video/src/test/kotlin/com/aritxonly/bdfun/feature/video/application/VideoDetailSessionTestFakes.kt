package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.AutomaticVideoQualitySelector
import com.aritxonly.bdfun.core.domain.DanmakuCloudConfig
import com.aritxonly.bdfun.core.domain.DanmakuCloudRule
import com.aritxonly.bdfun.core.domain.DanmakuCommandSelection
import com.aritxonly.bdfun.core.model.video.DanmakuCommand
import com.aritxonly.bdfun.core.domain.DanmakuPost
import com.aritxonly.bdfun.core.domain.DanmakuReport
import com.aritxonly.bdfun.core.domain.DanmakuRuleKind
import com.aritxonly.bdfun.core.domain.DanmakuVote
import com.aritxonly.bdfun.core.domain.PlaybackHistoryReport
import com.aritxonly.bdfun.core.domain.PlaybackHistoryRepository
import com.aritxonly.bdfun.core.domain.SentHistoryRepository
import com.aritxonly.bdfun.core.domain.SpecialDanmakuPlayback
import com.aritxonly.bdfun.core.domain.SponsorRepository
import com.aritxonly.bdfun.core.domain.VideoActionsRepository
import com.aritxonly.bdfun.core.domain.VideoEntryRepository
import com.aritxonly.bdfun.core.domain.VideoMetadataRepository
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.cache.CacheStatus
import com.aritxonly.bdfun.core.model.cache.CacheTransferState
import com.aritxonly.bdfun.core.model.cache.CacheVideoFiles
import com.aritxonly.bdfun.core.model.cache.CacheVideoInfo
import com.aritxonly.bdfun.core.model.cache.CachedVideo
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.core.model.video.VideoTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

internal class SessionTestEnv {
    val entries = object : VideoEntryRepository {
        override suspend fun byBvid(bvid: String) = Outcome.Failure(AppError.Network("unused"))
        override suspend fun byAid(aid: Long) = Outcome.Failure(AppError.Network("unused"))
    }
    val videos = FakeVideoRepository()
    val playback = FakePlaybackRepository()
    val metadata = FakeMetadataRepository()
    val actions = FakeActionsRepository()
    val history = object : PlaybackHistoryRepository {
        override suspend fun reportHistory(report: PlaybackHistoryReport) = Outcome.Success(Unit)
    }
    val sponsors = object : SponsorRepository {
        override suspend fun segments(bvid: String, cid: Long) = Outcome.Success(emptyList<SponsorSegment>())
    }
    val downloads = FakeOfflineCachePort()
    val sentHistory = FakeSentHistory()
    val cache = VideoReadCache { VideoReadCacheOwner(mid = 1L, revision = 1L) }

    var loggedIn: Boolean = true
    var settings: VideoDetailSessionSettings = VideoDetailSessionSettings()
    var resumeLookup: (String, Long) -> Long = { _, _ -> 0L }
    var kbps: Int = 5_000
    var defaultQuality: Int = 80
    var metaDelay: suspend (Long) -> Unit = { delay(it) }

    val factory = VideoStateFactory(entries, videos, playback, metadata, actions, history, sponsors)

    fun dependencies(scopeCache: VideoReadCacheScope = cache.scope()) = VideoDetailSessionDependencies(
        readCache = scopeCache,
        progressResume = { bvid, cid -> resumeLookup(bvid, cid) },
        downloads = { downloads },
        sentHistory = { sentHistory },
        automaticQuality = AutomaticVideoQualitySelector { kbps },
        defaultVideoQuality = { defaultQuality },
        settings = { settings },
        isLoggedIn = { loggedIn },
        log = { _, _ -> },
        metaReadyDelay = { metaDelay(it) },
    )

    fun createSession(
        request: VideoDetailLaunchRequest,
        scope: CoroutineScope,
        scopeCache: VideoReadCacheScope = cache.scope(),
    ): VideoDetailSession = factory.session(request, dependencies(scopeCache), scope)
}

internal class FakeVideoRepository : VideoRepository {
    var detailCalls = 0
    var relatedCalls = 0
    var pgcCalls = 0
    var detailsByBvid: (String) -> Outcome<VideoDetail> = { Outcome.Failure(AppError.Network("offline")) }
    var relatedByBvid: (String) -> Outcome<List<VideoItem>> = { Outcome.Success(emptyList()) }
    var pgcByEp: (Long, Long) -> Outcome<VideoDetail> = { _, _ -> Outcome.Failure(AppError.Network("offline")) }

    override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> {
        detailCalls++
        return detailsByBvid(bvid)
    }

    override suspend fun related(bvid: String): Outcome<List<VideoItem>> {
        relatedCalls++
        return relatedByBvid(bvid)
    }

    override suspend fun pgcEpisode(epId: Long, seasonId: Long): Outcome<VideoDetail> {
        pgcCalls++
        return pgcByEp(epId, seasonId)
    }
}

internal class FakePlaybackRepository : VideoPlaybackRepository {
    var playInfoCalls = 0
    var playInfoHandler: suspend (VideoStreamRequest) -> Outcome<PlayInfo> = {
        Outcome.Failure(AppError.Network("offline"))
    }
    var danmakuHandler: suspend (Long, Int) -> Outcome<List<DanmakuItem>> = { _, _ ->
        Outcome.Success(emptyList())
    }
    var resumeHandler: suspend (VideoDetail) -> Outcome<Long> = { Outcome.Success(0L) }

    override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> {
        playInfoCalls++
        return playInfoHandler(request)
    }

    override suspend fun danmaku(cid: Long, durationSec: Int) = danmakuHandler(cid, durationSec)
    override suspend fun resumePosition(detail: VideoDetail) = resumeHandler(detail)
}

internal class FakeMetadataRepository : VideoMetadataRepository {
    var relationCalls = 0
    var onlineCalls = 0
    var tagsCalls = 0
    var subtitlesCalls = 0
    var relationHandler: suspend (Long) -> Outcome<Int?> = { Outcome.Success(0) }
    var followersHandler: suspend (Long) -> Outcome<Long> = { Outcome.Success(10L) }
    var videoCountHandler: suspend (Long) -> Outcome<Long> = { Outcome.Success(5L) }
    var subtitlesHandler: suspend (Long, Long) -> Outcome<List<SubtitleTrack>> = { _, _ -> Outcome.Success(emptyList()) }
    var cuesHandler: suspend (String) -> Outcome<List<SubtitleCue>> = {
        Outcome.Success(listOf(SubtitleCue(0L, 1000L, "cue")))
    }
    var sendHandler: suspend (DanmakuPost) -> Outcome<Long> = { Outcome.Success(777L) }

    override suspend fun relation(mid: Long): Outcome<Int?> {
        relationCalls++
        return relationHandler(mid)
    }

    override suspend fun followers(mid: Long) = followersHandler(mid)
    override suspend fun videoCount(mid: Long) = videoCountHandler(mid)
    override suspend fun online(aid: Long, cid: Long): Outcome<Pair<Long, String>> {
        onlineCalls++
        return Outcome.Success(12L to "12")
    }

    override suspend fun tags(bvid: String, cid: Long): Outcome<List<VideoTag>> {
        tagsCalls++
        return Outcome.Success(listOf(VideoTag(1L, "标签")))
    }

    override suspend fun subtitles(aid: Long, cid: Long): Outcome<List<SubtitleTrack>> {
        subtitlesCalls++
        return subtitlesHandler(aid, cid)
    }

    override suspend fun subtitleCues(url: String) = cuesHandler(url)
    override suspend fun reportDanmaku(report: DanmakuReport) = Outcome.Success(Unit)
    override suspend fun danmakuVotes(cid: Long, ids: List<Long>) = Outcome.Success(emptyMap<Long, DanmakuVote>())
    override suspend fun likeDanmaku(cid: Long, id: Long, like: Boolean) = Outcome.Success(like)
    override suspend fun sendDanmaku(post: DanmakuPost) = sendHandler(post)
    override suspend fun recallDanmaku(cid: Long, id: Long) = Outcome.Success(Unit)
    override suspend fun specialDanmaku(aid: Long, cid: Long) = Outcome.Success(SpecialDanmakuPlayback { emptyList() })
    override suspend fun danmakuCommands(aid: Long, cid: Long) = Outcome.Success(emptyList<DanmakuCommand>())
    override suspend fun submitDanmakuCommand(selection: DanmakuCommandSelection) = Outcome.Success(Unit)
    override suspend fun danmakuVoteCounts(voteId: Long) = Outcome.Success(emptyMap<Int, Long>())
    override suspend fun danmakuRules() = Outcome.Success(emptyList<DanmakuCloudRule>())
    override suspend fun addDanmakuRule(kind: DanmakuRuleKind, value: String) =
        Outcome.Success(DanmakuCloudRule(1L, kind, value))
    override suspend fun syncDanmakuConfig(config: DanmakuCloudConfig) = Outcome.Success(Unit)
    override suspend fun deleteDanmakuRule(id: Long) = Outcome.Success(Unit)
}

internal class FakeActionsRepository : VideoActionsRepository {
    var foldersResult: Outcome<List<FavoriteFolder>> = Outcome.Success(listOf(FavoriteFolder(1L, "默认", 0, "")))
    var folderIdsResult: Outcome<Set<Long>> = Outcome.Success(setOf(1L))
    var createFolderResult: (String, Int) -> Outcome<FavoriteFolder> = { title, _ ->
        Outcome.Success(FavoriteFolder(99L, title, 0, ""))
    }
    var setFavoriteHandler: suspend (Long, Long, Boolean) -> Outcome<Boolean> = { _, _, _ -> Outcome.Success(true) }
    var followResult: Outcome<Unit> = Outcome.Success(Unit)
    var likeResult: Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun like(aid: Long, enabled: Boolean) = likeResult
    override suspend fun dislike(aid: Long, enabled: Boolean) = Outcome.Success(Unit)
    override suspend fun coin(aid: Long, count: Int, alsoLike: Boolean) = Outcome.Success(Unit)
    override suspend fun follow(mid: Long, enabled: Boolean) = followResult
    override suspend fun watchLater(aid: Long) = Outcome.Success(true)
    override suspend fun folders() = foldersResult
    override suspend fun createFolder(title: String, privacy: Int) = createFolderResult(title, privacy)
    override suspend fun folderIds(aid: Long) = folderIdsResult
    override suspend fun setFavorite(aid: Long, folderId: Long, enabled: Boolean) =
        setFavoriteHandler(aid, folderId, enabled)
    override suspend fun removeFavorites(aid: Long, folderIds: Set<Long>) = Outcome.Success(Unit)
    override suspend fun seasonFavorite(bvid: String) = Outcome.Success(false)
    override suspend fun setSeasonFavorite(seasonId: Long, enabled: Boolean) = Outcome.Success(Unit)
}

internal class FakeOfflineCachePort : VideoOfflineCachePort {
    val items = linkedMapOf<Pair<String, Long>, CachedVideo>()
    val queuedCids = mutableListOf<Pair<String, Long>>()

    override fun findPlayable(bvid: String, cid: Long): CachedVideo? = items[bvid to cid]
    override fun playInfo(item: CachedVideo): PlayInfo = PlayInfo(
        qualities = listOf(testQuality(item.qualityId, item.qualityLabel, "file://${item.videoPath}")),
        audioUrl = "file://${item.audioPath}",
        fallbackUrl = null,
        durationMs = item.durationSec * 1000L,
        acceptQuality = listOf(item.qualityId),
    )

    override fun detail(item: CachedVideo): VideoDetail = testDetail(item.bvid, item.aid, item.cid, item.durationSec)

    override fun enqueue(
        detail: VideoDetail,
        quality: Quality,
        cid: Long,
        audioUrl: String?,
        durationSec: Int,
        rawAudioUrl: String?,
    ): Boolean {
        queuedCids += detail.bvid to cid
        return true
    }
}

internal class FakeSentHistory : SentHistoryRepository {
    val recorded = mutableListOf<SentRecord>()
    override fun all(): List<SentRecord> = recorded.toList()
    override fun record(kind: String, text: String, bvid: String, title: String, videoTimeMs: Long, rpid: Long, root: Long) {
        recorded += SentRecord(id = recorded.size + 1L, kind = kind, text = text, bvid = bvid, title = title, videoTimeMs = videoTimeMs, sentAt = 1L, rpid = rpid, root = root)
    }

    override fun add(record: SentRecord) {
        recorded += record
    }

    override fun clear() {
        recorded.clear()
    }
}

internal fun testQuality(id: Int, label: String = "${id}P", url: String = "https://v/$id") =
    Quality(id, label, 1920, 1080, "30", "avc", url)

internal fun testVideoItem(bvid: String = "BV1test", aid: Long = 100L, cid: Long = 1000L) =
    VideoItem(bvid, aid, "视频-$bvid", "", "UP", "", 7L, 1000L, 10L, 120, 0L, extras = VideoItemExtras(cid = cid))

internal fun testDetail(
    bvid: String = "BV1test",
    aid: Long = 100L,
    cid: Long = 1000L,
    duration: Int = 120,
    pages: List<VideoPage> = listOf(VideoPage(cid, 1, "P1", duration)),
    episodes: List<VideoEpisode> = emptyList(),
    epId: Long = 0L,
    seasonId: Long = 0L,
) = VideoDetail(
    bvid = bvid,
    aid = aid,
    title = "详情-$bvid",
    cover = "",
    desc = "",
    owner = VideoDetailOwner("UP", "", 7L, ""),
    counts = VideoDetailCounts(100, 10, 20, 5, 8, 2, 3),
    info = VideoDetailInfo(
        pubdate = 0L,
        duration = duration,
        cid = cid,
        tname = "科技",
        pages = pages,
        episodes = episodes,
        epId = epId,
        seasonId = seasonId,
    ),
)

internal fun testCachedVideo(bvid: String, cid: Long) = CachedVideo(
    id = "$bvid:$cid",
    video = CacheVideoInfo(bvid, 100L, cid, "离线-$bvid", "", "UP", 7L, 120),
    files = CacheVideoFiles(80, "1080P", "/tmp/$cid.m4v", "/tmp/$cid.m4a", ""),
    transfer = CacheTransferState(1f, 100L, 100L, CacheStatus.Completed),
    createdAt = 1L,
)
