package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.core.domain.ChatUploadedImage
import org.json.JSONObject

/**
 * 纯 JVM 内存录制/脚本化 [ImTransport]：
 * 每次 gRPC 请求均使用真实 [imCodec] 校验描述符编码，确保方法与请求消息类型（如 `UnPinSessionReq`）严格匹配 schema。
 */
internal class FakeImTransport(
    var currentCredentials: ImCredentials = ImCredentials(
        mid = 100L,
        csrf = "csrf-test",
        hasSession = true,
        accessKey = "",
    ),
) : ImTransport {
    val httpCalls = mutableListOf<ImHttpCall>()
    val grpcCalls = mutableListOf<ImGrpcCall>()
    val uploadCalls = mutableListOf<Pair<String, String>>()
    val userBriefCalls = mutableListOf<Long>()

    var httpHandler: suspend (ImHttpCall) -> JSONObject = { JSONObject().put("code", 0).put("data", JSONObject()) }
    var grpcHandler: suspend (ImGrpcCall) -> JSONObject = { JSONObject() }
    var uploadHandler: suspend (String, String) -> ChatUploadedImage = { ref, _ ->
        ChatUploadedImage("https://i0.hdslb.com/$ref.jpg", 640, 480, 12.5, "jpg")
    }
    var userBriefs = mutableMapOf<Long, Pair<String, String>>()

    fun useWebOnly(mid: Long = 100L, csrf: String = "csrf-web") {
        currentCredentials = ImCredentials(mid = mid, csrf = csrf, hasSession = true, accessKey = "")
    }

    fun useAppGrpc(mid: Long = 100L, csrf: String = "csrf-app", accessKey: String = "ak-app") {
        currentCredentials = ImCredentials(mid = mid, csrf = csrf, hasSession = true, accessKey = accessKey)
    }

    fun useUnauthenticated() {
        currentCredentials = ImCredentials(mid = 0L, csrf = "", hasSession = false, accessKey = "")
    }

    fun clearRecorded() {
        httpCalls.clear()
        grpcCalls.clear()
        uploadCalls.clear()
        userBriefCalls.clear()
    }

    override fun credentials(): ImCredentials = currentCredentials

    override suspend fun http(call: ImHttpCall): JSONObject {
        httpCalls += call
        return httpHandler(call)
    }

    override suspend fun grpc(call: ImGrpcCall): JSONObject {
        // 强制走真实 proto 描述符编码，防止拼错消息类型名在假桩下漏检。
        imCodec.encode(call.fullRequestType, call.payload)
        grpcCalls += call
        val reply = grpcHandler(call)
        imCodec.encode(call.fullReplyType, reply)
        return reply
    }

    override suspend fun uploadImage(reference: String, csrf: String): ChatUploadedImage {
        uploadCalls += reference to csrf
        return uploadHandler(reference, csrf)
    }

    override suspend fun resolveUserBrief(mid: Long): Pair<String, String>? {
        userBriefCalls += mid
        return userBriefs[mid]
    }
}
