package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.VideoCacheTransfer
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class BiliVideoCacheTransfer(private val client: OkHttpClient = defaultCacheTransferClient()) : VideoCacheTransfer {
    override suspend fun download(
        url: String,
        path: String,
        onBytes: suspend (Long) -> Unit,
    ): Outcome<Long> = withContext(Dispatchers.IO) {
        val target = File(path)
        transferResult {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BiliBackend.UA)
                .header("Referer", "https://www.bilibili.com/")
                .get()
                .build()
            executeCancellable(request) { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("空响应")
                val expectedLength = response.header("Content-Length")?.toLongOrNull() ?: body.contentLength()
                var total = 0L
                try {
                    target.outputStream().use { output ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(256 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                total += read
                                onBytes(total)
                            }
                        }
                    }
                    if (total <= 0L || (expectedLength > 0L && total != expectedLength)) {
                        throw IOException("下载不完整 ($total/$expectedLength)")
                    }
                    total
                } catch (error: Throwable) {
                    target.delete()
                    throw error
                }
            }
        }
    }

    override suspend fun contentLength(url: String): Long = withContext(Dispatchers.IO) {
        cancellableCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BiliBackend.UA)
                .header("Referer", "https://www.bilibili.com/")
                .head()
                .build()
            executeCancellable(request) { response ->
                response.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)
    }

    override suspend fun cover(url: String, path: String): String = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext ""
        val target = File(path)
        cancellableCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BiliBackend.UA)
                .header("Referer", "https://www.bilibili.com/")
                .get()
                .build()
            executeCancellable(request) { response ->
                if (!response.isSuccessful) return@executeCancellable ""
                val body = response.body ?: return@executeCancellable ""
                target.outputStream().use { output ->
                    body.byteStream().use { input -> input.copyTo(output) }
                }
                if (target.length() > 0) target.absolutePath else ""
            }
        }.getOrDefault("")
    }

    private suspend fun <T> executeCancellable(request: Request, block: suspend (okhttp3.Response) -> T): T {
        val call = client.newCall(request)
        val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute().use { block(it) }
        } finally {
            handle?.dispose()
        }
    }

}

internal suspend fun <T> transferResult(block: suspend () -> T): Outcome<T> = try {
    Outcome.Success(block())
} catch (cancel: CancellationException) {
    throw cancel
} catch (failure: Exception) {
    Outcome.Failure(AppError.Network(failure.message ?: "下载失败"))
}

internal fun defaultCacheTransferClient(): OkHttpClient = HttpClients.base.newBuilder()
        // 长视频只限制连接和单次读取，避免继承普通 API 的 18 秒总时限。
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
