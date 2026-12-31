package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.playback.LocalPlayerPageLifecycle

@Composable
internal fun rememberPlayerEntryPorts(forceAutoPlay: Boolean): PlayerEntryPorts {
    val context = LocalContext.current
    val page = LocalVideoPageState.current
    val settings = page.settings
    val dependencies = page.dependencies
    val pageLifecycle = LocalPlayerPageLifecycle.current
    val engine = PlayerEnginePorts(
        page = page,
        background = dependencies.background,
        progress = dependencies.progress,
        pageLifecycle = pageLifecycle,
        adoptToBackground = { playback, state ->
            playback.setBackgroundAudioOnly(true)
            dependencies.background.adopt(playback, context, state)
        },
        diagnostics = rememberPlayerDiagnostics(),
        settings = PlayerEngineSettings(
            { settings.backgroundPlay }, { settings.continueAfterVideoExit },
            { settings.boostDefaultSpeed }, { forceAutoPlay || settings.autoPlay }, { settings.resumePlayback },
            { settings.autoPlayNext = it }, { settings.loopMode = it },
            { com.aritxonly.bdfun.core.domain.playbackAudioPreferenceFromCode(settings.audioQualityPreference) },
            { settings.pipDanmaku },
        ),
        listen = com.aritxonly.bdfun.AppGraph.listenMusic.createPlayerListenPorts { context.showToast(it) },
        reclaim = dependencies.background::reclaim,
        compatibilityStream = com.aritxonly.bdfun.feature.video.application.CompatibilityStreamResolver { request ->
            dependencies.portrait.preloader.fallback(request)
        },
    )
    return PlayerEntryPorts(
        createPlayback = { dependencies.createPlayback(context, runCatching { settings.decoderMode }.getOrDefault(0)) },
        tracking = { dependencies.controllers.tracking() },
        defaultSpeed = { settings.defaultPlaybackSpeed }, autoPlayNext = { settings.autoPlayNext },
        loopMode = { settings.loopMode },
        sponsorSkipMode = { settings.sponsorSkipMode }, danmakuOn = { settings.danmakuOn },
        bluetoothLatency = { rememberPlayerBluetoothLatency() }, engine = engine,
        render = { playback, media, presentation, actions, ui ->
            rememberPlayerRenderPorts(playback, media, presentation, actions, ui)
        },
        queue = dependencies.queue.state,
        initialAudioOnly = {
            com.aritxonly.bdfun.core.domain.resolveInitialVideoAudioOnly(
                settings.defaultAudioOnlyMode,
                com.aritxonly.bdfun.AppGraph.networkSource.isCellular(),
            )
        },
    )
}

@Composable
private fun rememberPlayerBluetoothLatency(): Int {
    val settings = LocalVideoPageState.current.settings
    val connected = rememberBluetoothAudioConnected()
    return if (settings.bluetoothLatencyEnabled && connected) settings.bluetoothLatencyMs else 0
}

@Composable
private fun rememberPlayerDiagnostics(): PlayerDiagnostics {
    val context = LocalContext.current
    val log = LocalVideoPageState.current.dependencies.log
    return remember(context, log) { PlayerDiagnostics(log) { context.showToast(it) } }
}
