package com.aritxonly.bdfun.core.application

enum class ExitReason { Back, OpenHome }

enum class ExitOutcome { PauseAndFinish, EnterPip, HandOffAndFinish }

enum class PageFinishReason { Normal, OpenHome, PipDismissed, PipReplaced }

enum class PlaybackDisposeOutcome { Adopt, Release }

data class PlayerPageLifecycleState(
    val inPip: Boolean = false,
    val enteringPip: Boolean = false,
    val closingPip: Boolean = false,
    val hasAttachedPlayback: Boolean = false,
)

data class BackgroundSessionSnapshot(
    val active: Boolean = false,
    val playWhenReady: Boolean = false,
    val ended: Boolean = false,
)

data class AttachedPlaybackState(
    val playWhenReady: Boolean,
    val ended: Boolean = false,
    val idle: Boolean = false,
    val unavailable: Boolean = false,
    val audioOnly: Boolean = false,
    val allowPip: Boolean = true,
    /** 视频页：非 idle；直播页：playWhenReady 且未下播。 */
    val eligibleToContinueOnExit: Boolean = !idle && !unavailable,
)

interface PlayerPageHostPort {
    val isFinishing: Boolean
    val isChangingConfigurations: Boolean
    val isDestroyed: Boolean
    fun isReturningToPlayer(): Boolean
    fun isSystemAutoEnterPipEnabled(): Boolean
    fun enterPictureInPicture(): Boolean
    fun finishPage(reason: PageFinishReason)
}

interface PlayerLifecycleSettingsPort {
    val backgroundPlay: Boolean
    val backgroundPip: Boolean
    val continueAfterExit: Boolean
    val exitVideoControl: Int
}

interface LifecycleBackgroundPort {
    fun sessionSnapshot(): BackgroundSessionSnapshot
    fun ownsForeground(): Boolean
    fun startKeepAlive()
    fun stopKeepAlive()
    fun requestHandOff()
    fun cancelHandOff()
    fun isHandOffRequestedFor(controller: PlaybackController): Boolean
    fun cancelHandOffFor(controller: PlaybackController)
    fun onAudioOnlyChanged(enabled: Boolean) {}
    fun stopDetached() {}
    fun detachForeground() {}
}

fun interface LifecycleLogger {
    fun log(tag: String, message: String)
}

/** 组合生命周期内仅在 PlaybackController 活跃期间存在的临时播放侧句柄。 */
interface AttachedPlayback {
    val controller: PlaybackController
    fun readState(): AttachedPlaybackState
    fun pause()
    fun resume()
    fun applyAudioMode(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean)
    fun onDispose(outcome: PlaybackDisposeOutcome)
}

/** 每次 attachPlayback 返回的带代次句柄，确保重组与重复 close() 安全幂等。 */
interface PlaybackAttachment : AutoCloseable {
    fun onAudioOnlyChanged(userAudioOnly: Boolean)
    fun onUnavailableChanged(unavailable: Boolean)
    fun onPlaybackStarted()
    fun onPlaybackEnded()
    override fun close()
}
