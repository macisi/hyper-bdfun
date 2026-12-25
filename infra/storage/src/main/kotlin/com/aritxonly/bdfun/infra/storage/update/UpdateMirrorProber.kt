package com.aritxonly.bdfun.infra.storage.update

import com.aritxonly.bdfun.core.domain.update.UpdateDownloadCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal class UpdateMirrorProber(baseClient: OkHttpClient) {
    private val probeClient = baseClient.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun rankCandidates(
        candidates: List<UpdateDownloadCandidate>,
        expectedSize: Long?,
    ): List<UpdateDownloadCandidate> {
        if (candidates.size <= 1) return candidates
        val results = coroutineScope {
            candidates.mapIndexed { index, candidate ->
                async(Dispatchers.IO) {
                    ProbeResult(index, candidate, probeLatencyMs(candidate.url, expectedSize))
                }
            }.awaitAll()
        }
        val reachable = results.filter { it.latencyMs != null }.sortedBy { it.latencyMs }
        val unreachable = results.filter { it.latencyMs == null }.sortedBy { it.index }
        return (reachable + unreachable).map { it.candidate }
    }

    private fun probeLatencyMs(url: String, expectedSize: Long?): Long? {
        val started = System.nanoTime()
        val request = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
            .header("User-Agent", "hyper-bdfun")
            .build()
        return try {
            probeClient.newCall(request).execute().use { response ->
                if (response.code != 200 && response.code != 206) return null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.startsWith("text/html") || contentType.startsWith("text/plain")) return null
                val reportedSize = parseTotalSize(response.header("Content-Range"), response.header("Content-Length"))
                if (expectedSize != null && expectedSize > 0L && reportedSize != null && reportedSize != expectedSize) {
                    return null
                }
                ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTotalSize(contentRange: String?, contentLength: String?): Long? {
        val fromRange = contentRange?.substringAfter('/', "")?.trim()?.toLongOrNull()
        if (fromRange != null && fromRange > 0L) return fromRange
        val fromLength = contentLength?.trim()?.toLongOrNull()
        return fromLength?.takeIf { it > 1L }
    }

    private data class ProbeResult(
        val index: Int,
        val candidate: UpdateDownloadCandidate,
        val latencyMs: Long?,
    )
}
