package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.infra.bili.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal suspend fun BiliApiContext.imUploadImage(
    reference: String,
    csrfToken: String = csrf,
): ChatUploadedImage = withContext(Dispatchers.IO) {
    val image = host.readImage(reference) ?: throw BiliException(-400, "无法读取图片")
    val body = MultipartBody.Builder().setType(MultipartBody.FORM)
        .addFormDataPart(
            "file_up",
            "image.${image.extension}",
            image.bytes.toRequestBody(image.mimeType.toMediaTypeOrNull()),
        )
        .addFormDataPart("biz", "im").addFormDataPart("csrf", csrfToken).build()
    val request = Request.Builder().url("$BILI_API/x/dynamic/feed/draw/upload_bfs")
        .header("User-Agent", BILI_UA).header("Referer", "https://www.bilibili.com/").post(body).build()
    http.await(request).use { response ->
        if (response.code == 412) throw BiliException(-412, apiMessage(-412, ""))
        if (!response.isSuccessful) {
            val status = if (response.code in 400..599) response.code else -1
            throw BiliException(status, "图片上传失败 (${response.code})")
        }
        val rawBody = response.body?.string().orEmpty()
        if (rawBody.isBlank()) throw BiliException(-1, "服务器返回为空")
        val root = try {
            JSONObject(rawBody)
        } catch (_: Exception) {
            throw BiliException(-1, "数据解析失败")
        }
        val code = root.optInt("code", 0)
        if (code != 0) throw BiliException(code, apiMessage(code, root.optString("message", "图片上传失败")))
        val data = root.optJSONObject("data") ?: throw BiliException(-1, "数据解析失败")
        val url = data.optString("image_url")
        if (url.isBlank()) throw BiliException(-1, "数据解析失败")
        ChatUploadedImage(
            url,
            data.optInt("image_width"),
            data.optInt("image_height"),
            data.optDouble("img_size"),
            image.mimeType.substringAfter('/'),
        )
    }
}
