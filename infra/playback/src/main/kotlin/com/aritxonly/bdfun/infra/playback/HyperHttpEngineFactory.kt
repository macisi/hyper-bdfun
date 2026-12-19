@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.net.http.HttpEngine
import android.os.Build
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpEngineDataSource
import androidx.media3.datasource.TransferListener
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * 零体积系统级 `HttpEngine` 流媒体传输通道工厂：
 * - 在 Android 14+（API 34+）或 Android 12+ 且 `SdkExtensions(S) >= 7` 的系统上，进程级懒加载并缓存单个
 *   [HttpEngine] 实例，开启 HTTP/3 (QUIC)、HTTP/2 与 Brotli，并使用独立缓存目录持久化 QUIC 0-RTT/Alt-Svc 元数据；
 * - 通过 Media3 官方 [HttpEngineDataSource.Factory] 承载音视频分片与直播流；
 * - 在低版本系统（含 Robolectric SDK 33）或初始化异常时无感回退至 [DefaultHttpDataSource.Factory]。
 */
object HyperHttpEngineFactory {
    private const val MIN_S_EXTENSION_VERSION = 7
    private const val CACHE_DIR_NAME = "httpengine"
    private const val ENGINE_DISK_CACHE_BYTES = 2L * 1024 * 1024
    private const val ENGINE_MEMORY_CACHE_BYTES = 512L * 1024

    internal interface EngineBridge {
        fun createDataSourceFactory(
            appContext: Context,
            executor: Executor,
            userAgent: String,
            headers: Map<String, String>,
            connectTimeoutMs: Int,
            readTimeoutMs: Int,
            allowCrossProtocolRedirects: Boolean,
            transferListener: TransferListener?,
        ): HttpDataSource.Factory

        fun engineVersion(appContext: Context): String?
    }

