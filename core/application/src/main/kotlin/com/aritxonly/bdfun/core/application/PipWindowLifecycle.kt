package com.aritxonly.bdfun.core.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PipCloseReason(val removeTask: Boolean) {
    DismissedByUser(removeTask = true),
    ReplacedByOtherPage(removeTask = false),
}

enum class PipModeChangeOutcome {
    Entered,
    Expanded,
    ClosedByDismissal,
    Ignored,
}

data class PipWindowState(
    val inPip: Boolean = false,
    val entering: Boolean = false,
    val closing: Boolean = false,
)

interface PipWindowHostPort {
    /** 仅当宿主页面尚未 finishing 且未 destroyed 时为 true。 */
    val isAlive: Boolean
    fun onPrepareClose(reason: PipCloseReason)
    fun onFinishForClose(reason: PipCloseReason)
}

/**
 * 画中画（PiP）窗口协调原语：统一处理防重入进入、跨页互斥、展开回前台与关闭退场。
 */
class PipWindowLifecycle(
    private val owner: Any,
    private val registry: PictureInPicturePageRegistry,
    private val host: PipWindowHostPort,
) {
    private val mutableState = MutableStateFlow(PipWindowState())
    val state: StateFlow<PipWindowState> = mutableState.asStateFlow()

    fun onPageCreated() {
        registry.closeOthers(owner)
    }

    fun requestEnter(enterPlatformPip: () -> Boolean): Boolean {
        val current = mutableState.value
        if (!host.isAlive || current.closing) return false
        if (current.entering || current.inPip) return true

        mutableState.update { it.copy(entering = true) }
        val accepted = runCatching { enterPlatformPip() }.getOrDefault(false)
        if (!accepted) {
            mutableState.update { it.copy(entering = false) }
            return false
        }
        val after = mutableState.value
        if (after.entering && !after.closing && host.isAlive) {
            registerExclusivePip()
        }
        return true
    }

    fun onModeChanged(inPictureInPicture: Boolean, isActivityStopped: Boolean): PipModeChangeOutcome {
        mutableState.update { it.copy(entering = false) }
        val current = mutableState.value
        if (current.closing || !host.isAlive) return PipModeChangeOutcome.Ignored

        mutableState.update { it.copy(inPip = inPictureInPicture) }
        if (inPictureInPicture) {
            registerExclusivePip()
            return PipModeChangeOutcome.Entered
        }
        registry.exit(owner)
        if (isActivityStopped) {
            close(PipCloseReason.DismissedByUser)
            return PipModeChangeOutcome.ClosedByDismissal
        }
        return PipModeChangeOutcome.Expanded
    }

    fun close(reason: PipCloseReason) {
        val current = mutableState.value
        if (current.closing || !host.isAlive) return
        mutableState.update { it.copy(closing = true, entering = false, inPip = false) }
        registry.exit(owner)
        try {
            host.onPrepareClose(reason)
        } finally {
            host.onFinishForClose(reason)
        }
    }

    fun onPageDestroyed() {
        registry.exit(owner)
    }

    private fun registerExclusivePip() {
        registry.enter(owner) { close(PipCloseReason.ReplacedByOtherPage) }
    }
}
