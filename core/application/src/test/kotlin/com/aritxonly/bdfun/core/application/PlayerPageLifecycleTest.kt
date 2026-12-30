package com.aritxonly.bdfun.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPageLifecycleTest {
    private data class Harness(
        val owner: Any = Any(),
        val events: MutableList<String> = mutableListOf(),
        val pipPages: PictureInPicturePageRegistry = PictureInPicturePageRegistry(),
        val pauseRegistry: PlaybackPauseRegistry = PlaybackPauseRegistry(),
        val host: FakeLifecycleHost = FakeLifecycleHost(events),
        val settings: FakeLifecycleSettings = FakeLifecycleSettings(),
        val background: FakeBackgroundPort = FakeBackgroundPort(owner, events),
    ) {
        val lifecycle = PlayerPageLifecycle(
            owner = owner,
            host = host,
            settings = settings,
            background = background,
            pipPages = pipPages,
            pauseRegistry = pauseRegistry,
        )

        fun attach(tag: String = "p1", configure: (FakeAttached) -> Unit = {}): Pair<FakeAttached, PlaybackAttachment> {
            val ctrl = FakePlaybackController()
            background.attachedController = ctrl
            val attached = FakeAttached(tag, ctrl, events).also(configure)
            val handle = lifecycle.attachPlayback(attached)
            return attached to handle
        }
    }

    @Test fun exitThreeWayBranchAndStrictTemporalOrdering() {
        // 1. HandOffAndFinish: startKeepAlive -> requestHandOff -> finishPage -> onStop -> dispose(Adopt)
        val h1 = Harness()
        val (_, handle1) = h1.attach()
        h1.events.clear()
        assertEquals(ExitOutcome.HandOffAndFinish, h1.lifecycle.requestExit(ExitReason.Back))
        h1.lifecycle.onStop()
        handle1.close()
        assertEquals(
            listOf(
                "bg:startKeepAlive",
                "bg:requestHandOff",
                "host:finish(Normal)",
                "p1:dispose(Adopt)",
            ),
            h1.events,
        )

        // 2. ExitControl=Pip falls back to HandOffAndFinish if platform rejects PiP
        val h2 = Harness()
        h2.settings.exitVideoControl = 0
        h2.host.enterPipResult = false
        val (_, handle2) = h2.attach()
        h2.events.clear()
        assertEquals(ExitOutcome.HandOffAndFinish, h2.lifecycle.requestExit(ExitReason.Back))
        assertEquals(
            listOf(
                "bg:startKeepAlive",
                "host:enterPip(false)",
                "bg:requestHandOff",
                "host:finish(Normal)",
            ),
            h2.events,
        )

        // 3. ExitControl=Pip succeeds: startKeepAlive -> enterPip -> cancelHandOff
        val h3 = Harness()
        h3.settings.exitVideoControl = 0
        h3.attach()
        h3.events.clear()
        assertEquals(ExitOutcome.EnterPip, h3.lifecycle.requestExit(ExitReason.Back))
        assertEquals(listOf("bg:startKeepAlive", "host:enterPip(true)", "bg:cancelHandOff"), h3.events)

        // 4. PauseAndFinish when continueAfterExit=false: cancelHandOff -> pause -> finish
        val h4 = Harness()
        h4.settings.continueAfterExit = false
        val (_, handle4) = h4.attach()
        h4.events.clear()
        assertEquals(ExitOutcome.PauseAndFinish, h4.lifecycle.requestExit(ExitReason.Back))
        h4.lifecycle.onStop()
        handle4.close()
        assertEquals(
            listOf(
                "bg:cancelHandOff",
                "p1:pause",
                "host:finish(Normal)",
                "bg:cancelHandOff",
                "p1:pause",
                "p1:dispose(Release)",
            ),
            h4.events,
        )
    }

    @Test fun drift1ChangingConfigurationsNeverPausesOrHandsOff() {
        val h = Harness()
        val (_, handle) = h.attach()
        h.background.requestHandOff()
        h.host.isFinishing = true
        h.host.isChangingConfigurations = true
        h.events.clear()

        h.lifecycle.onPause()
        h.lifecycle.onStop()
        handle.close()

        assertEquals(listOf("bg:cancelHandOffFor", "p1:dispose(Release)"), h.events)
    }

    @Test fun drift2And3OpenHomeOverridesReturningToPlayerAcrossFullSequenceWhileBackRespectsIt() {
        // OpenHome from nested video (returningToPlayer=true) must still Adopt!
        val hHome = Harness()
        hHome.host.returningToPlayer = true
        val (_, handleHome) = hHome.attach()
        hHome.events.clear()
        assertEquals(ExitOutcome.HandOffAndFinish, hHome.lifecycle.requestExit(ExitReason.OpenHome))
        hHome.lifecycle.onStop()
        handleHome.close()
        assertEquals(
            listOf("bg:startKeepAlive", "bg:requestHandOff", "host:finish(OpenHome)", "p1:dispose(Adopt)"),
            hHome.events,
        )

        // Back from nested video (returningToPlayer=true) must Pause and Release, and onResume clears latched OpenHome.
        val hBack = Harness()
        hBack.host.returningToPlayer = true
        val (_, handleBack) = hBack.attach()
        hBack.lifecycle.requestExit(ExitReason.OpenHome)
        hBack.host.isFinishing = false
        hBack.lifecycle.onResume()
        hBack.events.clear()
        assertEquals(ExitOutcome.PauseAndFinish, hBack.lifecycle.requestExit(ExitReason.Back))
        hBack.lifecycle.onStop()
        handleBack.close()
        assertTrue(hBack.events.contains("p1:dispose(Release)"))
        assertFalse(hBack.events.contains("bg:requestHandOff"))
    }

    @Test fun drift4ReplacingOldPipDoesNotCancelNewPagesHandOffWhenOldLacksForeground() {
        val pipPages = PictureInPicturePageRegistry()
        val pauses = PlaybackPauseRegistry()
        val sharedEvents = mutableListOf<String>()

        val oldOwner = Any()
        val newOwner = Any()
        val oldBg = FakeBackgroundPort(oldOwner, sharedEvents)
        val oldHost = FakeLifecycleHost(sharedEvents)
        val oldLifecycle = PlayerPageLifecycle(
            oldOwner, oldHost, FakeLifecycleSettings(), oldBg, pipPages, pauses,
        )
        oldLifecycle.onPageCreated()
        oldLifecycle.requestPictureInPicture()
        oldLifecycle.onPictureInPictureModeChanged(inPictureInPicture = true, isActivityStopped = false)

        // New page attaches playback, takes foreground ownership, and requests handOff; opening it replaces old PiP.
        oldBg.foregroundOwner = newOwner
        val newHost = FakeLifecycleHost(sharedEvents)
        val newBg = FakeBackgroundPort(newOwner, sharedEvents)
        val newLifecycle = PlayerPageLifecycle(
            newOwner, newHost, FakeLifecycleSettings(), newBg, pipPages, pauses,
        )
        val newCtrl = FakePlaybackController()
        newBg.attachedController = newCtrl
        newLifecycle.attachPlayback(FakeAttached("new", newCtrl, sharedEvents))
        newBg.requestHandOff()
        sharedEvents.clear()

        newLifecycle.onPageCreated()
        assertFalse(sharedEvents.contains("bg:cancelHandOff"))
        assertTrue(sharedEvents.contains("host:finish(PipReplaced)"))
        assertEquals(newCtrl, newBg.handOffController)
    }

    @Test fun stopAndResumeManagePendingResumeAndBackgroundAudioMode() {
        val h = Harness()
        h.settings.backgroundPlay = false
        val (attached, _) = h.attach()
        h.events.clear()

        // No backgroundPlay + playing -> pause + resume on return
        h.lifecycle.onStop()
        assertEquals(listOf("p1:pause"), h.events)
        h.events.clear()
        h.lifecycle.onResume()
        assertEquals(listOf("bg:stopKeepAlive", "p1:audio(false,bg=false,pip=false)", "p1:resume"), h.events)

        // Pending resume cleared if playback ended before resume
        h.lifecycle.onStop()
        attached.playbackState = attached.playbackState.copy(ended = true)
        h.events.clear()
        h.lifecycle.onResume()
        assertFalse(h.events.contains("p1:resume"))

        // With backgroundPlay=true -> background audio-only, no pause
        h.settings.backgroundPlay = true
        attached.playbackState = AttachedPlaybackState(playWhenReady = true)
        h.events.clear()
        h.lifecycle.onStop()
        assertEquals(listOf("p1:audio(false,bg=true,pip=false)"), h.events)
    }

    @Test fun userLeaveHintRespectsGuardsAndDefersToSystemAutoPip() {
        val h = Harness()
        h.settings.backgroundPlay = true
        h.settings.backgroundPip = true
        h.attach()

        h.host.systemAutoEnterPip = true
        h.events.clear()
        h.lifecycle.onUserLeaveHint()
        assertTrue(h.events.isEmpty())

        h.host.systemAutoEnterPip = false
        h.lifecycle.onUserLeaveHint()
        assertEquals(listOf("host:enterPip(true)"), h.events)
    }

    @Test fun overlappingAttachmentsIsolateGenerationsAndCloseIsIdempotent() {
        val h = Harness()
        val (_, staleHandle) = h.attach("old")
        val (_, freshHandle) = h.attach("new")
        h.events.clear()

        // Stale events must be ignored; stale close only releases old playback without clearing new pause hook.
        staleHandle.onAudioOnlyChanged(true)
        staleHandle.onPlaybackStarted()
        staleHandle.close()
        staleHandle.close()
        assertEquals(listOf("old:dispose(Release)"), h.events)

        h.events.clear()
        h.pauseRegistry.pauseFor(h.owner)
        assertEquals(listOf("new:pause"), h.events)

        freshHandle.close()
        h.lifecycle.onPageDestroyed()
        assertEquals(listOf("new:pause", "new:dispose(Release)"), h.events)
    }

    @Test fun liveUnavailableInBackgroundStopsDetachedAndDetachesForeground() {
        val h = Harness()
        h.lifecycle.onResume()
        val (_, handle) = h.attach()
        h.lifecycle.onStop()
        h.events.clear()

        handle.onUnavailableChanged(true)
        assertEquals(
            listOf(
                "bg:audioOnly(false)",
                "bg:stopKeepAlive",
                "p1:audio(false,bg=true,pip=false)",
                "bg:stopDetached",
                "bg:detachForeground",
            ),
            h.events,
        )
    }

    @Test fun repeatedPauseOthersRetainsPendingResumeUntilExplicitlyCleared() {
        val h = Harness()
        val (attached, _) = h.attach()
        h.lifecycle.onResume()
        h.events.clear()

        // 页面 B 的 onResume 首次 pauseOthers：页面 A 正在播放，记录 pendingResume=true 并暂停。
        val otherPage = Any()
        h.pauseRegistry.pauseOthers(otherPage)
        attached.playbackState = attached.playbackState.copy(playWhenReady = false)

        // 页面 B 起播再次 pauseOthers：A 已处于暂停态，不得清零既有的 pendingResume。
        h.pauseRegistry.pauseOthers(otherPage)
        h.events.clear()
        h.lifecycle.onResume()
        assertTrue(h.events.contains("p1:resume"))

        // 若随后 allowResume=false（如 pauseAll(false) 禁止恢复），则显式清零 pendingResume。
        attached.playbackState = attached.playbackState.copy(playWhenReady = true)
        h.pauseRegistry.pauseOthers(otherPage)
        attached.playbackState = attached.playbackState.copy(playWhenReady = false)
        h.pauseRegistry.pauseAll(allowResume = false)
        h.events.clear()
        h.lifecycle.onResume()
        assertFalse(h.events.contains("p1:resume"))
    }
}
