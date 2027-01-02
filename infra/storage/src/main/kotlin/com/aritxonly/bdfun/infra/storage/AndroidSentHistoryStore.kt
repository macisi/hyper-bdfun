package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.model.user.SentRecord

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 本机记录：用户在本 App 内发出的评论与弹幕。
 *
 * 官方接口没有「按用户拉取全部评论/弹幕」的公开列表，所以这里只记录经本 App 成功发送的内容；
 * 弹幕额外保存视频内时间点，点击记录即可带着进度跳回原视频。
 */

class SentHistoryStore internal constructor(
    private val prefs: SharedPreferences,
    private val accountId: () -> Long = { 0L },
) : com.aritxonly.bdfun.core.domain.SentHistoryRepository {
    constructor(context: Context, accountId: () -> Long = { 0L }) : this(
        context.applicationContext.getSharedPreferences("sent_history", Context.MODE_PRIVATE),
        accountId,
    )

    // 列表会随组合反复读取；整份 JSON 解析一次后缓存，写入或切号时同步维护。
    @Volatile
    private var cache: List<SentRecord>? = null
    @Volatile
    private var cachedAccount: Long = -1L

    private fun currentAccount(): Long = accountId().coerceAtLeast(0L)
    private fun storageKey(account: Long): String = "records_$account"

    override fun all(): List<SentRecord> {
        val account = currentAccount()
        cache?.takeIf { cachedAccount == account }?.let { return it }
        synchronized(this) {
            val freshAccount = currentAccount()
            cache?.takeIf { cachedAccount == freshAccount }?.let { return it }
            val key = storageKey(freshAccount)
            val raw = readRawWithLegacyMigration(freshAccount, key)
            val parsed = decodeSentHistory(raw)
            cachedAccount = freshAccount
            cache = parsed
            return parsed
        }
    }

    private fun readRawWithLegacyMigration(account: Long, key: String): String? {
        if (prefs.contains(key)) return prefs.getString(key, null)
        // 旧版全局键仅在已登录账号首次读取且无分桶记录时迁移一次，不暴露给游客桶。
        if (account > 0L && prefs.contains(KEY_RECORDS)) {
            val legacy = prefs.getString(KEY_RECORDS, null)
            prefs.edit().apply {
                if (legacy != null) putString(key, legacy)
                remove(KEY_RECORDS)
            }.apply()
            return legacy
        }
        return null
    }

    private val recordState = SentHistoryState(all())
    val records = recordState.records

    @Synchronized
    fun onAccountChanged() {
        cache = null
        cachedAccount = -1L
        recordState.publish(all())
    }

    /** 记录一条本机发出的评论 / 弹幕；重复 id 会覆盖。 */
    @Synchronized
    override fun record(
        kind: String,
        text: String,
        bvid: String,
        title: String,
        videoTimeMs: Long,
        rpid: Long,
        root: Long,
    ) {
        if (text.isBlank()) return
        val now = System.currentTimeMillis()
        add(
            SentRecord(
                id = maxOf(now, (all().maxOfOrNull { it.id } ?: 0L) + 1),
                kind = kind,
                text = text,
                bvid = bvid,
                title = title,
                videoTimeMs = videoTimeMs,
                sentAt = now,
                rpid = rpid,
                root = root,
            ),
        )
    }

    @Synchronized
    override fun add(record: SentRecord) {
        val account = currentAccount()
        val next = mergeSentRecord(all(), record, MAX_RECORDS)
        cachedAccount = account
        cache = next
        recordState.publish(next)
        prefs.edit().putString(storageKey(account), encodeSentHistory(next)).apply()
    }

    @Synchronized
    override fun clear() {
        val account = currentAccount()
        cachedAccount = account
        cache = emptyList()
        recordState.publish(emptyList())
        prefs.edit().remove(storageKey(account)).apply()
    }

    companion object {
        private const val KEY_RECORDS = "records"
        private const val MAX_RECORDS = 500
    }
}

internal fun decodeSentHistory(raw: String?): List<SentRecord> {
    if (raw == null) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                add(
                    SentRecord(
                        id = o.optLong("id"),
                        kind = o.optString("kind", "comment"),
                        text = o.optString("text"),
                        bvid = o.optString("bvid"),
                        title = o.optString("title"),
                        videoTimeMs = o.optLong("videoTimeMs"),
                        sentAt = o.optLong("sentAt"),
                        rpid = o.optLong("rpid"),
                        root = o.optLong("root"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

internal fun encodeSentHistory(records: List<SentRecord>): String {
    val array = JSONArray()
    records.forEach { item ->
        array.put(
            JSONObject().apply {
                put("id", item.id)
                put("kind", item.kind)
                put("text", item.text)
                put("bvid", item.bvid)
                put("title", item.title)
                put("videoTimeMs", item.videoTimeMs)
                put("sentAt", item.sentAt)
                put("rpid", item.rpid)
                put("root", item.root)
            },
        )
    }
    return array.toString()
}

internal fun mergeSentRecord(records: List<SentRecord>, record: SentRecord, limit: Int): List<SentRecord> =
    (listOf(record) + records.filterNot { it.id == record.id }).sortedByDescending { it.sentAt }.take(limit)

internal class SentHistoryState(initial: List<SentRecord>) {
    private val mutable = MutableStateFlow(initial)
    val records = mutable.asStateFlow()
    fun publish(records: List<SentRecord>) { mutable.value = records }
}
