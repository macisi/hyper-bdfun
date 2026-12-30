package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.infra.bili.BiliApiContext
import com.aritxonly.bdfun.infra.bili.BiliException
import com.aritxonly.bdfun.infra.bili.HdClientIdentity
import com.aritxonly.bdfun.infra.bili.apiMessage
import com.aritxonly.bdfun.infra.bili.ensureBuvid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.GZIPInputStream

internal val imCodec by lazy {
    val text = checkNotNull(ImProtoCodec::class.java.getResourceAsStream("/im-schema.json")).bufferedReader().use { it.readText() }
    ImProtoCodec(JSONObject(text))
}

/**
 * 通用 B 站 protobuf-over-gRPC 请求通道（同时服务 IM、`DM/DmView` 字幕与 `DynRed` 动态红点）。
 * 所有鉴权缺失、HTTP 状态码与 gRPC status 统一归一化为 [BiliException]，不向上抛出裸 [IllegalStateException]。
 */
internal suspend fun BiliApiContext.grpcRequest(
    service: String,
    method: String,
    requestType: String,
    replyType: String,
    value: JSONObject,
    allowAnonymous: Boolean = false,
    codec: ImProtoCodec = imCodec,
): JSONObject = withContext(Dispatchers.IO) {
    val access = cookieJar.value("access_key")
    if (!allowAnonymous && access.isBlank()) {
        throw BiliException(-101, "消息功能需要 App 登录凭证，请重新扫码登录")
    }
    ensureBuvid()
    val buvid = cookieJar.value("buvid3")
    val metadata = JSONObject().apply { if (access.isNotBlank()) put("access_key", access) }
        .put("mobi_app", HdClientIdentity.mobiApp).put("device", "android")
        .put("build", HdClientIdentity.build).put("channel", "master").put("buvid", buvid).put("platform", "android")
    val device = JSONObject(metadata.toString()).apply { remove("access_key"); remove("device") }
        .put("app_id", 5).put("brand", "android").put("model", "android").put("osver", "15").put("version_name", "2.0.1")
    val bytes = codec.encode(requestType, value)
    val frame = ByteBuffer.allocate(5 + bytes.size).put(0).putInt(bytes.size).put(bytes).array()
    val request = Request.Builder().url("https://app.bilibili.com/$service/$method")
        .apply { if (access.isNotBlank()) header("authorization", "identify_v1 $access") }
        .header("User-Agent", HdClientIdentity.userAgent)
        .header("te", "trailers").header("grpc-accept-encoding", "gzip,identity")
        .header("x-bili-metadata-bin", metadataHeader("bilibili.metadata.Metadata", metadata))
        .header("x-bili-device-bin", metadataHeader("bilibili.metadata.device.Device", device))
        .header("x-bili-network-bin", metadataHeader("bilibili.metadata.network.Network", JSONObject().put("type", 1)))
        .header("x-bili-fawkes-req-bin", metadataHeader("bilibili.metadata.fawkes.FawkesReq",
            JSONObject().put("appkey", HdClientIdentity.mobiApp).put("env", "prod").put("session_id", java.util.UUID.randomUUID().toString().take(8))))
        .header("buvid", buvid)
        .apply { imClientEnvironmentHeaders().forEach { (name, headerValue) -> header(name, headerValue) } }
        .post(frame.toRequestBody("application/grpc".toMediaType())).build()
    imHttp.await(request).use { response ->
        if (response.code == 412) {
            throw BiliException(-412, apiMessage(-412, ""))
        }
        if (!response.isSuccessful) {
            val code = if (response.code in 400..599) response.code else -1
            throw BiliException(code, "消息服务 HTTP ${response.code}")
        }
        val responseBody = response.body ?: throw BiliException(-1, "服务器返回为空")
        val body = responseBody.bytes()
        val trailers = response.trailers()
        val status = response.header("grpc-status") ?: trailers["grpc-status"]
        if (status != "0") {
            if (debug) log("MSG", "grpc method=$method status=$status")
            val failure = imGrpcFailure(
                status = status,
                message = response.header("grpc-message") ?: trailers["grpc-message"],
                details = response.header("grpc-status-details-bin") ?: trailers["grpc-status-details-bin"],
            )
            throw BiliException(failure.code, failure.message)
        }
        try {
            codec.decode(replyType, decodeImFrame(body))
        } catch (_: IllegalArgumentException) {
            throw BiliException(-1, "数据解析失败")
        } catch (_: IllegalStateException) {
            throw BiliException(-1, "数据解析失败")
        }
    }
}

private fun metadataHeader(type: String, value: JSONObject) = Base64.getEncoder().encodeToString(imCodec.encode(type, value))

internal fun decodeImFrame(bytes: ByteArray): ByteArray {
    require(bytes.size >= 5) { "消息服务响应被截断" }
    val length = ByteBuffer.wrap(bytes, 1, 4).int
    require(length >= 0 && length == bytes.size - 5 && length <= 16 * 1024 * 1024) { "无效消息响应长度" }
    val body = bytes.copyOfRange(5, bytes.size)
    return when (bytes[0].toInt()) {
        0 -> body
        1 -> GZIPInputStream(body.inputStream()).use { input ->
            input.readNBytes(16 * 1024 * 1024 + 1).also { require(it.size <= 16 * 1024 * 1024) }
        }
        else -> error("不支持的消息压缩格式")
    }
}
