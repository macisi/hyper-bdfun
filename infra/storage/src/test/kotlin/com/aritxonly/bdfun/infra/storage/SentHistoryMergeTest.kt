package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.infra.testing.MemorySharedPreferences
import org.junit.Assert.*
import org.junit.Test

class SentHistoryMergeTest {
    private fun entry(id: Long, kind: String, time: Long) =
        SentRecord(id, kind, "text", "BV1", "title", 0, time)

    @Test fun recentRecordsMixBothKindsByTimeAndReplaceMatchingIds() {
        val initial = listOf(entry(1, "danmaku", 10), entry(2, "comment", 20), entry(3, "danmaku", 30))
        val updated = mergeSentRecord(initial, entry(4, "comment", 40), 500)
        assertEquals(listOf(4L, 3L, 2L), updated.take(3).map { it.id })
        val replaced = mergeSentRecord(updated, entry(3, "danmaku", 45), 3)
        assertEquals(listOf(3L, 4L, 2L), replaced.map { it.id })
    }

    @Test fun sameTimeAndClearReachExistingObserver() {
        val older = entry(1, "danmaku", 10)
        val latest = entry(2, "comment", 10)
        val state = SentHistoryState(listOf(older))
        val observed = state.records
        state.publish(mergeSentRecord(observed.value, latest, 500))
        assertEquals(listOf(latest, older), observed.value)
        state.publish(emptyList())
        assertTrue(observed.value.isEmpty())
    }

    @Test fun partitionsRecordsByAccountAndMigratesLegacyOnlyToLoggedInUser() {
        val prefs = MemorySharedPreferences()
        prefs.edit().putString(
            "records",
            """[{"id":99,"kind":"comment","text":"legacy","bvid":"BV9","title":"T9","videoTimeMs":0,"sentAt":100}]""",
        ).apply()
        var currentMid = 0L
        val store = SentHistoryStore(prefs) { currentMid }

        // 游客不得读取旧版全局记录
        assertTrue(store.all().isEmpty())
        assertTrue(prefs.contains("records"))

        // 登录账号 A 后迁移旧记录并移除旧全局键
        currentMid = 101L
        store.onAccountChanged()
        assertEquals(listOf(99L), store.records.value.map { it.id })
        assertFalse(prefs.contains("records"))

        // 账号 B 看不到账号 A 的记录，且各自独立写入
        currentMid = 202L
        store.onAccountChanged()
        assertTrue(store.records.value.isEmpty())
        store.add(entry(200, "danmaku", 200))
        assertEquals(listOf(200L), store.records.value.map { it.id })

        currentMid = 101L
        store.onAccountChanged()
        assertEquals(listOf(99L), store.records.value.map { it.id })
    }
}
