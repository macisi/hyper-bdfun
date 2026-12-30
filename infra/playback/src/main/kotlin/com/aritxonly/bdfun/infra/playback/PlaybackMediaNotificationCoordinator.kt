package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaSession
import java.lang.ref.WeakReference
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private const val MAX_CACHED_ARTWORKS = 4

/**
 * 进程容器（`AppContainer`）持有的媒体通知与系统会话协调器：
 * 统一管理前台播放页栈、Android 12+ 前台保活服务状态机、双通道封面缓存，
 * 以及带代次校验的单队列串行通知发布通道，消除跨页面/跨线程的僵尸通知与交棒竞态。
 */
class PlaybackMediaNotificationCoordinator internal constructor(
    private val platform: NotificationPlatformPort,
    private val artworkLoader: NotificationArtworkLoader,
    private val notificationExecutor: Executor,
    private val ownedExecutor: ExecutorService? = null,
) {
    constructor(context: Context? = null) : this(
        defaultExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "teak-media-notify").apply { isDaemon = true }
        },
        context = context,
    )

    private constructor(defaultExecutor: ExecutorService, context: Context?) : this(
        platform = AndroidNotificationPlatformAdapter(context?.applicationContext),
        artworkLoader = CoilNotificationArtworkLoader(context?.applicationContext),
        notificationExecutor = defaultExecutor,
        ownedExecutor = defaultExecutor,
    )

    internal constructor(context: Context?, notificationExecutor: Executor) : this(
        platform = AndroidNotificationPlatformAdapter(context?.applicationContext),
        artworkLoader = CoilNotificationArtworkLoader(context?.applicationContext),
        notificationExecutor = notificationExecutor,
        ownedExecutor = null,
    )

    internal enum class ServiceLifecycle { Idle, Starting, Running, Stopping }

    companion object {
        const val CHANNEL_ID = "teak_playback"
        const val NOTIFICATION_ID = 4201
    }

    private val lock = Any()
    private val pages = mutableListOf<WeakReference<NotificationPageHost>>()
    private val artworkCache = object : LinkedHashMap<String, CachedArtwork>(MAX_CACHED_ARTWORKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedArtwork>?): Boolean =
            size > MAX_CACHED_ARTWORKS
    }
    private val notificationGeneration = AtomicLong(0L)

    private var serviceLifecycle = ServiceLifecycle.Idle
    private var service: NotificationServiceHost? = null
    private var contentIntentOwner: Any? = null
    private var contentIntentProvider: (() -> PendingIntent?)? = null
    @Volatile
    private var closed = false

    internal val currentServiceLifecycle: ServiceLifecycle
        get() = synchronized(lock) { serviceLifecycle }

    internal fun currentNotificationGeneration(): Long = notificationGeneration.get()

    internal fun activePage(): NotificationPageHost? = synchronized(lock) { pruneAndPeekPageLocked() }

    internal fun isActivePage(page: NotificationPageHost): Boolean = activePage() === page

    private fun pruneAndPeekPageLocked(): NotificationPageHost? {
        while (pages.isNotEmpty()) {
            val candidate = pages.last().get()
            if (candidate != null) return candidate
            pages.removeAt(pages.lastIndex)
        }
        return null
    }

    internal fun bindContext(context: Context) {
        platform.bindContext(context)
        (artworkLoader as? CoilNotificationArtworkLoader)?.bindContext(context)
    }

    internal fun ensureChannel(context: Context) {
        bindContext(context)
        platform.ensureChannel(context)
    }

    internal fun setContentIntentProvider(owner: Any, provider: () -> PendingIntent?) {
        val currentProvider = synchronized(lock) {
            contentIntentOwner = owner
            contentIntentProvider = provider
            provider
        }
        platform.refreshSessionActivity(currentProvider)
    }

    internal fun clearContentIntentProvider(owner: Any) {
        synchronized(lock) {
            if (contentIntentOwner === owner) {
                contentIntentOwner = null
                contentIntentProvider = null
            }
        }
    }

    internal fun resolveContentIntent(context: Context): PendingIntent? {
        val provider = synchronized(lock) { contentIntentProvider }
        return platform.resolveContentIntent(context, provider)
    }

    internal fun refreshSessionActivity() {
        val provider = synchronized(lock) { contentIntentProvider }
        platform.refreshSessionActivity(provider)
    }

    internal fun currentMetadata(): SessionMediaMetadata = platform.currentMetadata()

    internal fun player(context: Context): SessionPlayerAdapter {
        bindContext(context)
        return platform.player(context)
    }

    internal fun session(context: Context): MediaSession {
        bindContext(context)
        val provider = synchronized(lock) { contentIntentProvider }
        return platform.session(context, provider)
    }

    internal fun publishNotification(
        context: Context,
        expectedGen: Long,
        isCancelled: () -> Boolean,
        notification: Notification,
    ) {
        bindContext(context)
        enqueueNotification(expectedGen, isCancelled, notification)
    }

    internal fun enqueueNotification(
        expectedGen: Long,
        isCancelled: () -> Boolean = { false },
        payload: Any,
    ) {
        if (closed) return
        runCatching {
            notificationExecutor.execute {
                if (closed || isCancelled() || notificationGeneration.get() != expectedGen) return@execute
                platform.notify(payload)
            }
        }
    }

    internal fun artworkFor(url: String?): CachedArtwork? {
        if (url.isNullOrBlank()) return null
        return synchronized(lock) { artworkCache[url] }
    }

    internal fun rememberArtwork(url: String, cached: CachedArtwork) {
        if (url.isBlank()) return
        synchronized(lock) {
            if (!closed) artworkCache[url] = cached
        }
    }

    internal suspend fun resolveArtwork(url: String?, context: Context? = null): CachedArtwork? {
        if (context != null) bindContext(context)
        if (url.isNullOrBlank()) return null
        artworkFor(url)?.let { return it }
        val loaded = artworkLoader.load(url) ?: return null
        rememberArtwork(url, loaded)
        return loaded
    }

    internal fun attachPage(page: NotificationPageHost) {
        val attachedService = synchronized(lock) {
            if (closed) return
            notificationGeneration.incrementAndGet()
            pages.removeAll { it.get() == null || it.get() === page }
            pages += WeakReference(page)
            service
        }
        attachedService?.onPageAttached()
        page.onAcquireControl()
    }

    internal fun releasePage(page: NotificationPageHost) {
        var nextPage: NotificationPageHost? = null
        var handoffService: NotificationServiceHost? = null
        var becameUnused = false
        synchronized(lock) {
            val wasOwner = pruneAndPeekPageLocked() === page
            pages.removeAll { it.get() == null || it.get() === page }
            if (!wasOwner) return
            notificationGeneration.incrementAndGet()
            nextPage = pruneAndPeekPageLocked()
            if (nextPage == null) {
                if (service != null) {
                    handoffService = service
                } else {
                    becameUnused = true
                }
            }
        }
        when {
            nextPage != null -> nextPage.onAcquireControl()
            handoffService != null -> handoffService.onPageReleased()
            becameUnused -> {
                platform.clearTransportHandler()
                releaseIfUnused()
            }
        }
    }

    internal fun startKeepAlive(
        context: Context,
        serviceClass: Class<out Service>,
        startAction: String,
    ) {
        bindContext(context)
        startKeepAliveWith {
            ContextCompat.startForegroundService(
                context,
                Intent(context, serviceClass).setAction(startAction),
            )
            true
        }
    }

    internal fun startKeepAliveWith(startServiceCommand: () -> Boolean) {
        if (!reserveServiceStart()) return
        val started = runCatching { startServiceCommand() }.getOrDefault(false)
        if (!started) cancelFailedStart()
    }

    internal fun reserveServiceStart(): Boolean = synchronized(lock) {
        if (closed) return false
        when (serviceLifecycle) {
            ServiceLifecycle.Starting, ServiceLifecycle.Running -> false
            ServiceLifecycle.Stopping -> {
                val needsRestart = service != null
                serviceLifecycle = ServiceLifecycle.Starting
                needsRestart
            }
            ServiceLifecycle.Idle -> {
                serviceLifecycle = ServiceLifecycle.Starting
                true
            }
        }
    }

    /** 标记服务已进入 onStartCommand，并返回启动排队期间是否收到过停止请求。 */
    internal fun attachService(owner: NotificationServiceHost): Boolean = synchronized(lock) {
        val stopRequested = serviceLifecycle == ServiceLifecycle.Stopping
        service = owner
        serviceLifecycle = ServiceLifecycle.Running
        stopRequested
    }

    internal fun stopKeepAlive(context: Context) {
        bindContext(context)
        stopKeepAlive()
    }

    /**
     * 停止保活服务。若 `startForegroundService()` 仍在排队尚未到达 `onStartCommand()`，
     * 仅标记 Stopping，等 `onStartCommand()` 先满足 `startForeground()` 契约后自行停止，
     * 避免 Android 12+ 前台服务超时崩溃。
     */
    internal fun stopKeepAlive() {
        var toStop: NotificationServiceHost? = null
        var checkUnused = false
        synchronized(lock) {
            when (serviceLifecycle) {
                ServiceLifecycle.Starting -> serviceLifecycle = ServiceLifecycle.Stopping
                ServiceLifecycle.Stopping -> Unit
                ServiceLifecycle.Running -> {
                    serviceLifecycle = ServiceLifecycle.Stopping
                    toStop = service
                }
                ServiceLifecycle.Idle -> {
                    toStop = service
                    checkUnused = true
                }
            }
        }
        toStop?.stopPlaybackForeground()
        if (checkUnused) releaseIfUnused()
    }

    internal fun detachService(owner: NotificationServiceHost) {
        val detached = synchronized(lock) {
            if (service !== owner) return@synchronized false
            service = null
            if (serviceLifecycle != ServiceLifecycle.Starting) {
                serviceLifecycle = ServiceLifecycle.Idle
            }
            true
        }
        if (detached) releaseIfUnused()
    }

    /** 仅在 `startForegroundService()` 同步抛异常（不会再触发 `onStartCommand()`）时回滚 Starting 状态。 */
    internal fun cancelFailedStart() {
        synchronized(lock) {
            if (serviceLifecycle == ServiceLifecycle.Starting || serviceLifecycle == ServiceLifecycle.Stopping) {
                serviceLifecycle = ServiceLifecycle.Idle
            }
        }
        releaseIfUnused()
    }

    private fun releaseIfUnused() {
        val cancelGen = synchronized(lock) {
            if (pruneAndPeekPageLocked() != null ||
                service != null ||
                serviceLifecycle == ServiceLifecycle.Starting ||
                serviceLifecycle == ServiceLifecycle.Stopping
            ) {
                return
            }
            artworkCache.clear()
            notificationGeneration.incrementAndGet()
        }
        platform.releaseSessionAndPlayer()
        runCatching {
            notificationExecutor.execute {
                if (notificationGeneration.get() == cancelGen) {
                    platform.cancelNotification()
                }
            }
        }
    }

    fun close() {
        val serviceToStop = synchronized(lock) {
            if (closed) return
            closed = true
            pages.clear()
            artworkCache.clear()
            contentIntentOwner = null
            contentIntentProvider = null
            val currentService = service
            service = null
            serviceLifecycle = ServiceLifecycle.Idle
            notificationGeneration.incrementAndGet()
            currentService
        }
        serviceToStop?.stopPlaybackForeground()
        platform.releaseSessionAndPlayer()
        runCatching {
            notificationExecutor.execute { platform.cancelNotification() }
        }
        ownedExecutor?.shutdown()
    }
}
