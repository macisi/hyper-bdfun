package com.aritxonly.bdfun.infra.storage.update

import com.aritxonly.bdfun.core.domain.update.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

class UpdateDownloadPipelineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val apkUrl = "https://github.com/macisi/hyper-bdfun/releases/download/v2.2.0/hyper-bdfun-v2.2.0.apk"
    private val validPayload = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x08, 0x00, 0x01, 0x02)
    private val validSha256 = MessageDigest.getInstance("SHA-256").digest(validPayload)
        .joinToString("") { "%02x".format(it) }

    @Test fun verifierRejectsHtmlAndWrongSha256AndAcceptsValidApk() {
        val html = File(tempFolder.root, "page.apk").apply { writeText("<html>404</html>") }
        assertTrue(UpdateApkVerifier.verify(html, validSha256, null) is ApkVerificationResult.Invalid)

        val good = File(tempFolder.root, "good.apk").apply { writeBytes(validPayload) }
        val ok = UpdateApkVerifier.verify(good, validSha256, validPayload.size.toLong())
        assertEquals(ApkVerificationResult.Valid(verifiedSha256 = true), ok)

        val wrongSha = "0".repeat(64)
        assertTrue(UpdateApkVerifier.verify(good, wrongSha, null) is ApkVerificationResult.Invalid)
    }

    @Test fun downloaderFallsBackFromCorruptedMirrorToValidNextSource() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            val isProbe = chain.request().header("Range")?.startsWith("bytes=0-") == true
            when {
                url.startsWith("https://bad-mirror.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (isProbe) 206 else 200)
                    .message("OK")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .body(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x7F, 0x7F, 0x7F, 0x7F, 0x7F, 0x7F)
                        .toResponseBody("application/octet-stream".toMediaType()))
                    .build()
                url.startsWith("https://good-mirror.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (isProbe) 206 else 200)
                    .message("OK")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .body((if (isProbe) validPayload.copyOfRange(0, 1) else validPayload)
                        .toResponseBody("application/octet-stream".toMediaType()))
                    .build()
                else -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Down")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }.build()

        val cacheDir = tempFolder.newFolder("update-apks")
        val downloader = UpdateDownloader({ cacheDir }, client)
        val release = UpdateRelease(
            version = AppVersion.parse("2.2.0")!!,
            notes = "- Test",
            page = "https://github.com/macisi/hyper-bdfun/releases/tag/v2.2.0",
            apk = apkUrl,
            sha256 = validSha256,
            apkSize = validPayload.size.toLong(),
        )
        downloader.start(
            scope = this,
            release = release,
            mirrorPrefixes = listOf("https://bad-mirror.test/", "https://good-mirror.test/"),
            mode = UpdateDownloadMode.AUTO_ACCELERATE,
        )
        while (downloader.state.value !is UpdateDownloadState.ReadyToInstall &&
            downloader.state.value !is UpdateDownloadState.Failed
        ) {
            kotlinx.coroutines.delay(10)
        }
        val finalState = downloader.state.value
        assertTrue("Expected ReadyToInstall, got $finalState", finalState is UpdateDownloadState.ReadyToInstall)
        val ready = finalState as UpdateDownloadState.ReadyToInstall
        assertTrue(ready.verifiedSha256)
        assertEquals("加速节点 · good-mirror.test", ready.sourceLabel)
        assertTrue(File(ready.filePath).exists())
    }

    @Test fun proberPrefersHigherThroughputOverLowerTtfbAndCaps200Response() = runBlocking {
        val fullApkSize = 4L * 1024L * 1024L
        val mirror200ReadBytes = AtomicLong(0L)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            when {
                url.startsWith("https://low-ttfb-throttled.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(206)
                    .message("Partial Content")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .header("Content-Range", "bytes 0-65535/$fullApkSize")
                    .body(throttledBody(totalBytes = 64L * 1024L, delayPerChunkMs = 150L, chunkSize = 8192))
                    .build()
                url.startsWith("https://fast-mirror.test/") -> {
                    Thread.sleep(80)
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "application/vnd.android.package-archive")
                        .header("Content-Range", "bytes 0-262143/$fullApkSize")
                        .body(ByteArray(256 * 1024).toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                url.startsWith("https://ignores-range-200.test/") -> {
                    Thread.sleep(160)
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/vnd.android.package-archive")
                        .header("Content-Length", fullApkSize.toString())
                        .body(countedBody(fullApkSize, mirror200ReadBytes))
                        .build()
                }
                else -> error("unexpected $url")
            }
        }.build()

        val prober = UpdateMirrorProber(client)
        val candidates = listOf(
            UpdateDownloadCandidate("Low TTFB Throttled", "https://low-ttfb-throttled.test/$apkUrl", true),
            UpdateDownloadCandidate("Ignores Range 200", "https://ignores-range-200.test/$apkUrl", true),
            UpdateDownloadCandidate("Fast Mirror", "https://fast-mirror.test/$apkUrl", true),
        )
        val ranked = prober.rankCandidates(candidates, fullApkSize)
        assertEquals("Fast Mirror", ranked[0].label)
        assertEquals("Low TTFB Throttled", ranked.last().label)
        assertTrue(
            "200 OK probe must cap read near 256 KB, read ${mirror200ReadBytes.get()}",
            mirror200ReadBytes.get() <= 300L * 1024L,
        )
    }

    @Test fun downloaderFailsOverOnSlowDripMirrorToHealthyMirror() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            val isProbe = chain.request().header("Range")?.startsWith("bytes=0-") == true
            when {
                url.startsWith("https://drip-mirror.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (isProbe) 206 else 200)
                    .message("OK")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .body(
                        if (isProbe) validPayload.copyOfRange(0, 1).toResponseBody("application/octet-stream".toMediaType())
                        else throttledBody(
                            totalBytes = 100_000L,
                            delayPerChunkMs = 80L,
                            chunkSize = 64,
                            isCanceled = { chain.call().isCanceled() },
                        )
                    )
                    .build()
                url.startsWith("https://healthy-mirror.test/") -> {
                    if (isProbe) Thread.sleep(60)
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(if (isProbe) 206 else 200)
                        .message("OK")
                        .header("Content-Type", "application/vnd.android.package-archive")
                        .body((if (isProbe) validPayload.copyOfRange(0, 1) else validPayload)
                            .toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                else -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Down")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }.build()

        val cacheDir = tempFolder.newFolder("update-apks-drip")
        val downloader = UpdateDownloader(
            cacheDirProvider = { cacheDir },
            client = client,
            watchdog = DownloadWatchdogConfig(
                gracePeriodMs = 150L,
                minSpeedBytesPerSec = 50_000L,
                slowWindowMs = 250L,
                sampleIntervalMs = 50L,
            ),
        )
        val release = UpdateRelease(
            version = AppVersion.parse("2.2.0")!!,
            notes = "- Test",
            page = "https://github.com/macisi/hyper-bdfun/releases/tag/v2.2.0",
            apk = apkUrl,
            sha256 = validSha256,
            apkSize = validPayload.size.toLong(),
        )
        downloader.start(
            scope = this,
            release = release,
            mirrorPrefixes = listOf("https://drip-mirror.test/", "https://healthy-mirror.test/"),
            mode = UpdateDownloadMode.AUTO_ACCELERATE,
        )
        // 慢速通道应在秒级被看门狗切断；若看门狗失效，不要再次拖慢整个测试套件。
        withTimeout(8_000) {
            while (downloader.state.value !is UpdateDownloadState.ReadyToInstall &&
                downloader.state.value !is UpdateDownloadState.Failed
            ) {
                kotlinx.coroutines.delay(15)
            }
        }
        val finalState = downloader.state.value
        assertTrue("Expected ReadyToInstall, got $finalState", finalState is UpdateDownloadState.ReadyToInstall)
        val ready = finalState as UpdateDownloadState.ReadyToInstall
        assertEquals("加速节点 · healthy-mirror.test", ready.sourceLabel)
        assertTrue(ready.verifiedSha256)
    }

    @Test fun proberRejectsZeroByte200OkAndRanksHealthyMirrorFirst() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            when {
                url.startsWith("https://empty-cl0.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .header("Content-Length", "0")
                    .body(ByteArray(0).toResponseBody("application/octet-stream".toMediaType()))
                    .build()
                url.startsWith("https://empty-chunked.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .body(object : ResponseBody() {
                        override fun contentType() = "application/octet-stream".toMediaType()
                        override fun contentLength() = -1L
                        override fun source() = Buffer()
                    })
                    .build()
                url.startsWith("https://healthy-mirror.test/") -> {
                    Thread.sleep(60)
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "application/vnd.android.package-archive")
                        .header("Content-Range", "bytes 0-${validPayload.lastIndex}/${validPayload.size}")
                        .body(validPayload.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                else -> error("unexpected $url")
            }
        }.build()

        val prober = UpdateMirrorProber(client)
        val candidates = listOf(
            UpdateDownloadCandidate("Empty CL0", "https://empty-cl0.test/$apkUrl", true),
            UpdateDownloadCandidate("Empty Chunked", "https://empty-chunked.test/$apkUrl", true),
            UpdateDownloadCandidate("Healthy Mirror", "https://healthy-mirror.test/$apkUrl", true),
        )
        val ranked = prober.rankCandidates(candidates, validPayload.size.toLong())
        assertEquals("Healthy Mirror", ranked.first().label)
    }

    @Test fun proberRejectsMidStreamIoExceptionAfterPartialBytes() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            when {
                url.startsWith("https://reset-after-burst.test/") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(206)
                    .message("Partial Content")
                    .header("Content-Type", "application/vnd.android.package-archive")
                    .header("Content-Range", "bytes 0-${validPayload.lastIndex}/${validPayload.size}")
                    .body(object : ResponseBody() {
                        override fun contentType() = "application/octet-stream".toMediaType()
                        override fun contentLength() = validPayload.size.toLong()
                        override fun source(): okio.BufferedSource {
                            val initial = Buffer().apply { write(ByteArray(16 * 1024)) }
                            return object : okio.Source {
                                private var sent = false
                                override fun read(sink: Buffer, byteCount: Long): Long {
                                    if (!sent) { sent = true; return initial.read(sink, byteCount) }
                                    throw java.io.IOException("simulated TCP reset")
                                }
                                override fun timeout() = okio.Timeout.NONE
                                override fun close() = Unit
                            }.buffer()
                        }
                    })
                    .build()
                url.startsWith("https://slow-healthy.test/") -> {
                    Thread.sleep(40)
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "application/vnd.android.package-archive")
                        .header("Content-Range", "bytes 0-${validPayload.lastIndex}/${validPayload.size}")
                        .body(validPayload.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                else -> error("unexpected $url")
            }
        }.build()

        val prober = UpdateMirrorProber(client)
        val candidates = listOf(
            UpdateDownloadCandidate("Reset Mirror", "https://reset-after-burst.test/$apkUrl", true),
            UpdateDownloadCandidate("Slow Healthy", "https://slow-healthy.test/$apkUrl", true),
        )
        val ranked = prober.rankCandidates(candidates, validPayload.size.toLong())
        assertEquals("Slow Healthy", ranked.first().label)
    }

    @Test fun cancelKeepsStateIdleWithoutRevertingToDownloading() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("Content-Type", "application/vnd.android.package-archive")
                .body(throttledBody(totalBytes = 512L * 1024L, delayPerChunkMs = 15L, chunkSize = 1024))
                .build()
        }.build()

        val cacheDir = tempFolder.newFolder("update-apks-cancel")
        val downloader = UpdateDownloader({ cacheDir }, client)
        val release = UpdateRelease(
            version = AppVersion.parse("2.2.0")!!,
            notes = "- Test",
            page = "https://github.com/macisi/hyper-bdfun/releases/tag/v2.2.0",
            apk = apkUrl,
            sha256 = validSha256,
            apkSize = 512L * 1024L,
        )
        downloader.start(
            scope = this,
            release = release,
            mirrorPrefixes = emptyList(),
            mode = UpdateDownloadMode.DIRECT_GITHUB,
        )
        while (downloader.state.value !is UpdateDownloadState.Downloading) {
            kotlinx.coroutines.delay(10)
        }
        kotlinx.coroutines.delay(180)
        downloader.cancel()
        assertEquals(UpdateDownloadState.Idle, downloader.state.value)
        kotlinx.coroutines.delay(200)
        assertEquals(UpdateDownloadState.Idle, downloader.state.value)
    }

    private fun throttledBody(
        totalBytes: Long,
        delayPerChunkMs: Long,
        chunkSize: Int,
        isCanceled: () -> Boolean = { false },
    ): ResponseBody {
        val source = object : Source {
            private var remaining = totalBytes
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (remaining <= 0L) return -1L
                if (isCanceled()) throw IOException("canceled")
                Thread.sleep(delayPerChunkMs)
                if (isCanceled()) throw IOException("canceled")
                val toWrite = minOf(remaining, byteCount, chunkSize.toLong()).toInt()
                sink.write(ByteArray(toWrite))
                remaining -= toWrite
                return toWrite.toLong()
            }
            override fun timeout(): Timeout = Timeout.NONE
            override fun close() = Unit
        }
        return source.buffer().asResponseBody("application/octet-stream".toMediaType(), totalBytes)
    }

    private fun countedBody(totalBytes: Long, readCounter: AtomicLong): ResponseBody {
        val source = object : Source {
            private var remaining = totalBytes
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (remaining <= 0L) return -1L
                val toWrite = minOf(remaining, byteCount, 8192L).toInt()
                sink.write(ByteArray(toWrite))
                remaining -= toWrite
                readCounter.addAndGet(toWrite.toLong())
                return toWrite.toLong()
            }
            override fun timeout(): Timeout = Timeout.NONE
            override fun close() = Unit
        }
        return source.buffer().asResponseBody("application/octet-stream".toMediaType(), totalBytes)
    }
}
