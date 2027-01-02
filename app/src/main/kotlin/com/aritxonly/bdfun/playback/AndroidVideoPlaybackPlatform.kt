@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.playback

import android.content.Context
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.core.application.MediaControlsRegistry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.data.FreezeWatchdog
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import com.aritxonly.bdfun.infra.bili.BILI_UA
import com.aritxonly.bdfun.infra.playback.BackgroundPlaybackPlatformPorts
import com.aritxonly.bdfun.infra.playback.Media3PlaybackController
import com.aritxonly.bdfun.infra.playback.MediaPlaybackSession
import com.aritxonly.bdfun.infra.playback.MediaSessionQueueCallbacks
import com.aritxonly.bdfun.infra.playback.PlaybackMediaNotificationCoordinator
import com.aritxonly.bdfun.infra.playback.supportsDolbyAudioDecoder
import com.aritxonly.bdfun.ui.BackgroundPlaybackService
import com.aritxonly.bdfun.ui.MediaActionReceiver

/** 只在 app 装配平台实现；传输命令仍落到原来的单个控制器。 */
internal class AndroidVideoPlaybackPlatform(
    private val controller: Media3PlaybackController,
    private val registry: MediaControlsRegistry,
    private val notifications: PlaybackMediaNotificationCoordinator,
    private val decoderMode: Int,
) : VideoPlaybackPlatform, PlaybackController by controller {
    override val userAgent = BILI_UA
    override val supportsDolbyAudio: Boolean get() = supportsDolbyAudioDecoder()
    override val videoOutputTarget = controller.videoOutputTarget
    override val videoFrameRate = controller.videoFrameRate
    override fun createOutput(context: Context) = Media3VideoOutput(context, controller, decoderMode)
    override fun createPortraitOutput(context: Context) =
        Media3VideoOutput(context, controller, decoderMode, preferTexture = true)
    override fun setVideoEnabled(enabled: Boolean) = controller.setVideoEnabled(enabled)
    override fun setTunneledPlayback(enabled: Boolean) = controller.setTunneledPlaybackEnabled(enabled)
    override fun createMediaSession(
        context: Context, title: String, artist: String, artworkUrl: String?, shareUrl: String,
        onQueueSelected: (Int) -> Unit,
        onNext: (() -> Unit)?,
        onPrevious: (() -> Unit)?,
    ) = MediaPlaybackSession(
        context = context,
        notifications = notifications,
        registry = registry,
        actionReceiver = MediaActionReceiver::class.java,
        playback = this,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        shareUrl = shareUrl,
        callbacks = MediaSessionQueueCallbacks(onQueueSelected, onNext, onPrevious),
    )
}

internal fun backgroundPlaybackPorts(settings: () -> PlaybackSettings) = BackgroundPlaybackPlatformPorts(
    BackgroundPlaybackService::class.java, BackgroundPlaybackService.ACTION_START, settings, BILI_UA,
    BuildConfig.DEBUG, LogCollector::record, FreezeWatchdog::log,
)
