package com.aritxonly.bdfun.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.aritxonly.bdfun.core.application.BackgroundLoadContext
import com.aritxonly.bdfun.core.application.BackgroundQueueLoader
import com.aritxonly.bdfun.core.application.LocalVideoCollectionStateHolder
import com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.domain.SettingsPreferences
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.data.BiliApi
import com.aritxonly.bdfun.data.SettingsStore
import com.aritxonly.bdfun.infra.bili.BiliLibraryRepository
import com.aritxonly.bdfun.infra.playback.HyperMediaPreloadManager
import com.aritxonly.bdfun.infra.storage.AndroidSettingsPreferences
import com.aritxonly.bdfun.ui.AudioCoverStyle
import com.aritxonly.bdfun.ui.AudioFavoritePlaylistPort
import com.aritxonly.bdfun.ui.AudioListenScopePort
import com.aritxonly.bdfun.ui.AudioPreloadRequest
import com.aritxonly.bdfun.ui.AudioQueuePort
import com.aritxonly.bdfun.ui.AudioSleepTimerPort
import com.aritxonly.bdfun.ui.AudioVisualPort
import com.aritxonly.bdfun.ui.PlayerListenPorts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_PINNED_FOLDER_IDS = "listen.pinned_folder_ids"
private const val KEY_COVER_STYLE = "listen.cover_style"

/** 听视频偏好持久化：依托 SettingsPreferences 存储我的歌单置顶收藏夹 ID 与封面/黑胶视觉风格。 */
internal class ListenMusicPreferences(private val prefs: SettingsPreferences?) {
    private val mutablePinned = MutableStateFlow(readPinned())
    private val mutableStyle = MutableStateFlow(readStyle())

    val pinnedFolderIds = mutablePinned.asStateFlow()
    val coverStyle = mutableStyle.asStateFlow()

    fun togglePinFolder(folderId: Long) {
        val next = mutablePinned.value.toMutableSet().apply {
            if (!add(folderId)) remove(folderId)
        }
        mutablePinned.value = next
        prefs?.edit()?.putStringSet(KEY_PINNED_FOLDER_IDS, next.map { it.toString() }.toSet())?.apply()
    }

    fun setCoverStyle(style: AudioCoverStyle) {
        if (mutableStyle.value == style) return
        mutableStyle.value = style
        prefs?.edit()?.putString(KEY_COVER_STYLE, style.name)?.apply()
    }

    private fun readPinned(): Set<Long> =
        prefs?.getStringSet(KEY_PINNED_FOLDER_IDS, emptySet())
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()

    private fun readStyle(): AudioCoverStyle {
        val raw = prefs?.getString(KEY_COVER_STYLE, null) ?: return AudioCoverStyle.Vinyl
        return AudioCoverStyle.entries.firstOrNull { it.name == raw } ?: AudioCoverStyle.Vinyl
    }
}