    private val callbackExecutor: Executor by lazy {
        Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "bdFun-HttpEngine").apply { isDaemon = true }
        }
    }

    fun createFactory(
        context: Context,
        userAgent: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int = 5_000,
        readTimeoutMs: Int = 10_000,
        allowCrossProtocolRedirects: Boolean = false,
        transferListener: TransferListener? = null,
    ): HttpDataSource.Factory = createFactoryInternal(
        context = context,
        userAgent = userAgent,
        headers = headers,
        connectTimeoutMs = connectTimeoutMs,
        readTimeoutMs = readTimeoutMs,
        allowCrossProtocolRedirects = allowCrossProtocolRedirects,
        transferListener = transferListener,
    )

    /** 返回当前进程实际生效的流媒体 HTTP 传输层摘要（供设置/诊断卡片直接读取）。 */
    fun transportSummary(context: Context): String = transportSummaryInternal(context)

    internal fun isHttpEngineSupported(
        sdkInt: Int = Build.VERSION.SDK_INT,
        sExtensionVersion: () -> Int = ::readSExtensionVersion,
    ): Boolean {
        if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        if (sdkInt < Build.VERSION_CODES.S) return false
        return runCatching { sExtensionVersion() >= MIN_S_EXTENSION_VERSION }.getOrDefault(false)
    }

    internal fun createFactoryInternal(
        context: Context,
        userAgent: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int = 5_000,
        readTimeoutMs: Int = 10_000,
        allowCrossProtocolRedirects: Boolean = false,
        transferListener: TransferListener? = null,
        sdkInt: Int = Build.VERSION.SDK_INT,
        sExtensionVersion: () -> Int = ::readSExtensionVersion,
        bridgeProvider: () -> EngineBridge = ::defaultEngineBridge,
    ): HttpDataSource.Factory {
        val appContext = context.applicationContext ?: context
        if (isHttpEngineSupported(sdkInt, sExtensionVersion)) {
            val engineFactory = runCatching {
                bridgeProvider().createDataSourceFactory(
                    appContext = appContext,
                    executor = callbackExecutor,
                    userAgent = userAgent,
                    headers = headers,
                    connectTimeoutMs = connectTimeoutMs,
                    readTimeoutMs = readTimeoutMs,
                    allowCrossProtocolRedirects = allowCrossProtocolRedirects,
                    transferListener = transferListener,
                )
            }.getOrNull()
            if (engineFactory != null) return engineFactory
        }
        return buildFallbackFactory(
            userAgent = userAgent,
            headers = headers,
            connectTimeoutMs = connectTimeoutMs,
            readTimeoutMs = readTimeoutMs,
            allowCrossProtocolRedirects = allowCrossProtocolRedirects,
            transferListener = transferListener,
        )
    }

    internal fun transportSummaryInternal(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
        sExtensionVersion: () -> Int = ::readSExtensionVersion,
        bridgeProvider: () -> EngineBridge = ::defaultEngineBridge,
    ): String {
        val appContext = context.applicationContext ?: context
        if (isHttpEngineSupported(sdkInt, sExtensionVersion)) {
            val version = runCatching { bridgeProvider().engineVersion(appContext) }.getOrNull()
            if (version != null) {
                val detail = version.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                return "HttpEngine (HTTP/3 QUIC + HTTP/2 + Brotli$detail)"
            }
        }
        return "DefaultHttpDataSource (回退通道 · SDK $sdkInt)"
    }

    private fun buildFallbackFactory(
        userAgent: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        allowCrossProtocolRedirects: Boolean,
        transferListener: TransferListener?,
    ): DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setDefaultRequestProperties(headers)
        .setConnectTimeoutMs(connectTimeoutMs)
        .setReadTimeoutMs(readTimeoutMs)
        .setAllowCrossProtocolRedirects(allowCrossProtocolRedirects)
        .apply {
            if (transferListener != null) setTransferListener(transferListener)
        }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readSExtensionVersion(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) }.getOrDefault(0)
        } else {
            0
        }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun defaultEngineBridge(): EngineBridge = Api34EngineBridge

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private object Api34EngineBridge : EngineBridge {
        private val lock = Any()

        @Volatile
        private var cachedEngine: HttpEngine? = null

        override fun createDataSourceFactory(
            appContext: Context,
            executor: Executor,
            userAgent: String,
            headers: Map<String, String>,
            connectTimeoutMs: Int,
            readTimeoutMs: Int,
            allowCrossProtocolRedirects: Boolean,
            transferListener: TransferListener?,
        ): HttpDataSource.Factory {
            val engine = obtainOrBuildEngine(appContext)
            return HttpEngineDataSource.Factory(engine, executor)
                .setUserAgent(userAgent)
                .setDefaultRequestProperties(headers)
                .setConnectionTimeoutMs(connectTimeoutMs)
                .setReadTimeoutMs(readTimeoutMs)
                .setResetTimeoutOnRedirects(allowCrossProtocolRedirects)
                .apply {
                    if (transferListener != null) setTransferListener(transferListener)
                }
        }

        override fun engineVersion(appContext: Context): String? {
            obtainOrBuildEngine(appContext)
            return runCatching { HttpEngine.getVersionString() }.getOrDefault("")
        }

        private fun obtainOrBuildEngine(appContext: Context): HttpEngine {
            cachedEngine?.let { return it }
            return synchronized(lock) {
                cachedEngine ?: buildEngine(appContext).also { cachedEngine = it }
            }
        }

        private fun buildEngine(appContext: Context): HttpEngine {
            val storageDir = File(appContext.cacheDir, CACHE_DIR_NAME)
            val storageReady = runCatching {
                (storageDir.exists() && storageDir.isDirectory) || storageDir.mkdirs()
            }.getOrDefault(false)
            val builder = HttpEngine.Builder(appContext)
                .setEnableHttp2(true)
                .setEnableQuic(true)
                .setEnableBrotli(true)
            if (storageReady) {
                builder.setStoragePath(storageDir.absolutePath)
                builder.setEnableHttpCache(
                    HttpEngine.Builder.HTTP_CACHE_DISK_NO_HTTP,
                    ENGINE_DISK_CACHE_BYTES,
                )
            } else {
                builder.setEnableHttpCache(
                    HttpEngine.Builder.HTTP_CACHE_IN_MEMORY,
                    ENGINE_MEMORY_CACHE_BYTES,
                )
            }
            return builder.build()
        }
    }
}
