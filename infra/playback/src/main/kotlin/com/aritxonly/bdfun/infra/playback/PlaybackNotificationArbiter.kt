@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** 主线程上管理通知所有者。页面交给保活服务时，系统继续看到同一条通知和同一个 Media3 会话。 */
internal object PlaybackNotificationArbiter {
    const val CHANNEL_ID = "teak_playback"
    const val NOTIFICATION_ID = 4201

    internal enum class ServiceLifecycle { Idle, Starting, Running, Stopping }

    private val pages = mutableListOf<WeakReference<MediaPlaybackSession>>()
    val pageSession: MediaPlaybackSession? get() = pages.lastOrNull()?.get()
    private var playerAdapter: SessionPlayerAdapter? = null
    private var session: MediaSession? = null
    private var artwork: Pair<String, CachedArtwork>? = null
    private var serviceLifecycle = ServiceLifecycle.Idle
    private var service: PlaybackForegroundService? = null
    private var contentIntentProvider: (() -> android.app.PendingIntent?)? = null
    private val notificationGeneration = AtomicLong(0L)
    /** 通知 notify/cancel 统一串行并校验代次，避免慢 Binder 调用在 release 后留下僵尸通知。 */
    private val notificationExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "teak-media-notify").apply { isDaemon = true }
    }

    fun currentNotificationGeneration(): Long = notificationGeneration.get()

    fun postNotification(
        context: Context,
        expectedGen: Long,
        isCancelled: () -> Boolean,
        notification: android.app.Notification,
    ) {
        val app = context.applicationContext
        runCatching {
            notificationExecutor.execute {
                if (isCancelled() || notificationGeneration.get() != expectedGen) return@execute
                runCatching { notificationManager(app).notify(NOTIFICATION_ID, notification) }
            }
        }
    }

    fun setContentIntentProvider(provider: (() -> android.app.PendingIntent?)?) {
        contentIntentProvider = provider
    }

    fun resolveContentIntent(context: Context): android.app.PendingIntent? =
        contentIntentProvider?.invoke() ?: TeakMediaNotificationProvider.launchPendingIntent(context)

    fun refreshSessionActivity() {
        val currentSession = session ?: return
        val intent = contentIntentProvider?.invoke() ?: return
        runCatching { currentSession.setSessionActivity(intent) }
    }

    fun player(context: Context): SessionPlayerAdapter =
        playerAdapter ?: SessionPlayerAdapter(Looper.getMainLooper()).also { playerAdapter = it }

    private const val COMMAND_REWIND_15S = "com.aritxonly.bdfun.MEDIA_COMMAND_REWIND_15S"
    private const val COMMAND_FORWARD_15S = "com.aritxonly.bdfun.MEDIA_COMMAND_FORWARD_15S"

    internal fun acceptControllerConnection(session: MediaSession): MediaSession.ConnectionResult {
        val customCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
            .add(SessionCommand(COMMAND_REWIND_15S, Bundle.EMPTY))
            .add(SessionCommand(COMMAND_FORWARD_15S, Bundle.EMPTY))
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(customCommands)
            .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
            .build()
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult = acceptControllerConnection(session)

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_REWIND_15S -> playerAdapter?.triggerCustomSeek(-AUDIO_QUICK_SEEK_STEP_MS)
                COMMAND_FORWARD_15S -> playerAdapter?.triggerCustomSeek(AUDIO_QUICK_SEEK_STEP_MS)
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    fun session(context: Context): MediaSession =
        session ?: run {
            val app = context.applicationContext
            val builder = MediaSession.Builder(app, player(app))
                .setId("TeakBili")
                .setCallback(sessionCallback)
            resolveContentIntent(app)?.let(builder::setSessionActivity)
            builder.build().also { created ->
                created.setCustomLayout(
                    listOf(
                        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
                            .setDisplayName("后退 15 秒")
                            .setSessionCommand(SessionCommand(COMMAND_REWIND_15S, Bundle.EMPTY))
                            .build(),
                        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_15)
                            .setDisplayName("前进 15 秒")
                            .setSessionCommand(SessionCommand(COMMAND_FORWARD_15S, Bundle.EMPTY))
                            .build(),
                    ),
                )
                session = created
            }
        }

    fun currentMetadata(): SessionMediaMetadata = playerAdapter?.currentMetadataSnapshot() ?: SessionMediaMetadata()

    fun artworkFor(url: String?) = artwork?.takeIf { it.first == url }?.second

    fun rememberArtwork(url: String, cached: CachedArtwork) {
        artwork = url to cached
    }

    fun notificationManager(context: Context): NotificationManager =
        requireNotNull(context.getSystemService(NotificationManager::class.java))

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "播放控制", NotificationManager.IMPORTANCE_LOW).apply {
            description = "视频播放的媒体控制"
            setShowBadge(false)
        }
        notificationManager(context).createNotificationChannel(channel)
    }

    fun attachPageSession(page: MediaPlaybackSession) {
        notificationGeneration.incrementAndGet()
        pages.removeAll { it.get() == null || it.get() === page }
        pages += WeakReference(page)
        service?.onPageAttached()
        page.takeControl()
    }

    fun releasePageSession(page: MediaPlaybackSession, context: Context) {
        val wasOwner = pageSession === page
        pages.removeAll { it.get() == null || it.get() === page }
        if (!wasOwner) return
        val next = pageSession
        when {
            next != null -> next.takeControl()
            service != null -> service?.onPageReleased()
            else -> {
                playerAdapter?.setTransportHandler(null)
                releaseIfUnused(context)
            }
        }
    }

    fun reserveServiceStart(): Boolean = when (serviceLifecycle) {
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

    /** 标记服务已进入 onStartCommand，并返回启动排队期间是否收到过停止请求。 */
    fun attachService(owner: PlaybackForegroundService): Boolean {
        val stopRequested = serviceLifecycle == ServiceLifecycle.Stopping
        service = owner
        serviceLifecycle = ServiceLifecycle.Running
        return stopRequested
    }

    /**
     * 停止保活服务。若 `startForegroundService()` 仍在排队尚未到达 `onStartCommand()`，
     * 不再调用 `stopService()` 取消，而是标记 Stopping，等 `onStartCommand()` 先满足
     * `startForeground()` 契约后立刻自行停止，避免 Android 12+ 前台服务超时崩溃。
     */
    fun stopService(context: Context): Boolean = when (serviceLifecycle) {
        ServiceLifecycle.Starting -> {
            serviceLifecycle = ServiceLifecycle.Stopping
            false
        }
        ServiceLifecycle.Stopping -> false
        ServiceLifecycle.Running -> {
            serviceLifecycle = ServiceLifecycle.Stopping
            service?.stopPlaybackForeground()
            false
        }
        ServiceLifecycle.Idle -> {
            service?.stopPlaybackForeground()
            releaseIfUnused(context)
            false
        }
    }

    fun detachService(owner: PlaybackForegroundService) {
        if (service !== owner) return
        service = null
        if (serviceLifecycle != ServiceLifecycle.Starting) {
            serviceLifecycle = ServiceLifecycle.Idle
        }
        releaseIfUnused(owner)
    }

    /** 仅在 `startForegroundService()` 同步抛异常（不会再触发 `onStartCommand()`）时回滚 Starting 状态。 */
    fun cancelFailedStart(context: Context) {
        if (serviceLifecycle == ServiceLifecycle.Starting || serviceLifecycle == ServiceLifecycle.Stopping) {
            serviceLifecycle = ServiceLifecycle.Idle
        }
        releaseIfUnused(context)
    }

    /** 仅用于未实际调度 `onStartCommand()` 的单元测试清理单例状态。 */
    internal fun resetServiceStateForTest(context: Context) {
        serviceLifecycle = ServiceLifecycle.Idle
        service?.stopPlaybackForeground()
        service = null
        releaseIfUnused(context)
        val latch = CountDownLatch(1)
        runCatching { notificationExecutor.execute { latch.countDown() } }
        latch.await(2L, TimeUnit.SECONDS)
    }

    private fun releaseIfUnused(context: Context) {
        if (pageSession != null || service != null ||
            serviceLifecycle == ServiceLifecycle.Starting || serviceLifecycle == ServiceLifecycle.Stopping
        ) return
        val cancelGen = notificationGeneration.incrementAndGet()
        val currentSession = session
        val currentPlayer = playerAdapter
        val app = context.applicationContext
        session = null
        playerAdapter = null
        artwork = null
        currentPlayer?.setTransportHandler(null)
        currentSession?.release()
        currentPlayer?.release()
        notificationManager(app).cancel(NOTIFICATION_ID)
        runCatching {
            notificationExecutor.execute {
                if (notificationGeneration.get() == cancelGen) {
                    runCatching { notificationManager(app).cancel(NOTIFICATION_ID) }
                }
            }
        }
    }
}

internal data class CachedArtwork(
    val bitmap: Bitmap,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is CachedArtwork && bitmap === other.bitmap && data.contentEquals(other.data)

    override fun hashCode(): Int = 31 * System.identityHashCode(bitmap) + data.contentHashCode()
}

internal fun encodeNotificationArtwork(bitmap: Bitmap): ByteArray? = runCatching {
    java.io.ByteArrayOutputStream().use { out ->
        if (bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) out.toByteArray() else null
    }
}.getOrNull()
