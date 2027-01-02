package com.aritxonly.bdfun.feature.music.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.BgmRepository
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.core.model.music.BgmTrackSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class MusicSheetPage { Discovery, Info, Comments }

internal const val BGM_VIDEO_PAGE_STEP = 30

internal data class BgmDiscoveryUiState(
    val aid: Long = 0L,
    val cid: Long = 0L,
    val tracks: List<BgmTrackSummary> = emptyList(),
    val selectedMusicId: String = "",
    val detail: BgmDetail? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val videos: List<BgmRecommendVideo> = emptyList(),
    val videosLoading: Boolean = false,
    val videosError: String? = null,
    val page: MusicSheetPage = MusicSheetPage.Discovery,
    val visibleVideoCount: Int = BGM_VIDEO_PAGE_STEP,
) {
    val showingInfo: Boolean get() = page == MusicSheetPage.Info
    val selectedTrack: BgmTrackSummary?
        get() = tracks.firstOrNull { it.musicId == selectedMusicId } ?: tracks.firstOrNull()
    val visibleVideos: List<BgmRecommendVideo>
        get() = if (videos.size <= visibleVideoCount) videos else videos.subList(0, visibleVideoCount)
    val hasMoreVideos: Boolean get() = visibleVideoCount < videos.size
}

/**
 * 「发现音乐」半屏弹层的状态持有者：管理视频内多首 BGM 列表、当前曲目详情、
 * 同款视频列表（单次最多 300 条，内存分段渐进渲染）、想听切换及子视图切换。
 */
