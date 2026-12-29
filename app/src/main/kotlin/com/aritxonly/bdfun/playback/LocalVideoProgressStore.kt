package com.aritxonly.bdfun.playback

import android.content.Context
import com.aritxonly.bdfun.core.domain.shouldClearLocalProgress

private const val PREFS_NAME = "local_video_progress"
private const val MAX_ENTRIES = 100

internal class LocalVideoProgressStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(key: String): Long {
        if (key.isBlank()) return 0L
        val raw = prefs.getString(key, null) ?: return 0L
        return raw.substringBefore('|').toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    }

    fun save(key: String, positionMs: Long, durationMs: Long) {
        if (key.isBlank()) return
        if (shouldClearLocalProgress(positionMs, durationMs)) {
            clear(key)
            return
        }
        if (positionMs < 5_000L) return
        val now = System.currentTimeMillis()
        val editor = prefs.edit().putString(key, "$positionMs|$now")
        val all = prefs.all
        if (all.size >= MAX_ENTRIES && key !in all) {
            all.entries
                .sortedBy { (_, value) -> (value as? String)?.substringAfter('|')?.toLongOrNull() ?: 0L }
                .take(all.size - MAX_ENTRIES + 1)
                .forEach { (oldKey, _) -> editor.remove(oldKey) }
        }
        editor.apply()
    }

    fun clear(key: String) {
        if (key.isBlank()) return
        prefs.edit().remove(key).apply()
    }
}
