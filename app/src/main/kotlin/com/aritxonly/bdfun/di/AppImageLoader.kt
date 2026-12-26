package com.aritxonly.bdfun.di

import android.content.ComponentCallbacks2
import android.content.Context
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.crossfade
import coil3.size.Size
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.infra.bili.BiliBackend
import com.aritxonly.bdfun.infra.bili.HttpClients
import com.aritxonly.bdfun.ui.FeedGridThumbnail
import com.aritxonly.bdfun.ui.PhotoThumbCache
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private val installed = AtomicBoolean(false)

/**
 * 全应用共用的 Coil 3 图片加载器。
 *
 * B 站图片 CDN 对部分稿件封面/番剧图做防盗链：不带 Referer 会返回 403，
 * 表现就是某些封面一直转圈、永远加载不出来。这里统一补上 Referer/UA，
 * 并沿用 `HttpClients.base` 统一连接池/DNS/现代 TLS 策略与磁盘缓存。
 */
internal fun installAppImageLoader(context: Context) {
    if (!installed.compareAndSet(false, true)) return
    val appContext = context.applicationContext
    val okHttp = HttpClients.base.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Referer", "https://www.bilibili.com/")
                .header("User-Agent", BiliBackend.UA)
                .build()
            chain.proceed(request)
        }
        .build()
    val loader = ImageLoader.Builder(appContext)
        // 动态图的解码器默认不注册，GIF 会一直按静态图/失败处理；minSdk 37 直接用 AnimatedImageDecoder。
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { okHttp }))
            add(com.aritxonly.bdfun.ui.FeedGridThumbnailMapper)
            add(AnimatedImageDecoder.Factory())
        }
        .crossfade(true)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(appContext, 0.15)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(appContext.cacheDir.resolve("bili_image_cache").toOkioPath())
                .maxSizeBytes(256L * 1024 * 1024)
                .build()
        }
        .apply {
            if (BuildConfig.DEBUG) {
                eventListenerFactory(CoilDiagnosticsEventListenerFactory())
            }
        }
        .build()
    SingletonImageLoader.setSafe { loader }
}

/**
 * 响应进程级 `onTrimMemory` 修剪 Coil 内存缓存（含弹幕表情解码复用）与列表缩略图缓存：
 * - `TRIM_MEMORY_UI_HIDDEN`（40）及以上主动收缩内存缓存并收紧缩略图缓存；
 * - 临界内存压力时直接清空 Coil 内存缓存；
 * - 仅在已安装 [installAppImageLoader] 后访问 Coil，避免启动早期触发默认无参初始化。
 */
@Suppress("DEPRECATION")
internal fun trimAppImageMemory(context: Context, level: Int) {
    val critical = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
    val moderateTrim = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
    val hiddenOnly = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && !moderateTrim

    if (critical) {
        PhotoThumbCache.trim((16 * 1024 * 1024) / 3)
    } else if (moderateTrim) {
        PhotoThumbCache.trim(8 * 1024 * 1024)
    }

    if (!installed.get()) return
    val memoryCache = SingletonImageLoader.get(context.applicationContext).memoryCache ?: return
    when {
        critical -> memoryCache.clear()
        moderateTrim -> memoryCache.trimToSize(memoryCache.maxSize / 2)
        hiddenOnly -> memoryCache.trimToSize((memoryCache.maxSize * 3) / 4)
    }
}

private class CoilDiagnosticsEventListenerFactory : EventListener.Factory {
    private val nextId = AtomicLong(0L)
    override fun create(request: ImageRequest): EventListener =
        CoilRequestTracker(nextId.incrementAndGet())
}

private class CoilRequestTracker(private val id: Long) : EventListener() {
    private val startNs = System.nanoTime()
    @Volatile private var stage = "init"
    @Volatile private var resolvedSize = "?"
    @Volatile private var mappedTarget: String? = null

    override fun onStart(request: ImageRequest) {
        stage = "start"
        LogCollector.record(
            "COIL",
            "start #$id ${summarizeCoilData(request.data)} sz=${summarizeSizeResolver(request)}",
        )
    }

    override fun resolveSizeEnd(request: ImageRequest, size: Size) {
        resolvedSize = "${size.width}x${size.height}"
    }

    override fun mapEnd(request: ImageRequest, output: Any) {
        if (output is String) mappedTarget = summarizeCoilUrl(output)
    }

    override fun fetchStart(request: ImageRequest, fetcher: Fetcher, options: Options) {
        stage = "fetch:${fetcher.javaClass.simpleName}"
    }

    override fun fetchEnd(
        request: ImageRequest,
        fetcher: Fetcher,
        options: Options,
        result: FetchResult?,
    ) {
        stage = "fetched"
    }

    override fun decodeStart(request: ImageRequest, decoder: Decoder, options: Options) {
        stage = "decode:${decoder.javaClass.simpleName}"
    }

    override fun decodeEnd(
        request: ImageRequest,
        decoder: Decoder,
        options: Options,
        result: DecodeResult?,
    ) {
        stage = "decoded"
    }

    override fun onSuccess(request: ImageRequest, result: SuccessResult) {
        val target = mappedTarget ?: summarizeCoilData(request.data)
        LogCollector.record(
            "COIL",
            "ok #$id ${result.dataSource} ${result.image.width}x${result.image.height} " +
                "sampled=${result.isSampled} sz=$resolvedSize dt=${elapsedMs()}ms $target",
        )
    }

    override fun onError(request: ImageRequest, result: ErrorResult) {
        val t = result.throwable
        val cause = t.cause?.let { " cause=${it.javaClass.simpleName}:${it.message}" }.orEmpty()
        LogCollector.record(
            "COIL",
            "err #$id stage=$stage sz=$resolvedSize dt=${elapsedMs()}ms " +
                "err=${t.javaClass.name}:${t.message}$cause " +
                "url=${summarizeCoilData(request.data)} mapped=$mappedTarget " +
                "diskKey=${request.diskCacheKey} memKey=${request.memoryCacheKey}",
        )
    }

    override fun onCancel(request: ImageRequest) {
        LogCollector.record(
            "COIL",
            "cancel #$id stage=$stage sz=$resolvedSize dt=${elapsedMs()}ms " +
                "url=${summarizeCoilData(request.data)} mapped=$mappedTarget",
        )
    }

    private fun elapsedMs(): Long = (System.nanoTime() - startNs) / 1_000_000L
}

private fun summarizeCoilData(data: Any?): String = when (data) {
    is String -> summarizeCoilUrl(data)
    is FeedGridThumbnail -> "grid(${summarizeCoilUrl(data.url)},r=${data.aspectRatio})"
    null -> "<null>"
    else -> data.javaClass.simpleName
}

private fun summarizeCoilUrl(raw: String): String {
    if (raw.isBlank()) return "<blank>"
    val clean = raw.substringBefore('?').substringBefore('#')
    val schemeEnd = clean.indexOf("://")
    if (schemeEnd < 0) return clean.takeLast(48)
    val hostStart = schemeEnd + 3
    val pathStart = clean.indexOf('/', hostStart)
    if (pathStart < 0) return clean
    val host = clean.substring(0, pathStart)
    val path = clean.substring(pathStart)
    return if (path.length <= 44) "$host$path" else "$host/...${path.takeLast(40)}"
}

private fun summarizeSizeResolver(request: ImageRequest): String =
    request.sizeResolver.toString().removePrefix("RealSizeResolver(size=").removeSuffix(")").take(48)
