package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.core.domain.shouldDeferPipToSystemAutoEnter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 统一管理单个在线播放页（前后台切换、画中画、退页与播放器销毁交接）生命周期的状态机。
 */
class PlayerPageLifecycle(
    private val owner: Any,
    private val host: PlayerPageHostPort,
    private val settings: PlayerLifecycleSettingsPort,
    private val background: LifecycleBackgroundPort,
    pipPages: PictureInPicturePageRegistry,
    private val pauseRegistry: PlaybackPauseRegistry,
    private val logger: LifecycleLogger? = null,
) {
    private enum class PageVisibility { Created, Resumed, Stopped }

    private inner class ActiveAttachment(
        val generation: Long,
        val playback: AttachedPlayback,
    ) : PlaybackAttachment {
        var closed: Boolean = false
        val pauseHook: (Boolean) -> Unit = hook@{ allowResume ->
            if (!isCurrent()) return@hook
            val st = playback.readState()
            val wasPlaying = playbackIntentIsPlaying(st.ended || st.unavailable, st.playWhenReady) && !st.idle
            // allowResume=true 且此前已被置位时，不可因第二次 pauseOthers（此时已暂停）清零续播标记。
            if (!allowResume) {
                pendingResume = false
            } else if (wasPlaying) {
                pendingResume = true
            }
            playback.pause()
        }

        private fun isCurrent(): Boolean = !closed && activeRecord === this

        override fun onAudioOnlyChanged(userAudioOnly: Boolean) {
            if (!isCurrent()) return
            background.onAudioOnlyChanged(userAudioOnly)
            playback.applyAudioMode(
                userAudioOnly = userAudioOnly,
                appInBackground = visibility == PageVisibility.Stopped,
                inPip = pipWindow.state.value.inPip,
            )
        }

        override fun onUnavailableChanged(unavailable: Boolean) {
            if (!isCurrent() || !unavailable) return
            pendingResume = false
            background.onAudioOnlyChanged(false)
            background.stopKeepAlive()
            playback.applyAudioMode(
                userAudioOnly = false,
                appInBackground = visibility == PageVisibility.Stopped,
                inPip = pipWindow.state.value.inPip,
            )
            if (visibility != PageVisibility.Resumed) {
                background.stopDetached()
                background.detachForeground()
            }
        }

        override fun onPlaybackStarted() {
            if (!isCurrent()) return
            pauseRegistry.pauseOthers(owner)
        }

        override fun onPlaybackEnded() {
            if (!isCurrent()) return
            pendingResume = false
        }

        override fun close() {
            if (closed) return
            closed = true
            val wasActive = activeRecord === this
            if (wasActive) {
                pauseRegistry.unregister(pauseHook)
                activeRecord = null
                pendingResume = false
                syncState()
            }
            val outcome = resolveDisposeOutcome(wasActive, playback)
            if (outcome == PlaybackDisposeOutcome.Release) {
                background.cancelHandOffFor(playback.controller)
            }
            playback.onDispose(outcome)
        }
    }

    private val pipWindow = PipWindowLifecycle(
        owner = owner,
        registry = pipPages,
        host = object : PipWindowHostPort {
            override val isAlive: Boolean
                get() = !host.isFinishing && !host.isDestroyed

            override fun onPrepareClose(reason: PipCloseReason) {
                if (background.ownsForeground()) {
                    background.cancelHandOff()
                }
                pendingResume = false
                activeRecord?.playback?.pause()
                logger?.log("VIDEO_EXIT", "closePipPage reason=$reason")
            }

            override fun onFinishForClose(reason: PipCloseReason) {
                host.finishPage(
                    if (reason.removeTask) PageFinishReason.PipDismissed else PageFinishReason.PipReplaced,
                )
            }
        },
    )

    private var visibility = PageVisibility.Created
    private var pendingResume = false
    private var latchedLeaveAllPages = false
    private var nextGeneration = 0L
    private var activeRecord: ActiveAttachment? = null

    private val mutableState = MutableStateFlow(PlayerPageLifecycleState())
    val state: StateFlow<PlayerPageLifecycleState> = mutableState.asStateFlow()

    fun onPageCreated() {
        pipWindow.onPageCreated()
        syncState()
    }

    fun onResume() {
        visibility = PageVisibility.Resumed
        latchedLeaveAllPages = false
        pauseRegistry.pauseOthers(owner)
        background.stopKeepAlive()
        val playback = activeRecord?.playback ?: return
        val st = playback.readState()
        playback.applyAudioMode(
            userAudioOnly = st.audioOnly,
            appInBackground = false,
            inPip = pipWindow.state.value.inPip,
        )
        if (pendingResume) {
            pendingResume = false
            if (!st.ended && !st.unavailable) {
                playback.resume()
            }
        }
    }

    fun onPause() {
        if (host.isFinishing || host.isChangingConfigurations) return
        val session = background.sessionSnapshot()
        val keepAlive = (settings.backgroundPlay || pipWindow.state.value.inPip) &&
            session.active &&
            session.playWhenReady
        if (keepAlive) {
            background.startKeepAlive()
        }
    }

    fun onStop() {
        visibility = PageVisibility.Stopped
        val pip = pipWindow.state.value
        if (pip.closing || host.isChangingConfigurations) return
        val leavingPage = isLeavingPage()
        val returningToPlayer = effectiveReturningToPlayer()
        val playback = activeRecord?.playback
        val st = playback?.readState()

        if (leavingPage && (returningToPlayer || !settings.continueAfterExit || st?.unavailable == true)) {
            if (background.ownsForeground()) {
                background.cancelHandOff()
            }
            pendingResume = false
            playback?.pause()
            return
        }
        if (pip.inPip) {
            if (st != null) {
                playback.applyAudioMode(st.audioOnly, appInBackground = true, inPip = true)
            }
            return
        }
        if (leavingPage && settings.continueAfterExit) return

        val intentPlaying = st != null &&
            playbackIntentIsPlaying(st.ended || st.unavailable, st.playWhenReady)
        if (!settings.backgroundPlay) {
            if (intentPlaying) pendingResume = true
            playback?.pause()
        } else if (intentPlaying) {
            pendingResume = false
            playback.applyAudioMode(st.audioOnly, appInBackground = true, inPip = false)
        }
    }

    fun onUserLeaveHint() {
        if (!settings.backgroundPlay || !settings.backgroundPip) return
        if (host.isFinishing || pipWindow.state.value.inPip) return
        if (activeRecord?.playback?.readState()?.allowPip == false) return
        val session = background.sessionSnapshot()
        if (!background.ownsForeground() || !session.active || !session.playWhenReady || session.ended) return
        if (shouldDeferPipToSystemAutoEnter(host.isSystemAutoEnterPipEnabled())) return
        requestPictureInPicture()
    }

    fun onPictureInPictureModeChanged(inPictureInPicture: Boolean, isActivityStopped: Boolean) {
        pipWindow.onModeChanged(inPictureInPicture, isActivityStopped)
        syncState()
    }

    fun requestPictureInPicture(): Boolean {
        val entered = pipWindow.requestEnter { host.enterPictureInPicture() }
        syncState()
        return entered
    }

    fun requestExit(reason: ExitReason = ExitReason.Back): ExitOutcome {
        if (reason == ExitReason.OpenHome) {
            latchedLeaveAllPages = true
        }
        val returningToPlayer = effectiveReturningToPlayer()
        val st = activeRecord?.playback?.readState()
        val willContinue = settings.continueAfterExit &&
            !returningToPlayer &&
            (st?.eligibleToContinueOnExit != false)
        val finishReason = if (reason == ExitReason.OpenHome) {
            PageFinishReason.OpenHome
        } else {
            PageFinishReason.Normal
        }
        if (!willContinue) {
            background.cancelHandOff()
            pendingResume = false
            activeRecord?.playback?.pause()
            host.finishPage(finishReason)
            logger?.log("VIDEO_EXIT", "requestExit reason=$reason outcome=PauseAndFinish")
            return ExitOutcome.PauseAndFinish
        }
        background.startKeepAlive()
        if (settings.exitVideoControl == 0 && st?.allowPip != false && requestPictureInPicture()) {
            latchedLeaveAllPages = false
            background.cancelHandOff()
            logger?.log("VIDEO_EXIT", "requestExit reason=$reason outcome=EnterPip")
            return ExitOutcome.EnterPip
        }
        background.requestHandOff()
        host.finishPage(finishReason)
        logger?.log("VIDEO_EXIT", "requestExit reason=$reason outcome=HandOffAndFinish")
        return ExitOutcome.HandOffAndFinish
    }

    fun pauseForExit() {
        if (background.ownsForeground()) {
            background.cancelHandOff()
        }
        pendingResume = false
        activeRecord?.playback?.pause()
    }

    fun onPageDestroyed() {
        pipWindow.onPageDestroyed()
        activeRecord?.close()
        syncState()
    }

    fun attachPlayback(playback: AttachedPlayback): PlaybackAttachment {
        if (pipWindow.state.value.closing) {
            background.cancelHandOffFor(playback.controller)
            playback.onDispose(PlaybackDisposeOutcome.Release)
            return ClosedPlaybackAttachment
        }
        activeRecord?.let { previous ->
            pauseRegistry.unregister(previous.pauseHook)
        }
        val record = ActiveAttachment(generation = ++nextGeneration, playback = playback)
        activeRecord = record
        pauseRegistry.register(owner, record.pauseHook)
        syncState()
        val st = playback.readState()
        playback.applyAudioMode(
            userAudioOnly = st.audioOnly,
            appInBackground = visibility == PageVisibility.Stopped,
            inPip = pipWindow.state.value.inPip,
        )
        return record
    }

    private fun resolveDisposeOutcome(
        wasActive: Boolean,
        playback: AttachedPlayback,
    ): PlaybackDisposeOutcome {
        if (!wasActive || pipWindow.state.value.closing || effectiveReturningToPlayer()) {
            return PlaybackDisposeOutcome.Release
        }
        val st = playback.readState()
        val handOff = isLeavingPage() &&
            settings.continueAfterExit &&
            background.isHandOffRequestedFor(playback.controller) &&
            st.eligibleToContinueOnExit &&
            !st.unavailable
        return if (handOff) PlaybackDisposeOutcome.Adopt else PlaybackDisposeOutcome.Release
    }

    private fun effectiveReturningToPlayer(): Boolean =
        if (latchedLeaveAllPages) false else host.isReturningToPlayer()

    private fun isLeavingPage(): Boolean =
        host.isFinishing && !host.isChangingConfigurations

    private fun syncState() {
        val pip = pipWindow.state.value
        mutableState.value = PlayerPageLifecycleState(
            inPip = pip.inPip,
            enteringPip = pip.entering,
            closingPip = pip.closing,
            hasAttachedPlayback = activeRecord != null,
        )
    }

    private object ClosedPlaybackAttachment : PlaybackAttachment {
        override fun onAudioOnlyChanged(userAudioOnly: Boolean) = Unit
        override fun onUnavailableChanged(unavailable: Boolean) = Unit
        override fun onPlaybackStarted() = Unit
        override fun onPlaybackEnded() = Unit
        override fun close() = Unit
    }
}
