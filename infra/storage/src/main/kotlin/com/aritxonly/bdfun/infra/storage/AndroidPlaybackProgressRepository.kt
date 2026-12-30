package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.domain.resumePlaybackProgress
import com.aritxonly.bdfun.core.domain.playbackProgressEvictions
import com.aritxonly.bdfun.core.domain.playbackProgressDecision
import android.content.Context
import android.content.SharedPreferences
import com.aritxonly.bdfun.core.domain.*
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** 键名改为 p_<mid>_<bvid> 实现账号隔离，仍保留 p_ 前缀以复用淘汰规则。 */
class AndroidPlaybackProgressRepository internal constructor(
    private val prefs: SharedPreferences?,
    private val accountId: () -> Long = { 0L },
    private val clock: () -> Long = System::currentTimeMillis,
    private val writer: Executor = defaultProgressWriter(),
) : PlaybackProgressRepository {
    constructor(
        context: Context?,
        clock: () -> Long = System::currentTimeMillis,
        accountId: () -> Long = { 0L },
    ) : this(
        prefs = context?.applicationContext?.getSharedPreferences("playback_progress", Context.MODE_PRIVATE),
        accountId = accountId,
        clock = clock,
    )

    @Volatile private var writesSincePrune = 0
    @Volatile private var pruned = false

    private fun storageKey(bvid: String): String = "p_${accountId().coerceAtLeast(0L)}_$bvid"

    // 清理旧进度放到第一次写入时做：构造期在 App 启动主线程上，不能在这里读整份 XML。
    private fun pruneOnce(store: SharedPreferences) {
        if (pruned) return
        pruned = true
        prune(store)
    }

    override fun resumeFor(bvid: String): Long {
        val store = prefs ?: return 0L
        if (bvid.isBlank()) return 0L
        return resumePlaybackProgress(store.getString(storageKey(bvid), null))
    }

    override fun save(bvid: String, positionMs: Long, durationMs: Long) {
        val store = prefs ?: return
        if (bvid.isBlank()) return
        val key = storageKey(bvid)
        writer.execute {
            pruneOnce(store)
            when (playbackProgressDecision(positionMs, durationMs)) {
                ProgressSaveDecision.Skip -> return@execute
                ProgressSaveDecision.Clear -> {
                    store.edit().remove(key).apply()
                    return@execute
                }
                ProgressSaveDecision.Write -> store.edit().putString(key, "$positionMs,$durationMs,${clock()}").apply()
            }
            writesSincePrune++
            if (writesSincePrune >= 100) { writesSincePrune = 0; prune(store) }
        }
    }

    override fun clear(bvid: String) {
        val store = prefs ?: return
        if (bvid.isBlank()) return
        val key = storageKey(bvid)
        // 与 save() 串行在同一 writer 线程，避免先 save 后 clear 被后台队列的旧写入覆盖。
        writer.execute { store.edit().remove(key).apply() }
    }

    private fun prune(store: SharedPreferences) {
        val entries = store.all.filterKeys { it.startsWith("p_") }.mapValues { it.value as? String }
        val keys = playbackProgressEvictions(entries)
        if (keys.isEmpty()) return
        val editor = store.edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
    }
}

private fun defaultProgressWriter(): Executor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "playback-progress").apply { isDaemon = true }
}
