package com.aritxonly.bdfun.infra.bili

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** 视频预览时间索引与拼版。首项是协议的哨兵，不对应图片。 */
data class VideoShot(val columns: Int, val rows: Int, val width: Int, val height: Int,
    val images: List<String>, val times: List<Int>)

private val shotCache = object : LinkedHashMap<String, VideoShot>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, VideoShot>?): Boolean = size > 12
}

suspend fun loadVideoShot(bvid: String, cid: Long): VideoShot? = withContext(Dispatchers.IO) {
    val key = "$bvid:$cid"
    synchronized(shotCache) { shotCache[key] }?.let { return@withContext it }
    val result =
    try {
        val url = "https://api.bilibili.com/x/player/videoshot?bvid=$bvid&cid=$cid&index=1"
        val request = Request.Builder().url(url).header("Referer", "https://www.bilibili.com/").build()
        HttpClients.base.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val root = JSONObject(response.body?.string() ?: return@use null)
            if (root.optInt("code", -1) != 0) return@use null
            val data = root.optJSONObject("data") ?: return@use null
            val images = data.optJSONArray("image") ?: return@use null
            val index = data.optJSONArray("index") ?: return@use null
            val cols = data.optInt("img_x_len"); val rows = data.optInt("img_y_len")
            val width = data.optInt("img_x_size"); val height = data.optInt("img_y_size")
            if (cols <= 0 || rows <= 0 || width <= 0 || height <= 0 || index.length() < 2) return@use null
            VideoShot(cols, rows, width, height,
                (0 until images.length()).map { normalizeVideoShotImageUrl(images.getString(it)) },
                (1 until index.length()).map { index.getInt(it) })
        }
    } catch (e: java.io.IOException) { null } catch (e: org.json.JSONException) { null }
    result?.let { synchronized(shotCache) { shotCache[key] = it } }
    result
}

private fun normalizeVideoShotImageUrl(raw: String): String =
    com.aritxonly.bdfun.core.common.normalizeHttpsUrl(raw)
