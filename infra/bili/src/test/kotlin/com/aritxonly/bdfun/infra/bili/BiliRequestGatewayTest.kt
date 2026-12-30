package com.aritxonly.bdfun.infra.bili

import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder

class BiliRequestGatewayTest {
    @Test fun signedPostSignsUrlQueryWithoutLeakingCsrfAndKeepsParamsInFormBody() = runBlocking {
        var captured: Request? = null
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            captured = chain.request()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"code":0,"data":{}}""".toResponseBody())
                .build()
        }.build()
        val gateway = BiliRequestGateway(
            http = BiliHttpClient(client, debug = false) { _, _ -> },
            beforeRequest = {},
            signQuery = { params ->
                params["wts"] = "1700000000"
                params["w_rid"] = "abc123"
                params.entries.joinToString("&") { "${it.key}=${it.value}" }
            },
            refreshSigningKeys = {},
            encode = { URLEncoder.encode(it, "UTF-8") },
            debug = false,
            apiBase = "https://api.bilibili.com",
            passportBase = "https://passport.bilibili.com",
            defaultUserAgent = "test-ua",
        )

        gateway.rawRequest(
            path = "/msg/send",
            params = mapOf("msg" to "hello", "csrf" to "secret-csrf", "csrf_token" to "secret-csrf", "web_location" to "444.8"),
            signed = true,
            base = "https://api.live.bilibili.com",
            method = "POST",
        )

        val request = checkNotNull(captured)
        assertEquals("POST", request.method)
        assertEquals("abc123", request.url.queryParameter("w_rid"))
        assertEquals("1700000000", request.url.queryParameter("wts"))
        assertEquals("444.8", request.url.queryParameter("web_location"))
        assertFalse(request.url.toString().contains("csrf"))
        assertFalse(request.url.toString().contains("secret-csrf"))

        val form = request.body as? FormBody
        assertNotNull(form)
        val bodyMap = (0 until form!!.size).associate { form.name(it) to form.value(it) }
        assertEquals("hello", bodyMap["msg"])
        assertEquals("secret-csrf", bodyMap["csrf"])
        assertTrue(bodyMap.containsKey("csrf_token"))
    }
}
