package com.aritxonly.bdfun.infra.bili

import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.TlsVersion

/**
 * 全 App 共用一个连接池、线程池与 DNS 缓存。
 *
 * 各个业务需要不同超时时用 `HttpClients.base.newBuilder()` 派生，
 * OkHttp 的 dispatcher / connectionPool / dns / TLS 策略会沿用同一份，
 * 避免每个模块各建一套线程或回退旧版 TLS 配置。
 */
object HttpClients {
    internal val cachingDns = BiliCachingDns()
    internal val warmup = BiliNetworkWarmup(cachingDns)

    /**
     * 兼容 Android 17 默认 TLS 1.3 / ECH 机制：
     * 使用 `allEnabledCipherSuites()` 保留系统全量现代套件（不主动降级/裁剪 CipherSuites），
     * 并显式开启 TLS 扩展支持（SNI / ALPN / ECH）。
     */
    @Suppress("DEPRECATION")
    val modernTlsSpec: ConnectionSpec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
        .allEnabledCipherSuites()
        .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
        .supportsTlsExtensions(true)
        .build()

    val base: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 10
            },
        )
        // 提高空闲连接数并保持 5 分钟保活窗口，减少 API / UPOS / 图片域名频繁重建 TLS 握手。
        .connectionPool(ConnectionPool(24, 5, TimeUnit.MINUTES))
        .dns(cachingDns)
        .connectionSpecs(listOf(modernTlsSpec, ConnectionSpec.CLEARTEXT))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    internal fun evictIdleConnections() {
        // onTrimMemory 在主线程回调，evictAll() 会同步关闭 socket / 发送 TLS close_notify，必须投递后台线程。
        base.dispatcher.executorService.execute {
            runCatching { base.connectionPool.evictAll() }
        }
    }
}
