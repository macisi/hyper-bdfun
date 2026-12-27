@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.ComponentCallbacks2
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import com.aritxonly.bdfun.core.application.PlaybackSource
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * 基于 [DefaultPreloadManager] 的全局有界媒体源预加载管理器：
 * - 严格保持最多 [MAX_PRELOAD_SOURCES]（2 条）活跃预加载项，超限按 FIFO 驱逐最旧项并 `remove` 释放缓冲；
 * - 复用单一轻量 [RenderersFactory] 与独立后台 `preloadLooper`，确保 `DefaultPreloadManager` 自身在主线程
 *   `applicationLooper` 上串行访问；
 * - 消费端调用 [takeMediaSource] 一次性取走；当目标 `ExoPlayer` 与 `preloadLooper` 一致时直接零拷贝移交
 *   `PreloadMediaSource`，若目标播放器持有独立 `playbackLooper` 则在释放预加载 Period 的同时返回共享
 *   [PlaybackReplayCache] 已热身的无锁源，彻底规避跨 Looper `IllegalStateException` 与内存泄漏；
 * - 响应 `TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_RUNNING_CRITICAL` 调用 `invalidate()` 并清空未起播缓冲。
 */
object HyperMediaPreloadManager {
    const val MAX_PRELOAD_SOURCES = 2
    private const val PRELOAD_DURATION_MS = 2_000L

    private data class SourceSignature(
        val videoUrl: String,
        val audioUrl: String,
        val audioOnly: Boolean,
        val dashSignature: String?,
    ) {
        fun matches(other: PlaybackSource): Boolean {
            val otherDash = other.dash?.manifest?.takeIf { it.isNotBlank() }?.playbackSignature()
            if (dashSignature != null || otherDash != null) {
                return dashSignature != null && dashSignature == otherDash
            }
            return videoUrl == other.videoUrl && audioUrl == other.audioUrl.orEmpty() && audioOnly == other.audioOnly
        }

        companion object {
            fun from(source: PlaybackSource): SourceSignature = SourceSignature(
                videoUrl = source.videoUrl,
                audioUrl = source.audioUrl.orEmpty(),
                audioOnly = source.audioOnly,
                dashSignature = source.dash?.manifest?.takeIf { it.isNotBlank() }?.playbackSignature(),
            )
        }
    }

    private data class PreloadEntry(
        val mediaKey: String,
        val signature: SourceSignature,
        val mediaItem: MediaItem,
        val rankingIndex: Int,
    )

    private val lock = Any()
    private val memoryTrimmed = AtomicBoolean(false)
    private val rankingSequence = AtomicInteger(0)
    private val entries = LinkedHashMap<String, PreloadEntry>()
    private val handedOffItems = ArrayDeque<MediaItem>()
    private var networkWatch: AutoCloseable? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var preloadThread: HandlerThread? = null

    @Volatile
    private var preloadManager: DefaultPreloadManager? = null

    @Volatile
    private var sharedRenderersFactory: RenderersFactory? = null

    internal val currentPreloadLooper: Looper?
        get() = preloadThread?.looper

    /** 返回与 `DefaultPreloadManager` 共享的存活后台 `Looper`，用于零拷贝 `PreloadMediaSource` 移交。 */
    internal fun ensurePreloadLooper(): Looper = synchronized(lock) {
        val existing = preloadThread?.takeIf { it.isAlive }
        if (existing != null) return@synchronized existing.looper
        HandlerThread("bdFun-MediaPreload", Process.THREAD_PRIORITY_AUDIO)
            .apply { start() }
            .also { preloadThread = it }
            .looper
    }

    internal val activePreloadCount: Int
        get() = synchronized(lock) { entries.size }

    internal val underlyingSourceCount: Int
        get() = synchronized(lock) { preloadManager?.sourceCount ?: 0 }

