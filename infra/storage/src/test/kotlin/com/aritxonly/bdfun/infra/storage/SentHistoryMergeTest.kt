package com.aritxonly.bdfun.infra.storage

import android.content.SharedPreferences
import com.aritxonly.bdfun.core.model.user.SentRecord
import org.junit.Assert.*
import org.junit.Test

internal class MemorySharedPreferences : SharedPreferences {
    val data = linkedMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = data.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private var clearAll = false
        override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = this
        override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
        override fun clear() = apply { clearAll = true }
        override fun commit(): Boolean {
            apply()
            return true
        }
        override fun apply() {
            if (clearAll) data.clear()
            pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
        }
    }
}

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
