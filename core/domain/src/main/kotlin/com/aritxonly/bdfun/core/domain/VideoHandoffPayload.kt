package com.aritxonly.bdfun.core.domain

object VideoHandoffKeys {
    const val EXTRA_BVID = "bvid"
    const val EXTRA_AID = "aid"
    const val EXTRA_CID = "cid"
    const val EXTRA_POSITION_MS = "positionMs"
    const val EXTRA_TITLE = "title"
    const val EXTRA_HANDOFF_BUNDLE = "handoff_extras"
}

data class VideoHandoffPayload(
    val bvid: String = "",
    val aid: Long = 0L,
    val cid: Long = 0L,
    val positionMs: Long = 0L,
    val title: String = "",
) {
    fun isValid(): Boolean = bvid.trim().isNotEmpty() || aid > 0L

    fun buildBiliHandoffFallbackUri(): String {
        val posSec = positionMs.coerceAtLeast(0L) / 1000L
        val cleanBvid = bvid.trim()
        val base = when {
            cleanBvid.isNotEmpty() -> "https://www.bilibili.com/video/$cleanBvid"
            aid > 0L -> "https://www.bilibili.com/video/av$aid"
            else -> return "https://www.bilibili.com/"
        }
        return buildString {
            append(base)
            append("?t=")
            append(posSec)
            if (cid > 0L) {
                append("&cid=")
                append(cid)
            }
        }
    }
}

fun extractVideoHandoffPayload(
    bvid: String?,
    aid: Long,
    cid: Long,
    positionMs: Long,
    title: String?,
): VideoHandoffPayload? {
    val payload = VideoHandoffPayload(
        bvid = bvid?.trim().orEmpty(),
        aid = aid.coerceAtLeast(0L),
        cid = cid.coerceAtLeast(0L),
        positionMs = positionMs.coerceAtLeast(0L),
        title = title?.trim().orEmpty(),
    )
    return payload.takeIf { it.isValid() }
}
