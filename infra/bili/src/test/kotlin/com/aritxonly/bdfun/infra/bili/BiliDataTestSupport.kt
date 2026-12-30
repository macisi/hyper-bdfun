package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.AutoCdnCache
import com.aritxonly.bdfun.infra.testing.MemorySharedPreferences
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

internal fun biliDataForTest(
    host: BiliHost = BiliHost.JvmDefault,
    initialWbiKeys: Pair<String, String>? =
        "testimgkey0123456789012345678901" to "testsubkey0123456789012345678901",
    webFeed: () -> Boolean = { false },
    cookies: Map<String, String> = mapOf("buvid3" to "TESTBUVID3"),
    autoCdnCache: AutoCdnCache? = null,
    handler: (Request) -> Response,
): Pair<BiliData, BiliCookieJar> {
    val jar = BiliCookieJar(MemorySharedPreferences())
    cookies.forEach { (name, value) -> jar.put(name, value) }
    val client = OkHttpClient.Builder()
        .addInterceptor { chain -> handler(chain.request()) }
        .build()
    val data = BiliData.create(
        cookieJar = jar,
        client = client,
        webSocketClient = client,
        host = host,
        autoCdnCache = autoCdnCache,
        initialWbiKeys = initialWbiKeys,
        webFeed = webFeed,
    )
    return data to jar
}

internal fun jsonResponse(request: Request, body: String, code: Int = 200): Response =
    Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("OK")
        .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
        .build()
