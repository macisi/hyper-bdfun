package com.aritxonly.bdfun.feature.localvideo.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal interface LocalVideoProgressStorage {
    fun read(key: String): Long
    fun save(key: String, positionMs: Long, durationMs: Long)
    fun clear(key: String)
}

internal enum class LocalPlayerPanel { None, More, Speed, Subtitles, Audio }

internal sealed interface LocalGestureHud {
    data class Seek(val positionMs: Long, val deltaMs: Long, val durationMs: Long) : LocalGestureHud
    data class Brightness(val percent: Int) : LocalGestureHud
    data class Volume(val percent: Int) : LocalGestureHud
    data class Boost(val speed: Float) : LocalGestureHud
}

internal data class LocalVideoUiState(
    val controlsVisible: Boolean = true,
    val locked: Boolean = false,
    val panel: LocalPlayerPanel = LocalPlayerPanel.None,
    val scrubbing: Boolean = false,
    val scrubPositionMs: Long = 0L,
    val interactionTick: Int = 0,
    val hud: LocalGestureHud? = null,
)

internal class LocalVideoUiStateHolder {
    private val mutableState = MutableStateFlow(LocalVideoUiState())
    val state = mutableState.asStateFlow()

    fun toggleControls() = mutableState.update {
        it.copy(controlsVisible = !it.controlsVisible, interactionTick = it.interactionTick + 1)
    }

    fun hideControls() = mutableState.update { it.copy(controlsVisible = false) }

    fun toggleLock() = mutableState.update {
        it.copy(locked = !it.locked, controlsVisible = true, panel = LocalPlayerPanel.None, interactionTick = it.interactionTick + 1)
    }

    fun openPanel(panel: LocalPlayerPanel) = mutableState.update {
        it.copy(panel = panel, interactionTick = it.interactionTick + 1)
    }

    fun closePanel() = mutableState.update { it.copy(panel = LocalPlayerPanel.None) }

    fun setScrubbing(active: Boolean, positionMs: Long) = mutableState.update {
        it.copy(scrubbing = active, scrubPositionMs = positionMs, interactionTick = it.interactionTick + 1)
    }

    fun setHud(hud: LocalGestureHud?) = mutableState.update { it.copy(hud = hud) }

    fun bumpInteraction() = mutableState.update { it.copy(interactionTick = it.interactionTick + 1) }

    fun handleBack(): Boolean {
        val current = mutableState.value
        return when {
            current.panel != LocalPlayerPanel.None -> {
                closePanel()
                true
            }
            current.locked -> {
                mutableState.update { it.copy(controlsVisible = true, interactionTick = it.interactionTick + 1) }
                true
            }
            else -> false
        }
    }
}
