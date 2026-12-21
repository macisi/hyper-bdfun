package com.aritxonly.bdfun.widget

import android.content.Context
import android.content.SharedPreferences

internal object WidgetSnapshotStore {
    private const val PREFS_NAME = "bdfun_hyper_widgets"
    private const val KEY_LIVE_ENTRIES = "live_entries"
    private const val KEY_LIVE_UPDATED_MS = "live_updated_ms"
    private const val KEY_WATCH_LATER_ENTRIES = "watch_later_entries"
    private const val KEY_WATCH_LATER_UPDATED_MS = "watch_later_updated_ms"
    private const val KEY_HISTORY_ENTRIES = "history_entries"
    private const val KEY_HISTORY_UPDATED_MS = "history_updated_ms"
    private const val PREFIX_SPECIAL_CFG = "special_cfg_"
    private const val PREFIX_SPECIAL_SNAP = "special_snap_"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readLiveFollowers(context: Context): Pair<List<LiveFollowerWidgetEntry>, Long> {
        val p = prefs(context)
        return WidgetModelCodec.decodeLiveEntries(p.getString(KEY_LIVE_ENTRIES, null)) to
            p.getLong(KEY_LIVE_UPDATED_MS, 0L)
    }

    fun writeLiveFollowers(context: Context, entries: List<LiveFollowerWidgetEntry>, updatedAtMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putString(KEY_LIVE_ENTRIES, WidgetModelCodec.encodeLiveEntries(entries.take(6)))
            .putLong(KEY_LIVE_UPDATED_MS, updatedAtMs)
            .apply()
    }

    fun readResumeEntries(context: Context): Pair<List<ResumeWidgetEntry>, Long> {
        val p = prefs(context)
        val watchLater = WidgetModelCodec.decodeResumeEntries(p.getString(KEY_WATCH_LATER_ENTRIES, null))
        val history = WidgetModelCodec.decodeResumeEntries(p.getString(KEY_HISTORY_ENTRIES, null))
        val seenBvids = HashSet<String>(watchLater.size + history.size)
        val combined = buildList {
            for (item in watchLater) {
                if (size >= 3) break
                val key = item.bvid.ifBlank { "aid:${item.aid}" }
                if (seenBvids.add(key)) add(item)
            }
            for (item in history) {
                if (size >= 3) break
                val key = item.bvid.ifBlank { "aid:${item.aid}" }
                if (seenBvids.add(key)) add(item)
            }
        }
        val updatedAtMs = maxOf(
            p.getLong(KEY_WATCH_LATER_UPDATED_MS, 0L),
            p.getLong(KEY_HISTORY_UPDATED_MS, 0L),
        )
        return combined to updatedAtMs
    }

    fun writeWatchLater(context: Context, entries: List<ResumeWidgetEntry>, updatedAtMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putString(KEY_WATCH_LATER_ENTRIES, WidgetModelCodec.encodeResumeEntries(entries.take(5)))
            .putLong(KEY_WATCH_LATER_UPDATED_MS, updatedAtMs)
            .apply()
    }

    fun writeHistory(context: Context, entries: List<ResumeWidgetEntry>, updatedAtMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putString(KEY_HISTORY_ENTRIES, WidgetModelCodec.encodeResumeEntries(entries.take(5)))
            .putLong(KEY_HISTORY_UPDATED_MS, updatedAtMs)
            .apply()
    }

    fun readSpecialUpConfig(context: Context, widgetId: Int): SpecialUpWidgetConfig? =
        WidgetModelCodec.decodeSpecialUpConfig(prefs(context).getString("$PREFIX_SPECIAL_CFG$widgetId", null))

    fun writeSpecialUpConfig(context: Context, config: SpecialUpWidgetConfig) {
        prefs(context).edit()
            .putString("$PREFIX_SPECIAL_CFG${config.widgetId}", WidgetModelCodec.encodeSpecialUpConfig(config))
            .apply()
    }

    fun deleteSpecialUpConfig(context: Context, widgetId: Int) {
        prefs(context).edit().remove("$PREFIX_SPECIAL_CFG$widgetId").apply()
    }

    fun listConfiguredSpecialUpMids(context: Context): Set<Long> {
        val all = prefs(context).all
        return all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(PREFIX_SPECIAL_CFG)) return@mapNotNull null
            WidgetModelCodec.decodeSpecialUpConfig(value as? String)?.mid
        }.toSet()
    }

    fun readSpecialUpSnapshot(context: Context, mid: Long): SpecialUpSnapshot? =
        WidgetModelCodec.decodeSpecialUpSnapshot(prefs(context).getString("$PREFIX_SPECIAL_SNAP$mid", null))

    fun writeSpecialUpSnapshot(context: Context, snapshot: SpecialUpSnapshot) {
        prefs(context).edit()
            .putString("$PREFIX_SPECIAL_SNAP${snapshot.mid}", WidgetModelCodec.encodeSpecialUpSnapshot(snapshot))
            .apply()
    }

    fun markSpecialUpSeen(context: Context, mid: Long, bvid: String) {
        if (mid <= 0L || bvid.isBlank()) return
        val existing = readSpecialUpSnapshot(context, mid) ?: return
        if (existing.seenBvid == bvid) return
        writeSpecialUpSnapshot(context, existing.copy(seenBvid = bvid))
    }
}
