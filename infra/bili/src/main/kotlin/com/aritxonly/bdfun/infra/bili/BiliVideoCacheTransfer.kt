package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.VideoCacheTransfer
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class BiliVideoCacheTransfer(private val client: OkHttpClient = defaultCacheTransferClient()) : VideoCacheTransfer {
    override suspend fun download(
        url: String,
        path: String,
        onBytes: suspend (Long) -> Unit,
    ): Outcome<Long> = withContext(Dispatchers.IO) {
        transferResult {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BILI_UA)
                .header("Referer", "https://www.bilibili.com/")
                .header("Accept-Encoding", "identity")
                .get()
                .build()
            TrackDownload(File(path), onBytes).run(client, request)
        }
    }

    override suspend fun contentLength(url: String): Long = withContext(Dispatchers.IO) {
        cancellableCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BILI_UA)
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
                .header("User-Agent", BILI_UA)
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

    private suspend fun <T> executeCancellable(request: Request, block: suspend (Response) -> T): T {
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

/** 仅在本次同一地址的重试间续传，不能把旧任务或其他 CDN 的临时文件拼进来。 */
private class TrackDownload(private val file: File, private val onBytes: suspend (Long) -> Unit) {
    private var written = 0L
    private var etag: String? = null
    private var expected = -1L

    suspend fun run(client: OkHttpClient, request: Request): Long {
        var retries = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val validator = etag?.takeIf { written > 0 && file.length() == written }
            val next = if (validator == null) request else request.newBuilder()
                .header("Range", "bytes=$written-")
                .header("If-Range", validator)
                .build()
            val call = client.newCall(next)
            // 同步读取不会自行感知协程取消，删除任务时立刻释放连接和下载名额。
            val cancellation = Job(currentCoroutineContext().job)
            cancellation.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
            try {
                call.execute().use { response ->
                    currentCoroutineContext().ensureActive()
                    write(response, validator)
                }
                return written
            } catch (timeout: SocketTimeoutException) {
                if (retries >= 2) throw timeout
            } finally {
                cancellation.complete()
            }
            delay(500L shl retries)
            retries++
        }
    }

    private suspend fun write(response: Response, validator: String?) {
        val body = response.body ?: throw IOException("空响应")
        when (response.code) {
            200 -> {
                // 服务器忽略 Range 或资源已变更，完整响应必须覆盖旧内容。
                written = 0
                expected = response.header("Content-Length")?.toLongOrNull() ?: body.contentLength()
                etag = response.header("ETag")?.takeIf { it.length >= 2 && it.startsWith('"') && it.endsWith('"') }
            }
            206 -> validateRange(response, validator)
            else -> throw IOException("HTTP ${response.code}")
        }
        FileOutputStream(file, written > 0).use { output ->
            val input = body.byteStream()
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                currentCoroutineContext().ensureActive()
                output.write(buffer, 0, read)
                written += read
                onBytes(written)
            }
        }
        if (written == 0L || (expected >= 0 && written != expected)) {
            file.delete()
            throw IOException("下载长度不完整")
        }
    }

    private fun validateRange(response: Response, validator: String?) {
        val range = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matchEntire(response.header("Content-Range").orEmpty())
            ?.groupValues ?: throw IOException("无效的续传范围")
        val total = range[3].toLong()
        if (validator == null || response.header("ETag")?.let { it != validator } == true ||
            range[1].toLong() != written || total <= written || range[2].toLong() != total - 1 ||
            (expected >= 0 && expected != total)) throw IOException("续传内容不匹配")
        expected = total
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
