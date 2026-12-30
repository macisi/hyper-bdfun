package com.aritxonly.bdfun.core.application

internal class FakeLifecycleHost(
    val events: MutableList<String>,
) : PlayerPageHostPort {
    override var isFinishing: Boolean = false
    override var isChangingConfigurations: Boolean = false
    override var isDestroyed: Boolean = false
    var returningToPlayer: Boolean = false
    var systemAutoEnterPip: Boolean = false
    var enterPipResult: Boolean = true

    override fun isReturningToPlayer(): Boolean = returningToPlayer
    override fun isSystemAutoEnterPipEnabled(): Boolean = systemAutoEnterPip

    override fun enterPictureInPicture(): Boolean {
        events += "host:enterPip($enterPipResult)"
        return enterPipResult
    }

    override fun finishPage(reason: PageFinishReason) {
        isFinishing = true
        events += "host:finish(${reason.name})"
    }
}

internal class FakeLifecycleSettings(
    override var backgroundPlay: Boolean = true,
    override var backgroundPip: Boolean = false,
    override var continueAfterExit: Boolean = true,
    override var exitVideoControl: Int = 1,
) : PlayerLifecycleSettingsPort

internal class FakeBackgroundPort(
    val owner: Any,
    val events: MutableList<String>,
) : LifecycleBackgroundPort {
    var session = BackgroundSessionSnapshot(active = true, playWhenReady = true, ended = false)
    var foregroundOwner: Any? = owner
    var handOffController: PlaybackController? = null
    var attachedController: PlaybackController? = null

    override fun sessionSnapshot(): BackgroundSessionSnapshot = session
    override fun ownsForeground(): Boolean = foregroundOwner === owner

    override fun startKeepAlive() {
        events += "bg:startKeepAlive"
    }

    override fun stopKeepAlive() {
        events += "bg:stopKeepAlive"
    }

    override fun requestHandOff() {
        handOffController = attachedController
        events += "bg:requestHandOff"
    }

    override fun cancelHandOff() {
        handOffController = null
        events += "bg:cancelHandOff"
    }

    override fun isHandOffRequestedFor(controller: PlaybackController): Boolean =
        handOffController === controller

    override fun cancelHandOffFor(controller: PlaybackController) {
        if (handOffController === controller) {
            handOffController = null
            events += "bg:cancelHandOffFor"
        }
    }

    override fun onAudioOnlyChanged(enabled: Boolean) {
        events += "bg:audioOnly($enabled)"
    }

    override fun stopDetached() {
        events += "bg:stopDetached"
    }

    override fun detachForeground() {
        if (foregroundOwner === owner) foregroundOwner = null
        events += "bg:detachForeground"
    }
}

internal class FakeAttached(
    val tag: String,
    override val controller: PlaybackController,
    val events: MutableList<String>,
) : AttachedPlayback {
    var playbackState = AttachedPlaybackState(playWhenReady = true, eligibleToContinueOnExit = true)

    override fun readState(): AttachedPlaybackState = playbackState

    override fun pause() {
        playbackState = playbackState.copy(playWhenReady = false)
        events += "$tag:pause"
    }

    override fun resume() {
        playbackState = playbackState.copy(playWhenReady = true)
        events += "$tag:resume"
    }

    override fun applyAudioMode(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean) {
        events += "$tag:audio($userAudioOnly,bg=$appInBackground,pip=$inPip)"
    }

    override fun onDispose(outcome: PlaybackDisposeOutcome) {
        events += "$tag:dispose(${outcome.name})"
    }
}
