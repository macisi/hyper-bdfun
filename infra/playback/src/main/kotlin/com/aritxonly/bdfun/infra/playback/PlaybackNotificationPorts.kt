@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ARTWORK_SIZE_PX = 512
internal const val COMMAND_REWIND_15S = "com.aritxonly.bdfun.MEDIA_COMMAND_REWIND_15S"
internal const val COMMAND_FORWARD_15S = "com.aritxonly.bdfun.MEDIA_COMMAND_FORWARD_15S"

internal interface NotificationPageHost {
    fun onAcquireControl()
    fun currentNotificationOrNull(): android.app.Notification? = null
}

internal interface NotificationServiceHost {
    fun onPageAttached()
    fun onPageReleased()
    fun stopPlaybackForeground()
}

internal interface NotificationPlatformPort {
    fun bindContext(context: Context) = Unit
    fun ensureChannel(context: Context) = Unit
    fun notify(payload: Any)
    fun cancelNotification()
    fun clearTransportHandler()
    fun releaseSessionAndPlayer()
    fun refreshSessionActivity(contentIntentProvider: (() -> PendingIntent?)?)
    fun resolveContentIntent(
        context: Context,
        contentIntentProvider: (() -> PendingIntent?)?,
    ): PendingIntent? = contentIntentProvider?.invoke()

    fun currentMetadata(): SessionMediaMetadata = SessionMediaMetadata()
    fun player(context: Context): SessionPlayerAdapter = error("Android SessionPlayerAdapter 未挂载")
    fun session(
        context: Context,
        contentIntentProvider: (() -> PendingIntent?)?,
    ): MediaSession = error("Android MediaSession 未挂载")
}

internal class CachedArtwork(
    val bitmap: Bitmap?,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is CachedArtwork && bitmap === other.bitmap && data.contentEquals(other.data)

    override fun hashCode(): Int = 31 * System.identityHashCode(bitmap) + data.contentHashCode()
}

internal fun encodeNotificationArtwork(bitmap: Bitmap): ByteArray? = runCatching {
    ByteArrayOutputStream().use { out ->
        if (bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) out.toByteArray() else null
    }
}.getOrNull()

internal fun interface NotificationArtworkLoader {
    suspend fun load(url: String): CachedArtwork?
}

/** 统一封面抓取与 JPEG 编码适配器：前后台共享同一套 Coil 请求与双通道编码逻辑。 */
internal class CoilNotificationArtworkLoader(
    initialContext: Context? = null,
) : NotificationArtworkLoader {
    @Volatile
    private var appContext: Context? = initialContext?.applicationContext

    fun bindContext(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    override suspend fun load(url: String): CachedArtwork? {
        val ctx = appContext ?: return null
        if (url.isBlank()) return null
        return try {
            withContext(Dispatchers.IO) {
                val result = SingletonImageLoader.get(ctx).execute(
                    ImageRequest.Builder(ctx)
                        .data(url)
                        .size(ARTWORK_SIZE_PX)
                        .allowHardware(false)
                        .build(),
                )
                val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
                CachedArtwork(bitmap, encodeNotificationArtwork(bitmap) ?: ByteArray(0))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
    }
}

internal class AndroidNotificationPlatformAdapter(
    initialContext: Context? = null,
) : NotificationPlatformPort {
    @Volatile
    private var appContext: Context? = initialContext?.applicationContext
    private var playerAdapter: SessionPlayerAdapter? = null
    private var mediaSession: MediaSession? = null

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

    override fun bindContext(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    override fun ensureChannel(context: Context) {
        bindContext(context)
        val channel = NotificationChannel(
            PlaybackMediaNotificationCoordinator.CHANNEL_ID,
            "播放控制",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "视频播放的媒体控制"
            setShowBadge(false)
        }
        notificationManager(context.applicationContext).createNotificationChannel(channel)
    }

    override fun notify(payload: Any) {
        val ctx = appContext ?: return
        val notification = payload as? android.app.Notification ?: return
        runCatching {
            notificationManager(ctx).notify(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID, notification)
        }
    }

    override fun cancelNotification() {
        val ctx = appContext ?: return
        runCatching {
            notificationManager(ctx).cancel(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID)
        }
    }

    override fun clearTransportHandler() {
        playerAdapter?.setTransportHandler(null)
    }

    override fun releaseSessionAndPlayer() {
        val currentSession = mediaSession
        val currentPlayer = playerAdapter
        mediaSession = null
        playerAdapter = null
        currentPlayer?.setTransportHandler(null)
        currentSession?.release()
        currentPlayer?.release()
    }

    override fun refreshSessionActivity(contentIntentProvider: (() -> PendingIntent?)?) {
        val current = mediaSession ?: return
        val intent = contentIntentProvider?.invoke() ?: return
        runCatching { current.setSessionActivity(intent) }
    }

    override fun resolveContentIntent(
        context: Context,
        contentIntentProvider: (() -> PendingIntent?)?,
    ): PendingIntent? =
        contentIntentProvider?.invoke() ?: TeakMediaNotificationProvider.launchPendingIntent(context)

    override fun currentMetadata(): SessionMediaMetadata =
        playerAdapter?.currentMetadataSnapshot() ?: SessionMediaMetadata()

    override fun player(context: Context): SessionPlayerAdapter {
        bindContext(context)
        return playerAdapter ?: SessionPlayerAdapter(Looper.getMainLooper()).also { playerAdapter = it }
    }

    override fun session(
        context: Context,
        contentIntentProvider: (() -> PendingIntent?)?,
    ): MediaSession {
        bindContext(context)
        mediaSession?.let { return it }
        val app = context.applicationContext
        val builder = MediaSession.Builder(app, player(app))
            .setId("TeakBili")
            .setCallback(sessionCallback)
        resolveContentIntent(app, contentIntentProvider)?.let(builder::setSessionActivity)
        return builder.build().also { created ->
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
            mediaSession = created
        }
    }

    private fun notificationManager(context: Context): NotificationManager =
        requireNotNull(context.getSystemService(NotificationManager::class.java))

    companion object {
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
    }
}
