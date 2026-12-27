package com.aritxonly.bdfun.playback

import android.content.Context
import android.view.View
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.feature.live.presentation.LivePlaybackRuntime
import com.aritxonly.bdfun.infra.playback.Media3LivePlayback

internal class AndroidLivePlaybackRuntime(private val platform: Media3LivePlayback) : LivePlaybackRuntime {
    override val aspectRatio get() = platform.aspectRatio
    override fun prepare(url: String) = platform.prepare(url)
    override fun play() = platform.play()
    override fun pause() = platform.pause()
    override fun release() = platform.release()
    override fun updateMediaMetadata(title: String, artist: String, artworkUrl: String?) =
        platform.updateMediaMetadata(title, artist, artworkUrl)
    override fun setMediaControlsEnabled(enabled: Boolean) = platform.setMediaControlsEnabled(enabled)
    override fun setPlaybackCommandListener(listener: ((Boolean) -> Unit)?) =
        platform.setPlaybackCommandListener(listener)
    override fun setVideoEnabled(enabled: Boolean) = platform.setVideoEnabled(enabled)
    override fun createView(context: Context): View = platform.createView(context)
    override fun bindView(view: View) = platform.bindView(view)
    override fun releaseView(view: View) = platform.releaseView(view)
    override fun asPlaybackController(): PlaybackController = platform.asPlaybackController()
}
