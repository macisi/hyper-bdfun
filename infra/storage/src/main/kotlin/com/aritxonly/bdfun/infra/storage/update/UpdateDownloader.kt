package com.aritxonly.bdfun.infra.storage.update

import android.content.Context
import com.aritxonly.bdfun.core.domain.update.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 应用内多源更新下载器：
 * 1. 国内加速镜像并发探活测速，自动选择最快可用节点；
 * 2. 强制校验 ZIP 头、体积与 SHA-256，异常或断连自动切换下一线路；
 * 3. 完整 APK 落盘至 cacheDir/update-apks/，供系统安装器拉起安装。
 */
class UpdateDownloader internal constructor(
    private val cacheDirProvider: () -> File,
    private val client: OkHttpClient,
) {
    constructor(context: Context) : this(
        cacheDirProvider = { File(context.applicationContext.cacheDir, "update-apks") },
        client = defaultClient(),
    )

    private val prober = UpdateMirrorProber(client)
    private val mutable = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state = mutable.asStateFlow()
    private var activeJob: Job? = null

    fun start(
        scope: CoroutineScope,
        release: UpdateRelease,
        mirrorPrefixes: List<String> = UpdateMirrorPolicy.DEFAULT_MIRROR_PREFIXES,
        mode: UpdateDownloadMode = UpdateDownloadMode.AUTO_ACCELERATE,
    ) {
        val candidates = UpdateMirrorPolicy.buildDownloadCandidates(release.apk, mirrorPrefixes, mode)
        if (candidates.isEmpty()) {
            mutable.value = UpdateDownloadState.Failed("无效的官方安装包地址", canRetryDirect = false)
            return
        }
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            runDownloadPipeline(release, candidates, mode)
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        mutable.value = UpdateDownloadState.Idle
    }

    private suspend fun runDownloadPipeline(
        release: UpdateRelease,
        candidates: List<UpdateDownloadCandidate>,
        mode: UpdateDownloadMode,
    ) {
        val dir = cacheDirProvider().apply { mkdirs() }
        val fileName = safeApkFileName(release.version.name)
        val targetFile = File(dir, fileName)
        UpdateApkVerifier.cleanupStaleFiles(dir, keepFileName = fileName)

        val cached = UpdateApkVerifier.verify(targetFile, release.sha256, release.apkSize)
        if (cached is ApkVerificationResult.Valid) {
            mutable.value = UpdateDownloadState.ReadyToInstall(
                version = release.version.name,
                filePath = targetFile.absolutePath,
                sourceLabel = "本地已校验缓存",
                verifiedSha256 = cached.verifiedSha256,
            )
            return
        }
        targetFile.delete()

        val ordered = if (mode == UpdateDownloadMode.AUTO_ACCELERATE && candidates.size > 1) {
            mutable.value = UpdateDownloadState.Probing(candidates.size)
            prober.rankCandidates(candidates, release.apkSize)
        } else {
            candidates
        }

        var lastReason = "所有下载线路均不可用"
        for (candidate in ordered) {
            currentCoroutineContext().ensureActive()
            val partFile = File(dir, "$fileName.part").apply { delete() }
            try {
                downloadToFile(candidate, partFile, release.apkSize)
                mutable.value = UpdateDownloadState.Verifying(candidate.label)
                when (val check = UpdateApkVerifier.verify(partFile, release.sha256, release.apkSize)) {
                    is ApkVerificationResult.Valid -> {
                        targetFile.delete()
                        check(partFile.renameTo(targetFile)) { "保存安装包失败" }
                        mutable.value = UpdateDownloadState.ReadyToInstall(
                            version = release.version.name,
                            filePath = targetFile.absolutePath,
                            sourceLabel = candidate.label,
                            verifiedSha256 = check.verifiedSha256,
                        )
                        return
                    }
                    is ApkVerificationResult.Invalid -> {
                        partFile.delete()
                        lastReason = "${candidate.label}：${check.reason}"
                    }
                }
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (e: Exception) {
                partFile.delete()
                lastReason = "${candidate.label}：${e.message ?: "下载失败"}"
            }
        }
        mutable.value = UpdateDownloadState.Failed(
            message = "$lastReason，可尝试切换直连或浏览器下载",
            canRetryDirect = mode == UpdateDownloadMode.AUTO_ACCELERATE,
        )
    }

    private suspend fun downloadToFile(
        candidate: UpdateDownloadCandidate,
        dest: File,
        expectedSize: Long?,
    ) {
        val request = Request.Builder()
            .url(candidate.url)
            .header("User-Agent", "hyper-bdfun")
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            check(!contentType.startsWith("text/html") && !contentType.startsWith("text/plain")) {
                "镜像返回异常页面"
            }
            val body = requireNotNull(response.body) { "空响应体" }
            val total = body.contentLength().takeIf { it > 0L } ?: expectedSize
            var downloaded = 0L
            var lastEmitMs = 0L
            mutable.value = UpdateDownloadState.Downloading(candidate.label, 0L, total)
            body.byteStream().use { input ->
                dest.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 150L) {
                            lastEmitMs = now
                            mutable.value = UpdateDownloadState.Downloading(candidate.label, downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
            mutable.value = UpdateDownloadState.Downloading(candidate.label, downloaded, total)
        }
    }

    private fun safeApkFileName(version: String): String {
        val cleaned = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "hyper-bdfun-$cleaned.apk"
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