/** 进程级听视频运行时总装：串联睡眠定时、队列歌单、纯音频预取与视觉偏好。 */
internal class ListenMusicRuntime(
    private val appContext: Context?,
    private val settings: SettingsStore,
    private val videos: VideoRepository,
    private val session: PlaybackSessionStateHolder,
    private val queue: PlaybackQueueStateHolder,
    private val localCollection: LocalVideoCollectionStateHolder,
    private val queueLoader: BackgroundQueueLoader,
    private val library: BiliLibraryRepository,
    private val prefs: ListenMusicPreferences,
) {
    init {
        val mainHandler = Handler(Looper.getMainLooper())
        session.setSleepTimerListener { message ->
            val ctx = appContext ?: return@setSleepTimerListener
            mainHandler.post { Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show() }
        }
    }

    fun requestNextEntryAudioOnly() = session.requestNextEntryAudioOnly()

    fun consumeNextEntryAudioOnly(): Boolean = session.consumeNextEntryAudioOnly()

    fun setSleepTimerCountdown(deadlineMs: Long) {
        if (deadlineMs > System.currentTimeMillis()) session.setSleepTimerCountdown(deadlineMs)
        else session.clearSleepTimer()
    }

    fun clearSleepTimer() = session.clearSleepTimer()

    fun clearListenListSelection() = session.clearListenListSelection()

    val sleepTimerState get() = session.state.value.sleepTimer

    fun createPlayerListenPorts(onToast: (String) -> Unit): PlayerListenPorts = PlayerListenPorts(
        sleepTimer = buildSleepTimerPort(),
        queue = AudioQueuePort(
            toggleShuffle = queue::toggleShuffle,
            moveItem = queue::moveItem,
            removeAt = queue::removeAt,
            playAt = queue::playAt,
            commitTarget = queue::commitTarget,
            next = queue::next,
            previous = queue::previous,
            favorites = AudioFavoritePlaylistPort(
                loadFavoriteFolders = library::folders,
                loadFolderVideos = library::videos,
                pinnedFolderIds = prefs.pinnedFolderIds,
                togglePinFolder = prefs::togglePinFolder,
                launchFolderPlaylist = { folder, items -> launchFolder(folder, items, onToast) },
            ),
            requestNextEntryAudioOnly = ::requestNextEntryAudioOnly,
            consumeNextEntryAudioOnly = ::consumeNextEntryAudioOnly,
            scope = AudioListenScopePort(
                selection = explicitSelectionFlow,
                selectScope = session::setListenListSelection,
                clearScope = session::clearListenListSelection,
                reconcileScope = { bvid, colId, status ->
                    session.reconcileListenListSelection(bvid, colId, status, queue.state.value)
                },
            ),
        ),
        visuals = AudioVisualPort(
            coverStyle = prefs.coverStyle,
            setCoverStyle = prefs::setCoverStyle,
            preloadNextAudio = ::preloadNextAudio,
        ),
    )

    private val sleepTimerFlow by lazy {
        SleepTimerStateFlowAdapter(session.state)
    }

    private val explicitSelectionFlow by lazy {
        SessionFieldFlowAdapter(session.state) { it.listenListSelection }
    }

    private fun buildSleepTimerPort() = AudioSleepTimerPort(
        state = sleepTimerFlow,
        setCountdown = ::setSleepTimerCountdown,
        setMode = { mode, deadline -> session.setSleepTimerMode(mode, deadline) },
        clear = ::clearSleepTimer,
        consumeTrackEndStop = session::consumeTrackEndSleepStop,
    )

    private fun launchFolder(
        folder: FavoriteFolder,
        items: List<VideoItem>,
        onToast: (String) -> Unit,
    ): VideoItem? {
        val first = items.firstOrNull() ?: return null
        queue.set(
            list = items,
            bvid = first.bvid,
            collectionTitle = folder.title,
            autoContinue = true,
            sourceLabel = "收藏夹",
            origin = PlaybackQueueOrigin.Playlist,
            launchMode = PlaybackQueueLaunchMode.ExplicitList,
        )
        localCollection.set(first.bvid, items, folder.title)
        session.setListenListSelection(ListenListSelection.SourceQueue(queue.generation()))
        session.requestNextEntryAudioOnly()
        onToast("已载入歌单「${folder.title}」")
        return first
    }

    private suspend fun preloadNextAudio(request: AudioPreloadRequest) {
        val ctx = appContext ?: return
        val detail = request.detail?.takeIf { it.bvid == request.bvid }
            ?: (videos.videoDetail(request.bvid) as? Outcome.Success)?.value
            ?: return
        val nextTrack = queueLoader.preloadNextAudioTrack(
            detail = detail,
            cid = request.cid,
            ctx = BackgroundLoadContext(
                quality = settings.wifiQualityPreference,
                codec = settings.codecPreference,
                cdn = settings.cdnService,
                loopMode = request.loopMode,
                audioOnly = request.audioOnly,
                autoPlayNext = request.autoPlayNext,
                singleTrackPlay = request.singleTrackPlay,
                explicitSelection = request.explicitSelection,
            ),
        ) ?: return
        val mediaKey = "${nextTrack.detail.bvid}:${nextTrack.cid}"
        val dash = nextTrack.playInfo?.let { buildPlaybackDashSource(it, settings.wifiQualityPreference, audioOnly = true) }
        val fallbackUrl = nextTrack.playInfo?.fallbackUrl ?: nextTrack.audioUrl
        val source = PlaybackSource(
            videoUrl = fallbackUrl,
            audioUrl = nextTrack.audioUrl,
            mediaKey = mediaKey,
            headers = mapOf("Referer" to "https://www.bilibili.com/video/${nextTrack.detail.bvid}/"),
            userAgent = BiliApi.UA,
            dash = dash,
            audioOnly = true,
        )
        HyperMediaPreloadManager.preload(ctx, mediaKey, source)
    }
}

private class SessionFieldFlowAdapter<T>(
    private val upstream: kotlinx.coroutines.flow.StateFlow<com.aritxonly.bdfun.core.application.PlaybackSessionState>,
    private val selector: (com.aritxonly.bdfun.core.application.PlaybackSessionState) -> T,
) : kotlinx.coroutines.flow.StateFlow<T> {
    override val replayCache get() = listOf(value)
    override val value get() = selector(upstream.value)
    override suspend fun collect(
        collector: kotlinx.coroutines.flow.FlowCollector<T>,
    ): Nothing {
        var last: Any? = Unset
        upstream.collect { state ->
            val current = selector(state)
            if (current != last) {
                last = current
                collector.emit(current)
            }
        }
    }
    private object Unset
}

private class SleepTimerStateFlowAdapter(
    private val upstream: kotlinx.coroutines.flow.StateFlow<com.aritxonly.bdfun.core.application.PlaybackSessionState>,
) : kotlinx.coroutines.flow.StateFlow<com.aritxonly.bdfun.core.domain.SleepTimerState> {
    override val replayCache get() = listOf(value)
    override val value get() = upstream.value.sleepTimer
    override suspend fun collect(
        collector: kotlinx.coroutines.flow.FlowCollector<com.aritxonly.bdfun.core.domain.SleepTimerState>,
    ): Nothing {
        var last: com.aritxonly.bdfun.core.domain.SleepTimerState? = null
        upstream.collect { state ->
            val current = state.sleepTimer
            if (current != last) {
                last = current
                collector.emit(current)
            }
        }
    }
}

internal fun createListenMusicRuntime(
    context: Context?,
    api: BiliApi,
    settings: SettingsStore,
    videos: VideoRepository,
    session: PlaybackSessionStateHolder,
    queue: PlaybackQueueStateHolder,
    localCollection: LocalVideoCollectionStateHolder,
    queueLoader: BackgroundQueueLoader,
) = ListenMusicRuntime(
    appContext = context?.applicationContext,
    settings = settings,
    videos = videos,
    session = session,
    queue = queue,
    localCollection = localCollection,
    queueLoader = queueLoader,
    library = BiliLibraryRepository(api),
    prefs = ListenMusicPreferences(context?.let(::AndroidSettingsPreferences)),
)
