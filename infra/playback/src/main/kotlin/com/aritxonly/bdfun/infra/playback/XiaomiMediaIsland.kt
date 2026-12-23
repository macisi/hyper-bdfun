package com.aritxonly.bdfun.infra.playback

import android.os.Build
import android.os.Bundle
import org.json.JSONObject

/**
 * 小米 HyperOS「媒体通知上岛 + 拖拽分享」与超级岛状态胶囊适配。
 *
 * 参见《媒体通知岛上拖拽分享适配说明》：媒体通知带 `miui.focus.param.media`
 * 这个 extra 后，用户可以把超级岛直接拖进聊天窗口分享；`pic` 对媒体通知无效，
 * 封面由系统取通知的大图标，所以这里只传标题、内容和分享链接。
 *
 * 非小米机型返回 null，不往通知里塞无用字段。
 */
fun isXiaomiHyperOsDevice(): Boolean =
    Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
        Build.BRAND.equals("Redmi", ignoreCase = true) ||
        Build.BRAND.equals("POCO", ignoreCase = true)

internal fun xiaomiMediaIslandExtras(title: String, content: String, shareUrl: String): Bundle? {
    if (!isXiaomiHyperOsDevice()) return null
    if (title.isBlank() || shareUrl.isBlank()) return null
    val payload = runCatching {
        val shareData = JSONObject()
            .put("title", title)
            .put("content", content.ifBlank { "分享自 bdFun Neo" })
            .put("shareContent", shareUrl)
        JSONObject()
            .put("param_v2", JSONObject().put("param_island", JSONObject().put("shareData", shareData)))
            .toString()
    }.getOrNull() ?: return null
    return Bundle().apply { putString("miui.focus.param.media", payload) }
}

/**
 * 小米 HyperOS 4 超级岛焦点通知参数（离线缓存进度、关注开播提醒、后台连播/听视频胶囊）。
 */
fun xiaomiFocusIslandExtras(
    title: String,
    content: String,
    badgeText: String? = null,
    progressPercent: Int? = null,
): Bundle? {
    if (!isXiaomiHyperOsDevice()) return null
    if (title.isBlank() && content.isBlank()) return null
    val payload = runCatching {
        val islandInfo = JSONObject()
            .put("title", title)
            .put("content", content)
        badgeText?.takeIf { it.isNotBlank() }?.let { islandInfo.put("highlight", it) }
        progressPercent?.let { islandInfo.put("progress", it.coerceIn(0, 100)) }
        JSONObject()
            .put("param_v2", JSONObject().put("param_island", JSONObject().put("islandInfo", islandInfo)))
            .toString()
    }.getOrNull() ?: return null
    return Bundle().apply { putString("miui.focus.param", payload) }
}
