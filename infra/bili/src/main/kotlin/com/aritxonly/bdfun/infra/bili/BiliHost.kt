package com.aritxonly.bdfun.infra.bili

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import com.aritxonly.bdfun.core.domain.AutoCdnCache

/** Android 宿主装配 BiliData 的唯一平台入口，避免核心传输层接触 Context。 */
fun BiliData.Companion.android(
    context: Context,
    debug: Boolean = false,
    log: (String, String) -> Unit = { _, _ -> },
    autoCdnCache: AutoCdnCache? = null,
): BiliData {
    val cookieJar = BiliCookieJar(context)
    val client = HttpClients.base.newBuilder().cookieJar(cookieJar).build()
    val webSocketClient = HttpClients.base.newBuilder().cookieJar(cookieJar).build()
    return BiliData.create(
        cookieJar = cookieJar,
        client = client,
        webSocketClient = webSocketClient,
        host = AndroidBiliHost(context),
        debug = debug,
        log = log,
        autoCdnCache = autoCdnCache,
    )
}

internal class EncodedImage(
    val bytes: ByteArray,
    val mimeType: String,
    val extension: String,
    val width: Int,
    val height: Int,
)

internal interface BiliHost {
    fun readImage(reference: String): EncodedImage?
    fun deviceInfo(): String
    fun networkSummary(): String

    object JvmDefault : BiliHost {
        override fun readImage(reference: String): EncodedImage? = null
        override fun deviceInfo(): String =
            "device=${System.getProperty("os.name")}/${System.getProperty("os.arch")} sdk=jvm"
        override fun networkSummary(): String =
            "net=jvm vpn=false proxy=${defaultProxySummary()}"
    }
}

internal class AndroidBiliHost(context: Context) : BiliHost {
    private val appContext = context.applicationContext

    override fun readImage(reference: String): EncodedImage? = cancellableCatching {
        val uri = Uri.parse(reference)
        val resolver = appContext.contentResolver
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@cancellableCatching null
        val mime = resolver.getType(uri) ?: "image/jpeg"
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
        // 只读图片头拿宽高：整张解码一张几十兆的照片只为两个数字，很容易 OOM。
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        EncodedImage(
            bytes = bytes,
            mimeType = mime,
            extension = extension,
            width = bounds.outWidth.coerceAtLeast(0),
            height = bounds.outHeight.coerceAtLeast(0),
        )
    }.getOrNull()

    override fun deviceInfo(): String =
        "device=${Build.MANUFACTURER}/${Build.MODEL} sdk=${Build.VERSION.SDK_INT}"

    override fun networkSummary(): String {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val transports = buildList {
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("wifi")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("cell")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("ethernet")
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("vpn")
        }.joinToString("+").ifBlank { "none" }
        return "net=$transports vpn=${caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)} proxy=${defaultProxySummary()}"
    }
}

private fun defaultProxySummary(): String? = cancellableCatching {
    java.net.ProxySelector.getDefault()
        ?.select(java.net.URI("https://api.bilibili.com"))
        ?.firstOrNull()
        ?.toString()
}.getOrNull()

/** 供 app 进程级 `onTrimMemory` 修剪分段弹幕缓存、元数据缓存及空闲连接池。 */
@Suppress("DEPRECATION")
fun trimBiliMemoryCaches(level: Int) {
    val pressure = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> BiliMemoryPressure.CRITICAL
        level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> BiliMemoryPressure.MODERATE
        level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> BiliMemoryPressure.HIDDEN
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> BiliMemoryPressure.LOW_RUNNING
        else -> return
    }
    BiliMemoryCaches.trim(pressure)
}