internal class BgmDiscoveryStateHolder(
    private val repository: BgmRepository,
    private val scope: CoroutineScope,
    private val isLoggedIn: () -> Boolean = { true },
) {
    private val mutableState = MutableStateFlow(BgmDiscoveryUiState())
    val state = mutableState.asStateFlow()

    private var openGeneration = 0L
    private var trackGeneration = 0L
    private var detailGeneration = 0L
    private var videosGeneration = 0L
    private val pendingWishes = mutableSetOf<String>()

    fun open(aid: Long, cid: Long, initialMusicId: String) {
        val targetId = initialMusicId.trim()
        if (targetId.isEmpty()) return
        val current = mutableState.value
        val sameTarget = current.aid == aid && current.cid == cid && current.selectedMusicId == targetId
        if (sameTarget && (current.detail != null || current.detailLoading)) {
            mutableState.update { it.copy(page = MusicSheetPage.Discovery) }
            return
        }
        val gen = ++openGeneration
        mutableState.value = BgmDiscoveryUiState(
            aid = aid,
            cid = cid,
            tracks = listOf(BgmTrackSummary(musicId = targetId, title = "正在加载…")),
            selectedMusicId = targetId,
            detailLoading = true,
            videosLoading = true,
        )
        scope.launch {
            val loadedTracks = (repository.videoBgms(aid, cid) as? Outcome.Success)
                ?.value
                ?.filter { it.musicId.isNotBlank() }
                ?.distinctBy { it.musicId }
                .orEmpty()
            if (gen != openGeneration) return@launch
            if (loadedTracks.isNotEmpty()) {
                val merged = if (loadedTracks.any { it.musicId == targetId }) loadedTracks
                else listOf(BgmTrackSummary(musicId = targetId, title = targetId)) + loadedTracks
                mutableState.update { it.copy(tracks = merged) }
            }
        }
        loadTrack(targetId)
    }

    fun selectTrack(musicId: String) {
        val id = musicId.trim()
        if (id.isEmpty() || id == mutableState.value.selectedMusicId) return
        mutableState.update {
            it.copy(
                selectedMusicId = id,
                detail = null,
                detailLoading = true,
                detailError = null,
                videos = emptyList(),
                videosLoading = true,
                videosError = null,
                page = MusicSheetPage.Discovery,
                visibleVideoCount = BGM_VIDEO_PAGE_STEP,
            )
        }
        loadTrack(id)
    }

    fun loadMoreVideos() {
        mutableState.update { state ->
            if (state.visibleVideoCount >= state.videos.size) state
            else state.copy(visibleVideoCount = (state.visibleVideoCount + BGM_VIDEO_PAGE_STEP).coerceAtMost(state.videos.size))
        }
    }

    suspend fun refreshCurrent() {
        val id = mutableState.value.selectedMusicId
        if (id.isBlank()) return
        val gen = ++trackGeneration
        val dRev = ++detailGeneration
        val vRev = ++videosGeneration
        mutableState.update { it.copy(detailError = null, videosError = null) }
        fetchDetail(gen, dRev, id)
        fetchVideos(gen, vRev, id, resetSlice = true)
    }

    suspend fun toggleWishListen(): String? {
        if (!isLoggedIn()) return "请先登录"
        val current = mutableState.value.detail ?: return null
        val id = current.musicId
        if (id.isBlank() || !pendingWishes.add(id)) return null
        val targetWish = !current.wishListen
        val nextCount = (current.wishCount + if (targetWish) 1L else -1L).coerceAtLeast(0L)
        mutableState.update { state ->
            val d = state.detail ?: return@update state
            if (d.musicId != id) state
            else state.copy(detail = d.copy(stats = d.stats.copy(wishListen = targetWish, wishCount = nextCount)))
        }
        return try {
            val outcome = repository.setWishListen(id, targetWish)
            if (outcome is Outcome.Success && outcome.value) {
                if (targetWish) "已加入想听" else "已取消想听"
            } else {
                mutableState.update { state ->
                    val d = state.detail ?: return@update state
                    if (d.musicId != id) state
                    else state.copy(detail = d.copy(stats = d.stats.copy(wishListen = current.wishListen, wishCount = current.wishCount)))
                }
                (outcome as? Outcome.Failure)?.error?.messageOr("操作失败") ?: "操作失败"
            }
        } finally {
            pendingWishes.remove(id)
        }
    }

    fun showInfo(show: Boolean) {
        mutableState.update { it.copy(page = if (show) MusicSheetPage.Info else MusicSheetPage.Discovery) }
    }

    fun showComments() {
        mutableState.update { it.copy(page = MusicSheetPage.Comments) }
    }

    fun navigateBack(): Boolean = when (mutableState.value.page) {
        MusicSheetPage.Comments -> {
            mutableState.update { it.copy(page = MusicSheetPage.Info) }
            true
        }
        MusicSheetPage.Info -> {
            mutableState.update { it.copy(page = MusicSheetPage.Discovery) }
            true
        }
        MusicSheetPage.Discovery -> false
    }

    fun retryDetail() {
        val id = mutableState.value.selectedMusicId
        if (id.isBlank()) return
        val gen = trackGeneration
        val rev = ++detailGeneration
        mutableState.update { it.copy(detailLoading = true, detailError = null) }
        scope.launch { fetchDetail(gen, rev, id) }
    }

    fun retryVideos() {
        val id = mutableState.value.selectedMusicId
        if (id.isBlank()) return
        val gen = trackGeneration
        val rev = ++videosGeneration
        mutableState.update { it.copy(videosLoading = true, videosError = null) }
        scope.launch { fetchVideos(gen, rev, id) }
    }

    private fun loadTrack(musicId: String) {
        val gen = ++trackGeneration
        val dRev = ++detailGeneration
        val vRev = ++videosGeneration
        scope.launch {
            val detailJob = async { fetchDetail(gen, dRev, musicId) }
            val videosJob = async { fetchVideos(gen, vRev, musicId) }
            detailJob.await()
            videosJob.await()
        }
    }

    private suspend fun fetchDetail(gen: Long, rev: Long, musicId: String) {
        val outcome = repository.detail(musicId)
        if (gen != trackGeneration || rev != detailGeneration) return
        when (outcome) {
            is Outcome.Success -> {
                val detail = outcome.value
                mutableState.update { state ->
                    val updatedTracks = state.tracks.map { track ->
                        if (track.musicId == musicId) {
                            track.copy(
                                title = detail.title.ifBlank { track.title },
                                artist = detail.artist.ifBlank { track.artist },
                                coverUrl = detail.coverUrl.ifBlank { track.coverUrl },
                            )
                        } else track
                    }
                    state.copy(
                        tracks = updatedTracks,
                        detail = detail,
                        detailLoading = false,
                        detailError = null,
                    )
                }
            }
            is Outcome.Failure -> mutableState.update {
                it.copy(detailLoading = false, detailError = outcome.error.messageOr("音乐详情加载失败"))
            }
        }
    }

    private suspend fun fetchVideos(gen: Long, rev: Long, musicId: String, resetSlice: Boolean = false) {
        val outcome = repository.recommendVideos(musicId)
        if (gen != trackGeneration || rev != videosGeneration) return
        when (outcome) {
            is Outcome.Success -> {
                val deduped = outcome.value.distinctBy { it.bvid.ifBlank { "av${it.aid}" } }
                mutableState.update {
                    it.copy(
                        videos = deduped,
                        videosLoading = false,
                        videosError = null,
                        visibleVideoCount = if (resetSlice) BGM_VIDEO_PAGE_STEP else it.visibleVideoCount,
                    )
                }
            }
            is Outcome.Failure -> mutableState.update {
                it.copy(videosLoading = false, videosError = outcome.error.messageOr("同款视频加载失败"))
            }
        }
    }
}
