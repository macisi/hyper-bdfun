package com.aritxonly.bdfun

import androidx.compose.runtime.MonotonicFrameClock
import com.aritxonly.bdfun.core.testing.ManualExecutor
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.suspendCancellableCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.resume

class ShellSearchSessionTest {
    private class ManualFrameClock : MonotonicFrameClock {
        private var currentNanos = 0L
        private val waiters = mutableListOf<Pair<(Long) -> Any?, CancellableContinuation<Any?>>>()

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R =
            suspendCancellableCoroutine { cont ->
                @Suppress("UNCHECKED_CAST")
                val entry = (onFrame as (Long) -> Any?) to (cont as CancellableContinuation<Any?>)
                waiters += entry
                cont.invokeOnCancellation { waiters.remove(entry) }
            }

        fun step(stepNanos: Long = 16_000_000L): Int {
            currentNanos += stepNanos
            val batch = waiters.toList()
            waiters.clear()
            var resumed = 0
            for ((callback, cont) in batch) {
                if (cont.isActive) {
                    resumed++
                    cont.resume(callback(currentNanos))
                }
            }
            return resumed
        }

        val hasWaiters: Boolean get() = waiters.any { it.second.isActive }
    }

    private fun runScenario(block: (CoroutineScope, ManualExecutor, ManualFrameClock) -> Unit) {
        val executor = ManualExecutor()
        val clock = ManualFrameClock()
        val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher() + clock)
        try {
            block(scope, executor, clock)
        } finally {
            scope.cancel()
            executor.drain()
        }
    }

    private fun drainFrames(executor: ManualExecutor, clock: ManualFrameClock, maxFrames: Int = 200) {
        executor.drain()
        repeat(maxFrames) {
            if (!clock.hasWaiters) return
            clock.step()
            executor.drain()
        }
    }

    @Test
    fun rapidOpenCloseOpenPreventsStaleCloseFromClobberingNewSession() = runScenario { scope, executor, clock ->
        val motion = BottomSearchMotion()
        var chromeResets = 0
        var beforeOpenCalls = 0
        val session = ShellSearchSession(
            scope = scope,
            resetChrome = { chromeResets++ },
            animationsEnabled = { true },
            motionEnabled = { true },
            motion = motion,
            onBeforeOpen = { beforeOpenCalls++ },
        )

        session.open()
        drainFrames(executor, clock)
        assertTrue(session.active)
        assertFalse(session.isClosing)
        assertEquals(1f, motion.progress.value, 0.01f)

        session.updateQuery("old")
        session.submit("old")
        session.close()
        executor.drain()
        assertTrue(session.isClosing)
        // 只推进几帧，让旧 close() 停在半程动画中。
        repeat(5) {
            clock.step()
            executor.drain()
        }
        assertTrue(session.active)
        assertTrue(motion.progress.value in 0.01f..0.99f)

        // 旧 close() 尚未落地时立刻再次打开并输入新关键词。
        session.open()
        session.updateQuery("hyperos4")
        session.submit("hyperos4")
        drainFrames(executor, clock)

        assertTrue(session.active)
        assertFalse(session.isClosing)
        assertEquals("hyperos4", session.query)
        assertEquals("hyperos4", session.submitted)
        assertTrue(session.hadResults)
        assertEquals(2, session.openSeq)
        assertEquals(2, chromeResets)
        assertEquals(2, beforeOpenCalls)
        assertEquals(1f, motion.progress.value, 0.01f)
        assertEquals(0f, motion.underlayAlpha.value, 0.01f)
    }

    @Test
    fun closeOpenCloseCancelsMidOpenAndResetsCleanlyWhenFinalCloseSettles() = runScenario { scope, executor, clock ->
        val motion = BottomSearchMotion()
        val session = ShellSearchSession(
            scope = scope,
            animationsEnabled = { true },
            motionEnabled = { true },
            motion = motion,
        )

        session.open()
        drainFrames(executor, clock)
        session.updateQuery("first")
        session.submit("first")

        session.close()
        executor.drain()
        repeat(3) {
            clock.step()
            executor.drain()
        }

        session.open()
        session.updateQuery("second")
        executor.drain()
        repeat(3) {
            clock.step()
            executor.drain()
        }

        session.close()
        drainFrames(executor, clock)

        assertFalse(session.active)
        assertFalse(session.isClosing)
        assertEquals("", session.query)
        assertNull(session.submitted)
        assertNull(session.returnTarget)
        assertFalse(session.hadResults)
        assertFalse(session.focusRequested)
        assertEquals(0f, motion.progress.value, 0.01f)
        assertEquals(1f, motion.underlayAlpha.value, 0.01f)
    }

    @Test
    fun queuedNonAnimatedCloseCannotOverrideSubsequentOpen() = runScenario { scope, executor, _ ->
        val motion = BottomSearchMotion()
        val session = ShellSearchSession(
            scope = scope,
            animationsEnabled = { false },
            motionEnabled = { false },
            motion = motion,
        )

        // 连续入队 open -> close -> open，在调度器统一排空后只保留最后一次 open。
        session.open()
        session.close()
        session.open()
        session.updateQuery("queued")
        session.submit("queued")
        executor.drain()

        assertTrue(session.active)
        assertEquals("queued", session.query)
        assertEquals("queued", session.submitted)
        assertEquals(1f, motion.progress.value, 0.001f)
        assertEquals(0f, motion.underlayAlpha.value, 0.001f)
    }

    @Test
    fun openEditorThenGoBackRestoresReturnTargetAndSubmitClearsIt() = runScenario { scope, executor, _ ->
        val session = ShellSearchSession(
            scope = scope,
            animationsEnabled = { false },
            motionEnabled = { false },
        )

        session.open(requestFocus = true)
        assertTrue(session.active)
        assertTrue(session.focusRequested)
        session.consumeFocusRequest()
        assertFalse(session.focusRequested)

        session.updateQuery("bilibili")
        session.submit("bilibili")
        assertEquals("bilibili", session.submitted)
        assertTrue(session.hadResults)
        assertNull(session.returnTarget)
        assertTrue(session.hasResultContext)

        // 从结果页点进编辑态：记录 returnTarget 并请求焦点。
        session.openEditor(animate = false)
        executor.drain()
        assertNull(session.submitted)
        assertEquals("bilibili" to "bilibili", session.returnTarget)
        assertTrue(session.focusRequested)
        assertTrue(session.editTransition.editing)
        assertTrue(session.hasResultContext)

        // 改动草稿后按返回：恢复原结果页查询与提交词。
        session.updateQuery("bili edited")
        session.goBack()
        executor.drain()
        assertEquals("bilibili", session.query)
        assertEquals("bilibili", session.submitted)
        assertNull(session.returnTarget)
        assertFalse(session.focusRequested)
        assertFalse(session.editTransition.editing)

        // 再次进入编辑态并提交新词：直接切到新结果并清掉 returnTarget。
        session.openEditor(animate = false)
        executor.drain()
        session.updateQuery("miuix")
        session.submit("miuix")
        executor.drain()
        assertEquals("miuix", session.submitted)
        assertNull(session.returnTarget)
        assertFalse(session.editTransition.editing)
    }

    @Test
    fun goBackWalksFromResultsToLandingThenClosesAndClearQueryWorks() = runScenario { scope, executor, _ ->
        val motion = BottomSearchMotion()
        val session = ShellSearchSession(
            scope = scope,
            animationsEnabled = { false },
            motionEnabled = { false },
            motion = motion,
        )

        session.open()
        executor.drain()
        assertEquals(1f, motion.progress.value, 0.001f)

        session.updateQuery("test")
        session.clearQuery()
        assertEquals("", session.query)

        session.updateQuery("compose")
        session.submit("compose")
        assertEquals("compose", session.submitted)

        // 第一下返回：从结果页回到搜索落地页，清空输入与提交词，保持激活。
        session.goBack()
        executor.drain()
        assertTrue(session.active)
        assertEquals("", session.query)
        assertNull(session.submitted)
        assertTrue(session.hadResults)

        // 第二下返回：从落地页关闭会话并归零所有底栏动画通道。
        session.goBack()
        executor.drain()
        assertFalse(session.active)
        assertFalse(session.hadResults)
        assertEquals("", session.query)
        assertNull(session.submitted)
        assertEquals(0f, motion.progress.value, 0.001f)
        assertEquals(1f, motion.underlayAlpha.value, 0.001f)
    }

    @Test
    fun topBarCloseRetainsDraftForFadeOutWhileCloseImmediatelyResetsEverything() = runScenario { scope, executor, _ ->
        val session = ShellSearchSession(
            scope = scope,
            animationsEnabled = { false },
            motionEnabled = { false },
            motion = null,
        )

        session.open()
        session.updateQuery("draft")
        session.submit("draft")

        // 顶栏搜索普通 close() 保留 query / submitted 供淡出帧绘制。
        session.close()
        assertFalse(session.active)
        assertEquals("draft", session.query)
        assertEquals("draft", session.submitted)
        assertFalse(session.hadResults)
        assertNull(session.returnTarget)

        // 再次打开时清空上一轮残留。
        session.open()
        assertTrue(session.active)
        assertEquals("", session.query)
        assertNull(session.submitted)

        session.updateQuery("shortcut")
        session.submit("shortcut")
        session.closeImmediately()
        executor.drain()
        assertFalse(session.active)
        assertEquals("", session.query)
        assertNull(session.submitted)
        assertFalse(session.hadResults)
    }

    @Test
    fun syncSearchPageRetentionGuardsReopenAndAccountSwitch() = runScenario { scope, executor, _ ->
        val gates = ArrayDeque<kotlinx.coroutines.CompletableDeferred<Unit>>()
        val session = ShellSearchSession(
            scope = scope,
            animationsEnabled = { false },
            motionEnabled = { false },
            motion = null,
            awaitRetentionTimeout = {
                val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
                gates.addLast(gate)
                gate.await()
            },
        )

        // 打开后隐藏：保留直到定时器完成才释放
        session.syncSearchPageRetention(visible = true, sessionMid = 1L)
        assertTrue(session.retainsSearchPage)
        session.syncSearchPageRetention(visible = false, sessionMid = 1L)
        executor.drain()
        assertTrue(session.retainsSearchPage)
        val firstGate = gates.removeFirst()

        // 定时器完成前重新打开：旧代次定时器完成不能清掉新的保留状态
        session.syncSearchPageRetention(visible = true, sessionMid = 1L)
        firstGate.complete(Unit)
        executor.drain()
        assertTrue(session.retainsSearchPage)

        // 再次隐藏并正常到期：释放保留状态
        session.syncSearchPageRetention(visible = false, sessionMid = 1L)
        executor.drain()
        val secondGate = gates.removeFirst()
        secondGate.complete(Unit)
        executor.drain()
        assertFalse(session.retainsSearchPage)

        // 切换账号立即清掉保留状态并使旧定时器失效
        session.syncSearchPageRetention(visible = true, sessionMid = 1L)
        session.syncSearchPageRetention(visible = false, sessionMid = 1L)
        executor.drain()
        val thirdGate = gates.removeFirst()
        session.syncSearchPageRetention(visible = false, sessionMid = 2L)
        assertFalse(session.retainsSearchPage)
        session.syncSearchPageRetention(visible = true, sessionMid = 2L)
        thirdGate.complete(Unit)
        executor.drain()
        assertTrue(session.retainsSearchPage)
    }
}
