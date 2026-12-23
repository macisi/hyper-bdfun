package com.aritxonly.bdfun.di

import android.content.ComponentCallbacks2
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.aritxonly.bdfun.infra.bili.BiliBackend
import com.aritxonly.bdfun.infra.bili.HttpClients
import com.aritxonly.bdfun.ui.PhotoThumbCache
import okio.Path.Companion.toOkioPath
import java.util.concurrent.atomic.AtomicBoolean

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
