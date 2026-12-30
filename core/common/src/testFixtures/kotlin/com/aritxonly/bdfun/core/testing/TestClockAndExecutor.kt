package com.aritxonly.bdfun.core.testing

import java.util.concurrent.Executor

/** 可控测试时钟：默认实现 `() -> Long`，便于直接注入 Repository / Store / StateHolder。 */
class FakeClock(initialMs: Long = 0L) : () -> Long {
    @Volatile
    var currentMs: Long = initialMs

    override fun invoke(): Long = currentMs

    fun set(timeMs: Long) {
        currentMs = timeMs
    }

    fun advanceBy(deltaMs: Long) {
        currentMs += deltaMs
    }
}

/** 确定性 FIFO 测试执行器：将后台写/清理任务排入队列，按需逐步或全部执行。 */
class ManualExecutor : Executor {
    private val queue = ArrayDeque<Runnable>()

    val pendingCount: Int
        @Synchronized get() = queue.size

    @Synchronized
    override fun execute(command: Runnable) {
        queue.addLast(command)
    }

    fun runNext(): Boolean {
        val next = synchronized(this) { queue.removeFirstOrNull() } ?: return false
        next.run()
        return true
    }

    fun drain(): Int {
        var executed = 0
        while (runNext()) {
            executed++
        }
        return executed
    }

    @Synchronized
    fun clear() {
        queue.clear()
    }
}
