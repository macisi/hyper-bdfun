package com.aritxonly.bdfun.infra.storage.update

import com.aritxonly.bdfun.core.domain.update.UpdateDownloadCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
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
                    ProbeResult(index, candidate, probeThroughput(candidate.url, expectedSize))
                }
            }.awaitAll()
        }
        val reachable = results.filter { it.metrics != null }
        val unreachable = results.filter { it.metrics == null }.sortedBy { it.index }
        val hasSubstantialSample = reachable.any { it.metrics!!.bytesRead >= SMALL_PAYLOAD_THRESHOLD }
        val rankedReachable = if (hasSubstantialSample) {
            val viable = reachable.filter { it.metrics!!.bytesPerSec >= MIN_VIABLE_BYTES_PER_SEC }
                .sortedWith(THROUGHPUT_COMPARATOR)
            val slow = reachable.filter { it.metrics!!.bytesPerSec < MIN_VIABLE_BYTES_PER_SEC }
                .sortedWith(THROUGHPUT_COMPARATOR)
            viable + slow
        } else {
            reachable.sortedWith(LATENCY_COMPARATOR)
        }
        return (rankedReachable + unreachable).map { it.candidate }
    }

    private suspend fun probeThroughput(url: String, expectedSize: Long?): ProbeMetrics? {
        val startedNs = System.nanoTime()
        val request = Request.Builder()
            .url(url)
            .header("Range", PROBE_RANGE_HEADER)
            .header("Cache-Control", "no-cache")
            .header("User-Agent", "hyper-bdfun")
            .build()
        val call = probeClient.newCall(request)
        val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute().use { response ->
                if (!isValidProbeResponse(response, expectedSize)) return null
                val ttfbMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
                val stream = response.body?.byteStream() ?: return null
                val buffer = ByteArray(16 * 1024)
                var bytesRead = 0L
                var abortedEarly = false
                try {
                    while (bytesRead < PROBE_MAX_BYTES) {
                        currentCoroutineContext().ensureActive()
                        val toRead = minOf(buffer.size.toLong(), PROBE_MAX_BYTES - bytesRead).toInt()
                        val read = stream.read(buffer, 0, toRead)
                        if (read == -1) break
                        bytesRead += read
                    }
                } catch (e: IOException) {
                    if (bytesRead <= 0L) return null
                    abortedEarly = true
                } finally {
                    if (bytesRead >= PROBE_MAX_BYTES || (response.code == 200 && bytesRead > 0L && !abortedEarly)) {
                        call.cancel()
                    }
                }
                if (bytesRead <= 0L) return null
                val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
                val bytesPerSec = (bytesRead * 1_000L) / elapsedMs
                ProbeMetrics(ttfbMs = ttfbMs, bytesPerSec = bytesPerSec, bytesRead = bytesRead)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            handle?.dispose()
        }
    }

    private fun isValidProbeResponse(response: Response, expectedSize: Long?): Boolean {
        if (response.code != 200 && response.code != 206) return false
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (contentType.startsWith("text/html") || contentType.startsWith("text/plain")) return false
        val contentLength = response.header("Content-Length")?.trim()?.toLongOrNull()
        if (contentLength != null && contentLength <= 0L) return false
        val reportedSize = if (response.code == 206) {
            response.header("Content-Range")?.substringAfter('/', "")?.trim()?.toLongOrNull()
        } else {
            contentLength
        }
        if (reportedSize != null && reportedSize <= 0L) return false
        if (expectedSize != null && expectedSize > 0L && reportedSize != null && reportedSize != expectedSize) {
            return false
        }
        return true
    }

    private data class ProbeMetrics(
        val ttfbMs: Long,
        val bytesPerSec: Long,
        val bytesRead: Long,
    )

    private data class ProbeResult(
        val index: Int,
        val candidate: UpdateDownloadCandidate,
        val metrics: ProbeMetrics?,
    )

    private companion object {
        const val PROBE_MAX_BYTES = 256L * 1024L
        const val PROBE_RANGE_HEADER = "bytes=0-262143"
        const val SMALL_PAYLOAD_THRESHOLD = 32L * 1024L
        const val MIN_VIABLE_BYTES_PER_SEC = 80L * 1024L

        val THROUGHPUT_COMPARATOR = compareByDescending<ProbeResult> { it.metrics!!.bytesPerSec }
            .thenBy { it.metrics!!.ttfbMs }
            .thenBy { it.index }

        val LATENCY_COMPARATOR = compareBy<ProbeResult> { it.metrics!!.ttfbMs }
            .thenByDescending { it.metrics!!.bytesPerSec }
            .thenBy { it.index }
    }
}
