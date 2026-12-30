package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import com.aritxonly.bdfun.infra.bili.BILI_VC
import com.aritxonly.bdfun.infra.bili.BiliApiContext
import com.aritxonly.bdfun.infra.bili.BiliException
import com.aritxonly.bdfun.infra.bili.apiMessage
import com.aritxonly.bdfun.infra.bili.rawRequest
import com.aritxonly.bdfun.infra.bili.userBrief
import org.json.JSONObject

/** 私信双通道鉴权形态：有 App access_key 时走 gRPC，仅 Web Cookie 时走 VC HTTP。 */
internal enum class ImAuthMode {
    AppGrpc,
    WebOnly,
    Unauthenticated,
}

internal data class ImCredentials(
    val mid: Long,
    val csrf: String,
    val hasSession: Boolean,
    val accessKey: String,
) {
    val mode: ImAuthMode
        get() = when {
            accessKey.isNotBlank() -> ImAuthMode.AppGrpc
            hasSession -> ImAuthMode.WebOnly
            else -> ImAuthMode.Unauthenticated
        }
}

internal data class ImHttpCall(
    val path: String,
    val params: Map<String, String>,
    val base: String = BILI_VC,
    val method: String = "GET",
    val signed: Boolean = false,
)

internal enum class ImGrpcService(val service: String, val typePrefix: String) {
    AppIm("bilibili.app.im.v1.im", "bilibili.app.im.v1."),
    LegacyInterface("bilibili.im.interface.v1.ImInterface", "bilibili.im.interfaces.v1."),
}

internal data class ImGrpcCall(
    val service: ImGrpcService,
    val method: String,
    val requestType: String,
    val replyType: String,
    val payload: JSONObject = JSONObject(),
) {
    val fullRequestType: String get() = service.typePrefix + requestType
    val fullReplyType: String get() = service.typePrefix + replyType
}

/**
 * B 站私信统一窄传输端口：
 * 生产环境由 [OkHttpImTransport] 对接 OkHttp + WBI 签名 + [ImProtoCodec]；
 * 纯 JVM 单测注入内存录制/脚本化桩，无需真实网络。
 */
internal interface ImTransport {
    fun credentials(): ImCredentials
    suspend fun http(call: ImHttpCall): JSONObject
    suspend fun grpc(call: ImGrpcCall): JSONObject
    suspend fun uploadImage(reference: String, csrf: String): ChatUploadedImage
    suspend fun resolveUserBrief(mid: Long): Pair<String, String>? = null
}

internal class OkHttpImTransport(private val api: BiliApiContext) : ImTransport {
    override fun credentials(): ImCredentials = ImCredentials(
        mid = api.mid,
        csrf = api.csrf,
        hasSession = api.isLoggedIn,
        accessKey = api.cookieJar.value("access_key"),
    )

    override suspend fun http(call: ImHttpCall): JSONObject {
        val root = api.rawRequest(
            path = call.path,
            params = call.params,
            signed = call.signed,
            base = call.base,
            method = call.method,
            tolerateEmptyBody = false,
        )
        val code = root.optInt("code", 0)
        if (code != 0) throw BiliException(code, apiMessage(code, root.optString("message")))
        return root
    }

    override suspend fun grpc(call: ImGrpcCall): JSONObject = api.grpcRequest(
        service = call.service.service,
        method = call.method,
        requestType = call.fullRequestType,
        replyType = call.fullReplyType,
        value = call.payload,
    )

    override suspend fun uploadImage(reference: String, csrf: String): ChatUploadedImage =
        api.imUploadImage(reference, csrf)

    override suspend fun resolveUserBrief(mid: Long): Pair<String, String>? =
        api.messageUsers.get(mid) ?: api.userBrief(mid)?.also { (name, avatar) ->
            api.messageUsers.put(mid, name, avatar)
        }
}