    /** 绑定应用级 Context（幂等轻量调用，不提前启动后台线程）。 */
    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext ?: context
        }
    }

    fun preload(context: Context, mediaKey: String, source: PlaybackSource) {
        init(context)
        preload(mediaKey, source)
    }

    fun preload(mediaKey: String, source: PlaybackSource) {
        val key = mediaKey.trim()
        if (key.isEmpty() || (source.videoUrl.isBlank() && source.audioUrl.isNullOrBlank())) return
        val ctx = appContext ?: return
        runOnMainLooper {
            preloadOnMain(ctx, key, source)
        }
    }

    /** 命中时一次性消费并返回已预加载的 [MediaSource]；未命中、参数不匹配或已驱逐时返回 `null`。 */
    fun takeMediaSource(mediaKey: String, source: PlaybackSource): MediaSource? {
        val key = mediaKey.trim()
        if (key.isEmpty()) return null
        return synchronized(lock) {
            val entry = entries[key] ?: return@synchronized null
            if (!entry.signature.matches(source)) return@synchronized null
            entries.remove(key)
            val manager = preloadManager ?: return@synchronized null
            val preloaded = manager.getMediaSource(entry.mediaItem) ?: return@synchronized null
            trackHandedOffLocked(manager, entry.mediaItem)
            preloaded
        }
    }

    /**
     * 供 [Media3PlaybackController] 在 `prepareSource` 中优先消费已预加载源：
     * - 若命中且目标 `ExoPlayer` 与 `preloadLooper` 一致（且无需 `DashMediaSource` 类型直连），直接复用 `PreloadMediaSource`；
     * - 若目标 `ExoPlayer` 运行在独立 `playbackLooper`（或为需原位切档的 DASH 源），消费命中项并释放后台预加载持有，
     *   交回共享 [PlaybackReplayCache] 已预热分片的原生源。
     */
    internal fun consumeOrBuildMediaSource(
        mediaKey: String?,
        source: PlaybackSource,
        playerDataFactory: DataSource.Factory,
        playerPlaybackLooper: Looper,
        recovering: Boolean = false,
    ): MediaSource {
        if (!mediaKey.isNullOrBlank()) {
            val preloaded = if (recovering) null else takeMediaSource(mediaKey, source)
            if (preloaded != null) {
                if (playerPlaybackLooper == currentPreloadLooper && source.dash == null) {
                    return preloaded
                }
                releaseHandedOffMediaSource(preloaded)
            } else {
                // 单档预加载与全清单播放的签名不同，磁盘上的媒体字节仍可复用。
                discardPreload(mediaKey)
            }
        }
        return buildMedia3Source(source, playerDataFactory)
    }

    private fun discardPreload(mediaKey: String) {
        runOnMainLooper {
            synchronized(lock) {
                entries.remove(mediaKey.trim())?.let { preloadManager?.remove(it.mediaItem) }
            }
        }
    }

    @Suppress("DEPRECATION")
    fun shouldTrimMemory(level: Int): Boolean =
        level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL

    fun trimMemory(level: Int) {
        if (!shouldTrimMemory(level)) return
        memoryTrimmed.set(true)
        val hasWork = synchronized(lock) {
            preloadManager != null || entries.isNotEmpty() || handedOffItems.isNotEmpty()
        }
        if (!hasWork) return
        runOnMainLooper {
            synchronized(lock) {
                val manager = preloadManager
                entries.clear()
                handedOffItems.clear()
                if (manager != null) {
                    manager.invalidate()
                    manager.reset()
                }
            }
        }
    }

    fun release() {
        val hasManager = synchronized(lock) {
            preloadManager != null || preloadThread != null || entries.isNotEmpty()
        }
        if (!hasManager) {
            memoryTrimmed.set(false)
            return
        }
        runOnMainLooper {
            val managerToRelease: DefaultPreloadManager?
            val threadToQuit: HandlerThread?
            synchronized(lock) {
                runCatching { networkWatch?.close() }
                networkWatch = null
                entries.clear()
                handedOffItems.clear()
                managerToRelease = preloadManager
                preloadManager = null
                threadToQuit = preloadThread
                preloadThread = null
            }
            memoryTrimmed.set(false)
            runCatching { managerToRelease?.release() }
            runCatching { threadToQuit?.quitSafely() }
        }
    }

    private fun preloadOnMain(context: Context, mediaKey: String, source: PlaybackSource) {
        if (!context.allowsMediaPreload()) return
        memoryTrimmed.set(false)
        synchronized(lock) {
            if (networkWatch == null) {
                networkWatch = context.watchMediaPreloadNetwork { stopMeteredPreloads(context) }
            }
            val manager = obtainOrCreateManagerLocked(context)
            val signature = SourceSignature.from(source)
            val existing = entries[mediaKey]
            if (existing != null) {
                if (existing.signature == signature && manager.getMediaSource(existing.mediaItem) != null) {
                    entries.remove(mediaKey)
                    entries[mediaKey] = existing
                    manager.invalidate()
                    return
                }
                entries.remove(mediaKey)
                manager.remove(existing.mediaItem)
            }
            while (entries.size >= MAX_PRELOAD_SOURCES) {
                val oldestKey = entries.keys.first()
                val evicted = entries.remove(oldestKey)
                if (evicted != null) {
                    manager.remove(evicted.mediaItem)
                }
            }
            val dataFactory = buildPreloadDataSourceFactory(context, source)
            val keyedSource = buildKeyedPreloadMediaSource(mediaKey, source, dataFactory)
            val rankingIndex = rankingSequence.getAndIncrement()
            manager.add(keyedSource, rankingIndex)
            entries[mediaKey] = PreloadEntry(
                mediaKey = mediaKey,
                signature = signature,
                mediaItem = keyedSource.mediaItem,
                rankingIndex = rankingIndex,
            )
            manager.invalidate()
        }
    }

    private fun stopMeteredPreloads(context: Context) {
        runOnMainLooper {
            if (context.allowsMediaPreload()) return@runOnMainLooper
            synchronized(lock) {
                preloadManager?.removeMediaItems(entries.values.map { it.mediaItem })
                entries.clear()
            }
        }
    }

    private fun obtainOrCreateManagerLocked(context: Context): DefaultPreloadManager {
        preloadManager?.let { return it }
        val thread = preloadThread?.takeIf { it.isAlive } ?: HandlerThread(
            "bdFun-MediaPreload",
            Process.THREAD_PRIORITY_AUDIO,
        ).apply { start() }.also { preloadThread = it }
        val renderers = sharedRenderersFactory ?: TeakAudioRenderersFactory(context, loudnessEq = false)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(TeakHardwareVideoCodecSelector(mode = 0))
            .also { sharedRenderersFactory = it }
        val statusControl = TargetPreloadStatusControl<Int, DefaultPreloadManager.PreloadStatus> { _ ->
            if (memoryTrimmed.get()) {
                DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
            } else {
                DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(0L, PRELOAD_DURATION_MS)
            }
        }
        return DefaultPreloadManager.Builder(context, statusControl)
            .setRenderersFactory(renderers)
            .setPreloadLooper(thread.looper)
            .build()
            .also { preloadManager = it }
    }

    private fun trackHandedOffLocked(manager: DefaultPreloadManager, item: MediaItem) {
        handedOffItems.remove(item)
        handedOffItems.addLast(item)
        while (handedOffItems.size > MAX_PRELOAD_SOURCES) {
            val stale = handedOffItems.removeFirst()
            manager.remove(stale)
        }
    }

    private fun releaseHandedOffMediaSource(mediaSource: MediaSource) {
        runOnMainLooper {
            synchronized(lock) {
                handedOffItems.remove(mediaSource.mediaItem)
                preloadManager?.remove(mediaSource)
            }
        }
    }

    private fun buildPreloadDataSourceFactory(context: Context, source: PlaybackSource): DataSource.Factory {
        val http = HyperHttpEngineFactory.createFactory(
            context = context,
            userAgent = source.userAgent,
            headers = source.headers,
            connectTimeoutMs = 5_000,
            readTimeoutMs = 10_000,
        )
        return PlaybackReplayCache.wrap(context, DefaultDataSource.Factory(context, http))
    }

    private fun buildKeyedPreloadMediaSource(
        mediaKey: String,
        source: PlaybackSource,
        data: DataSource.Factory,
    ): MediaSource {
        val dash = source.dash
        if (dash != null && dash.manifest.isNotBlank()) {
            val manifest = DataSource.Factory { ByteArrayDataSource(dash.manifest.toByteArray()) }
            val dashItem = MediaItem.Builder()
                .setMediaId(mediaKey)
                .setUri(Uri.parse("memory://preload/${Uri.encode(mediaKey)}/video.mpd"))
                .setMimeType(MimeTypes.APPLICATION_MPD)
                .build()
            return DashMediaSource.Factory(DefaultDashChunkSource.Factory(data), manifest)
                .createMediaSource(dashItem)
        }
        val audioUrl = source.audioUrl
        if (source.audioOnly && !audioUrl.isNullOrBlank()) {
            val audioItem = MediaItem.Builder()
                .setMediaId("$mediaKey#audio")
                .setUri(audioUrl)
                .build()
            return ProgressiveMediaSource.Factory(data).createMediaSource(audioItem)
        }
        val videoItem = MediaItem.Builder()
            .setMediaId(mediaKey)
            .setUri(source.videoUrl)
            .build()
        val video: MediaSource = ProgressiveMediaSource.Factory(data).createMediaSource(videoItem)
        return if (audioUrl.isNullOrBlank()) {
            video
        } else {
            val audioItem = MediaItem.Builder()
                .setMediaId("$mediaKey#audio")
                .setUri(audioUrl)
                .build()
            MergingMediaSource(video, ProgressiveMediaSource.Factory(data).createMediaSource(audioItem))
        }
    }

    private inline fun runOnMainLooper(crossinline block: () -> Unit) {
        val mainLooper = Looper.getMainLooper()
        if (Looper.myLooper() == mainLooper) {
            block()
        } else {
            Handler(mainLooper).post { block() }
        }
    }
}
