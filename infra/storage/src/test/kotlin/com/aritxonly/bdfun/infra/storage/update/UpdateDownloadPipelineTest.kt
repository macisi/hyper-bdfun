package com.aritxonly.bdfun.infra.storage.update

import com.aritxonly.bdfun.core.domain.update.*
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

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
            val isProbe = chain.request().header("Range") == "bytes=0-0"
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
        // Wait for launched child coroutine to finish by joining via small polling inside runBlocking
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
}
