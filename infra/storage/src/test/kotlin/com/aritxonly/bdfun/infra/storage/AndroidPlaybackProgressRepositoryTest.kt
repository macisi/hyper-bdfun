package com.aritxonly.bdfun.infra.storage

import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidPlaybackProgressRepositoryTest {
    private class ManualExecutor : Executor {
        private val queue = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { queue.addLast(command) }
        fun drain() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }
    }

    @Test fun partitionsProgressByAccountAndSerializesClearAfterSave() {
        val prefs = MemorySharedPreferences()
        val writer = ManualExecutor()
        var currentMid = 101L
        val repo = AndroidPlaybackProgressRepository(
            prefs = prefs,
            accountId = { currentMid },
            clock = { 1000L },
            writer = writer,
        )

        repo.save("BV1", positionMs = 30_000L, durationMs = 120_000L)
        writer.drain()
        assertEquals(30_000L, repo.resumeFor("BV1"))

        currentMid = 202L
        assertEquals(0L, repo.resumeFor("BV1"))
        repo.save("BV1", positionMs = 50_000L, durationMs = 120_000L)
        writer.drain()
        assertEquals(50_000L, repo.resumeFor("BV1"))

        // 先 save 再 clear：若 clear 不经同一 writer 串行，排水后会被旧 save 覆盖。
        currentMid = 101L
        repo.save("BV1", positionMs = 80_000L, durationMs = 120_000L)
        repo.clear("BV1")
        writer.drain()
        assertEquals(0L, repo.resumeFor("BV1"))

        currentMid = 202L
        assertEquals(50_000L, repo.resumeFor("BV1"))
    }
}
