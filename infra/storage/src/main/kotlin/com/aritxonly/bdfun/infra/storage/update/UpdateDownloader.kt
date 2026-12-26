package com.aritxonly.bdfun.infra.storage.update

import android.content.Context
import com.aritxonly.bdfun.core.domain.update.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal data class DownloadWatchdogConfig(
    val gracePeriodMs: Long = 5_000L,
    val minSpeedBytesPerSec: Long = 64L * 1024L,
    val slowWindowMs: Long = 6_000L,
    val sampleIntervalMs: Long = 1_000L,
)

/**
 * 应用内多源更新下载器：
 * 1. 国内加速镜像并发测速，基于真实吞吐优选节点；
 * 2. 下载过程中持续监控滑动速度与卡顿，低速/卡死自动切换下一节点；
 * 3. 强制校验 ZIP 头、体积与 SHA-256，完整 APK 落盘供系统安装器拉起安装。
 */
class UpdateDownloader internal constructor(
    private val cacheDirProvider: () -> File,
    private val client: OkHttpClient,
    private val watchdog: DownloadWatchdogConfig = DownloadWatchdogConfig(),
) {
    constructor(context: Context) : this(
        cacheDirProvider = { File(context.applicationContext.cacheDir, "update-apks") },
        client = defaultClient(),
    )

    constructor(context: Context, client: OkHttpClient) : this(
        cacheDirProvider = { File(context.applicationContext.cacheDir, "update-apks") },
        client = client,
    )

    private val prober = UpdateMirrorProber(client)
    private val mutable = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state = mutable.asStateFlow()
    private val stateLock = Any()
    private var activeGeneration = 0L
    private var activeJob: Job? = null

    fun start(
        scope: CoroutineScope,
        release: UpdateRelease,
        mirrorPrefixes: List<String> = UpdateMirrorPolicy.DEFAULT_MIRROR_PREFIXES,
        mode: UpdateDownloadMode = UpdateDownloadMode.AUTO_ACCELERATE,
    ) {
        val candidates = UpdateMirrorPolicy.buildDownloadCandidates(release.apk, mirrorPrefixes, mode)
        if (candidates.isEmpty()) {
            synchronized(stateLock) {
                activeGeneration++
                activeJob?.cancel()
                activeJob = null
                mutable.value = UpdateDownloadState.Failed("无效的官方安装包地址", canRetryDirect = false)
            }
            return
        }
        synchronized(stateLock) {
            activeJob?.cancel()
            val generation = ++activeGeneration
            activeJob = scope.launch(Dispatchers.IO) {
                runDownloadPipeline(generation, release, candidates, mode)
            }
        }
    }

    fun cancel() {
        val jobToCancel: Job?
        synchronized(stateLock) {
            activeGeneration++
            jobToCancel = activeJob
            activeJob = null
            mutable.value = UpdateDownloadState.Idle
        }
        jobToCancel?.cancel()
    }

    private fun emitForGeneration(generation: Long, newState: UpdateDownloadState) {
        synchronized(stateLock) {
            if (generation == activeGeneration) {
                mutable.value = newState
            }
        }
    }

    private suspend fun runDownloadPipeline(
        generation: Long,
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
            emitReadyToInstall(generation, release, targetFile, "本地已校验缓存", cached.verifiedSha256)
            return
        }
        targetFile.delete()

        val ordered = if (mode == UpdateDownloadMode.AUTO_ACCELERATE && candidates.size > 1) {
            emitForGeneration(generation, UpdateDownloadState.Probing(candidates.size))
            prober.rankCandidates(candidates, release.apkSize)
        } else {
            candidates
        }

        var lastReason = "所有下载线路均不可用"
        for (candidate in ordered) {
            currentCoroutineContext().ensureActive()
            val partFile = File(dir, "$fileName.$generation.part").apply { delete() }
            try {
                downloadToFile(generation, candidate, partFile, release.apkSize)
                emitForGeneration(generation, UpdateDownloadState.Verifying(candidate.label))
                when (val check = UpdateApkVerifier.verify(partFile, release.sha256, release.apkSize)) {
                    is ApkVerificationResult.Valid -> {
                        targetFile.delete()
                        check(partFile.renameTo(targetFile)) { "保存安装包失败" }
                        emitReadyToInstall(generation, release, targetFile, candidate.label, check.verifiedSha256)
                        return
                    }
                    is ApkVerificationResult.Invalid -> {
                        partFile.delete()
                        lastReason = "${candidate.label}：${check.reason}"
                    }
                }
            } catch (e: CancellationException) {
                partFile.delete()
                emitForGeneration(generation, UpdateDownloadState.Idle)
                throw e
            } catch (e: Exception) {
                partFile.delete()
                lastReason = "${candidate.label}：${e.message ?: "下载失败"}"
            }
        }
        emitForGeneration(
            generation,
            UpdateDownloadState.Failed(
                message = "$lastReason，可尝试切换直连或浏览器下载",
                canRetryDirect = mode == UpdateDownloadMode.AUTO_ACCELERATE,
            ),
        )
    }

    private fun emitReadyToInstall(
        generation: Long,
        release: UpdateRelease,
        file: File,
        sourceLabel: String,
        verifiedSha256: Boolean,
    ) {
        emitForGeneration(
            generation,
            UpdateDownloadState.ReadyToInstall(
                version = release.version.name,
                filePath = file.absolutePath,
                sourceLabel = sourceLabel,
                verifiedSha256 = verifiedSha256,
            ),
        )
    }

    private suspend fun downloadToFile(
        generation: Long,
        candidate: UpdateDownloadCandidate,
        dest: File,
        expectedSize: Long?,
    ) = coroutineScope {
        val request = Request.Builder()
            .url(candidate.url)
            .header("User-Agent", "hyper-bdfun")
            .build()
        val call = client.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                check(!contentType.startsWith("text/html") && !contentType.startsWith("text/plain")) {
                    "镜像返回异常页面"
                }
                val body = requireNotNull(response.body) { "空响应体" }
                val total = body.contentLength().takeIf { it > 0L } ?: expectedSize
                val downloadedAtomic = AtomicLong(0L)
                val speedAtomic = AtomicLong(0L)
                val abortReason = AtomicReference<String?>(null)
                val startedAt = System.currentTimeMillis()
                val watchdogJob = launchSpeedWatchdog(call, startedAt, downloadedAtomic, speedAtomic, abortReason)
                emitForGeneration(generation, UpdateDownloadState.Downloading(candidate.label, 0L, total, 0L))
                try {
                    streamBodyToFile(
                        generation, body.byteStream(), dest, candidate.label,
                        total, startedAt, downloadedAtomic, speedAtomic,
                    )
                } catch (e: IOException) {
                    abortReason.get()?.let { throw IOException(it, e) }
                    throw e
                } finally {
                    watchdogJob.cancel()
                }
                abortReason.get()?.let { throw IOException(it) }
                emitForGeneration(
                    generation,
                    UpdateDownloadState.Downloading(
                        candidate.label,
                        downloadedAtomic.get(),
                        total,
                        speedAtomic.get(),
                    ),
                )
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    private suspend fun streamBodyToFile(
        generation: Long,
        input: java.io.InputStream,
        dest: File,
        sourceLabel: String,
        total: Long?,
        startedAt: Long,
        downloadedAtomic: AtomicLong,
        speedAtomic: AtomicLong,
    ) {
        var lastEmitMs = 0L
        input.use { stream ->
            dest.outputStream().buffered().use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read == -1) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    val downloaded = downloadedAtomic.addAndGet(read.toLong())
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 150L) {
                        lastEmitMs = now
                        val elapsed = (now - startedAt).coerceAtLeast(1L)
                        val speed = speedAtomic.get().takeIf { it > 0L } ?: ((downloaded * 1_000L) / elapsed)
                        emitForGeneration(
                            generation,
                            UpdateDownloadState.Downloading(sourceLabel, downloaded, total, speed),
                        )
                    }
                }
                output.flush()
            }
        }
    }

    private fun CoroutineScope.launchSpeedWatchdog(
        call: Call,
        startedAt: Long,
        downloadedAtomic: AtomicLong,
        speedAtomic: AtomicLong,
        abortReason: AtomicReference<String?>,
    ): Job = launch(Dispatchers.IO) {
        val windowMs = (watchdog.sampleIntervalMs * 2L).coerceIn(100L, 3_000L)
        val samples = ArrayDeque<Pair<Long, Long>>().apply { addLast(startedAt to 0L) }
        var slowDurationMs = 0L
        while (isActive) {
            delay(watchdog.sampleIntervalMs)
            val now = System.currentTimeMillis()
            val totalNow = downloadedAtomic.get()
            samples.addLast(now to totalNow)
            while (samples.size > 2 && now - samples.first().first > windowMs) {
                samples.removeFirst()
            }
            val oldest = samples.first()
            val spanMs = (now - oldest.first).coerceAtLeast(1L)
            val rollingSpeed = ((totalNow - oldest.second).coerceAtLeast(0L) * 1_000L) / spanMs
            speedAtomic.set(rollingSpeed)
            if (now - startedAt < watchdog.gracePeriodMs) continue
            if (rollingSpeed < watchdog.minSpeedBytesPerSec) {
                slowDurationMs += watchdog.sampleIntervalMs
                if (slowDurationMs >= watchdog.slowWindowMs) {
                    val reason = if (rollingSpeed == 0L) "连接卡顿超时，自动切换下一节点" else "下载速度过慢，自动切换下一节点"
                    abortReason.compareAndSet(null, reason)
                    call.cancel()
                    break
                }
            } else {
                slowDurationMs = 0L
            }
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
