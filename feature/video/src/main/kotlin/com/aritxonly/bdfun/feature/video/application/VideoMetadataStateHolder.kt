package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VideoAiSummaryLoadState(
    val cid: Long = 0L,
    val summary: VideoAiSummary? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class VideoMetadataState(
    val followers: Long = 0, val videos: Long = 0,
    val onlineCount: Long = 0, val onlineText: String = "",
    val subtitles: List<SubtitleTrack> = emptyList(), val selectedSubtitle: SubtitleTrack? = null,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val tags: List<VideoTag> = emptyList(),
    val chapterCid: Long = 0, val chapters: List<VideoChapter> = emptyList(),
    val aiSummaryState: VideoAiSummaryLoadState = VideoAiSummaryLoadState(),
) {
    val aiSummaryCid: Long get() = aiSummaryState.cid
    val aiSummary: VideoAiSummary? get() = aiSummaryState.summary
    val aiSummaryLoading: Boolean get() = aiSummaryState.loading
    val aiSummaryError: String? get() = aiSummaryState.error
}

internal class VideoMetadataStateHolder(private val repository: VideoMetadataRepository) {
    private val mutableState = MutableStateFlow(VideoMetadataState())
    val state = mutableState.asStateFlow()
    private var authorRevision = 0L
    private var pageRevision = 0L
    private var subtitleRevision = 0L
    private var onlineRevision = 0L
    private var tagsRevision = 0L
    private var aiSummaryRevision = 0L
    private var aiSummaryLoadingCid = 0L

    suspend fun loadAuthor(
        mid: Long,
        loggedIn: Boolean,
        fallbackFollowed: Boolean,
        staffMids: List<Long> = emptyList(),
        onRelation: (Boolean, Boolean) -> Unit,
    ): Map<Long, AuthorRelation> {
        val version = ++authorRevision
        val relation = if (loggedIn) repository.relation(mid).valueOr(null) else null
        if (version != authorRevision) return emptyMap()
        val mutual = relation == 4 || relation == 6
        onRelation(if (relation != null) relation == 2 || mutual else fallbackFollowed, mutual)
        val followers = repository.followers(mid).valueOr(0L)
        val videos = repository.videoCount(mid).valueOr(0L)
        if (version == authorRevision) mutableState.update { it.copy(followers = followers, videos = videos) }
        val otherMids = staffMids.distinct().filter { it > 0 && it != mid }
        if (!loggedIn || otherMids.isEmpty() || version != authorRevision) return emptyMap()
        val attributes = repository.relations(otherMids).valueOr(emptyMap())
        if (version != authorRevision) return emptyMap()
        return attributes.mapValues { (_, attribute) ->
            when (attribute) {
                2 -> AuthorRelation(followed = true)
                4, 6 -> AuthorRelation(followed = true, mutual = true)
                else -> AuthorRelation()
            }
        }
    }

    suspend fun loadOnline(aid: Long, cid: Long) {
        val version = ++onlineRevision
        val online = repository.online(aid, cid).valueOr(0L to "")
        if (version == onlineRevision) mutableState.update { it.copy(onlineCount = online.first, onlineText = online.second) }
    }

    /** 视频标签只在换稿件或分 P 变化时拉取；传入 cid 才能拿到 B 站返回的 `bgm` 与 `jump_url`。 */
    suspend fun loadTags(bvid: String, cid: Long = 0L) {
        if (bvid.isBlank()) return
        val version = ++tagsRevision
        val tags = repository.tags(bvid, cid).valueOr(emptyList())
        if (version == tagsRevision) mutableState.update { it.copy(tags = tags) }
    }

    suspend fun loadSubtitles(
        aid: Long,
        cid: Long,
        autoSelectPreferred: Boolean = false,
    ) = coroutineScope {
        val version = ++pageRevision
        // 旧字幕响应不能在切 P 后恢复旧字幕；列表仍等接口返回后再按偏好决定是否自动选轨。
        subtitleRevision++
        val resetAiSummary = state.value.chapterCid != cid &&
            state.value.aiSummaryCid != cid &&
            aiSummaryLoadingCid != cid
        if (resetAiSummary) {
            aiSummaryRevision++
            aiSummaryLoadingCid = 0L
        }
        mutableState.update {
            val next = it.copy(chapterCid = cid, chapters = emptyList())
            if (resetAiSummary) next.copy(aiSummaryState = VideoAiSummaryLoadState()) else next
        }
        val chapters = async { repository.chapters(aid, cid).valueOr(emptyList()) }
        val tracks = repository.subtitles(aid, cid).valueOr(emptyList())
        val preferredTrack = if (autoSelectPreferred) pickPreferredRewindSubtitleTrack(tracks) else null
        if (version == pageRevision) {
            val cueVersion = ++subtitleRevision
            mutableState.update {
                it.copy(
                    subtitles = tracks,
                    selectedSubtitle = preferredTrack,
                    subtitleCues = emptyList(),
                )
            }
            if (preferredTrack != null) {
                val cues = repository.subtitleCues(preferredTrack.url).valueOr(emptyList())
                if (version == pageRevision && cueVersion == subtitleRevision) {
                    mutableState.update { it.copy(subtitleCues = cues) }
                }
            }
        }
        val loadedChapters = chapters.await()
        if (version == pageRevision) mutableState.update { it.copy(chapterCid = cid, chapters = loadedChapters) }
    }

    suspend fun loadAiSummary(bvid: String, cid: Long, upMid: Long, force: Boolean = false) {
        if (bvid.isBlank() || cid <= 0L) return
        val current = state.value
        if (!force && cid == current.aiSummaryCid && current.aiSummary != null) return
        val version = ++aiSummaryRevision
        aiSummaryLoadingCid = cid
        mutableState.update {
            val nextAi = if (it.aiSummaryCid == cid) {
                it.aiSummaryState.copy(loading = true, error = null)
            } else {
                VideoAiSummaryLoadState(loading = true)
            }
            it.copy(aiSummaryState = nextAi)
        }
        try {
            val outcome = repository.aiSummary(bvid, cid, upMid)
            if (version == aiSummaryRevision) {
                aiSummaryLoadingCid = 0L
                val nextState = when (outcome) {
                    is Outcome.Success -> VideoAiSummaryLoadState(
                        cid = cid,
                        summary = outcome.value,
                        loading = false,
                        error = null,
                    )
                    is Outcome.Failure -> VideoAiSummaryLoadState(
                        cid = cid,
                        summary = null,
                        loading = false,
                        error = outcome.error.messageOr("AI 总结加载失败"),
                    )
                }
                mutableState.update { it.copy(aiSummaryState = nextState) }
            }
        } finally {
            if (version == aiSummaryRevision && state.value.aiSummaryLoading) {
                aiSummaryLoadingCid = 0L
                mutableState.update { it.copy(aiSummaryState = it.aiSummaryState.copy(loading = false)) }
            }
        }
    }

    suspend fun loadPreferredSubtitleCuesForExport(): Pair<List<SubtitleCue>, String> {
        val current = state.value
        if (current.subtitleCues.isNotEmpty()) {
            return current.subtitleCues to current.selectedSubtitle?.label.orEmpty()
        }
        val track = pickPreferredRewindSubtitleTrack(current.subtitles) ?: return emptyList<SubtitleCue>() to ""
        val cues = repository.subtitleCues(track.url).valueOr(emptyList())
        return cues to if (cues.isNotEmpty()) track.label else ""
    }

    suspend fun selectSubtitle(track: SubtitleTrack?) {
        val version = ++subtitleRevision
        mutableState.update { it.copy(selectedSubtitle = track) }
        if (track == null) {
            mutableState.update { it.copy(subtitleCues = emptyList()) }
            return
        }
        val cues = repository.subtitleCues(track.url).valueOr(emptyList())
        if (version == subtitleRevision) mutableState.update { it.copy(subtitleCues = cues) }
    }

    suspend fun reportDanmaku(report: DanmakuReport): Outcome<Unit> =
        if (report.valid) repository.reportDanmaku(report) else invalidDanmakuAction()

    private val mutableVotes = MutableStateFlow<Map<Pair<Long, Long>, DanmakuVote>>(emptyMap())
    val danmakuVotes = mutableVotes.asStateFlow()
    private val pendingVotes = mutableSetOf<Pair<Long, Long>>()
    private val pendingReads = mutableSetOf<Pair<Long, Long>>()

    suspend fun loadDanmakuVotes(cid: Long, ids: List<Long>) {
        if (cid <= 0) return
        val keys = ids.distinct().filter { it > 0 }.map { cid to it }.filter {
            it !in mutableVotes.value && it !in pendingVotes && pendingReads.add(it)
        }
        if (keys.isEmpty()) return
        try {
            val result = repository.danmakuVotes(cid, keys.map { it.second })
            if (result is Outcome.Success) mutableVotes.update { state ->
                state + result.value.mapKeys { cid to it.key }.filterKeys { it !in state && it !in pendingVotes }
            }
        } finally {
            pendingReads.removeAll(keys.toSet())
        }
    }

    suspend fun likeDanmaku(cid: Long, id: Long): Outcome<Boolean> {
        if (cid <= 0 || id <= 0) return invalidDanmakuAction()
        val key = cid to id
        if (!pendingVotes.add(key)) return invalidDanmakuAction("弹幕点赞正在处理，请稍后再试")
        val before = mutableVotes.value[key]
        val like = before?.liked != true
        var completed = false
        try {
            mutableVotes.update { it + (key to projectDanmakuVote(before, like)) }
            val result = repository.likeDanmaku(cid, id, like)
            if (result !is Outcome.Success) return result
            val confirmed = repository.danmakuVotes(cid, listOf(id))
            val server = (confirmed as? Outcome.Success)?.value?.get(id)?.takeIf { it.liked == result.value }
            mutableVotes.update { it + (key to (server ?: projectDanmakuVote(before, result.value))) }
            completed = true
            return result
        } finally {
            if (!completed) mutableVotes.update { if (before == null) it - key else it + (key to before) }
            pendingVotes.remove(key)
        }
    }

    private fun <T> invalidDanmakuAction(message: String = "弹幕操作参数无效"): Outcome<T> =
        Outcome.Failure(AppError.Unknown(message))

    private fun projectDanmakuVote(before: DanmakuVote?, liked: Boolean): DanmakuVote {
        val count = before?.likes?.let {
            when {
                before.liked == liked -> it
                liked && it < Long.MAX_VALUE -> it + 1
                !liked -> (it - 1).coerceAtLeast(0)
                else -> it
            }
        }
        return DanmakuVote(count, liked)
    }

    val danmakuModeration = DanmakuModerationStateHolder(repository)

    suspend fun sendDanmaku(post: DanmakuPost): Long? =
        (repository.sendDanmaku(post) as? Outcome.Success)?.value

    private fun <T> Outcome<T>.valueOr(fallback: T): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> fallback
    }

    private fun AppError.messageOr(fallback: String): String = when (this) {
        is AppError.Network -> message.ifBlank { fallback }
        is AppError.LoginExpired -> "登录已过期，请重新登录"
        is AppError.RiskControl -> message.ifBlank { fallback }
        is AppError.Parsing -> message.ifBlank { fallback }
        is AppError.Unknown -> message.ifBlank { fallback }
    }
}
