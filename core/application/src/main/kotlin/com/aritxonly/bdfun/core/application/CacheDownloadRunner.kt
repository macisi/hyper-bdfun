package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.cache.*
import com.aritxonly.bdfun.core.model.video.Quality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class CacheDownloadRunner(private val storage: VideoCacheStorage, private val transfer: VideoCacheTransfer,
    private val now: () -> Long) {
    suspend fun run(request: CacheDownloadRequest, current: () -> Boolean, cleanupAllowed: () -> Boolean,
        publish: suspend (CachedVideo) -> Unit, persist: suspend () -> Unit) {
        checkCurrent(current)
        var entry = request.initial.copy(transfer = request.initial.transfer.copy(status = CacheStatus.Downloading))
        publish(entry)
        val destination = request.destination
        var progress: CacheDownloadProgress? = null
        var committed = false
        try {
            val tracks = request.resolve()
            checkCurrent(current)
            val videoLength = transfer.contentLength(tracks.quality.videoUrl)
            checkCurrent(current)
            val audioLength = transfer.contentLength(tracks.audioUrl)
            val total = (videoLength.coerceAtLeast(0L) + audioLength.coerceAtLeast(0L)).takeIf { it > 0L } ?: 0L
            val activeProgress = CacheDownloadProgress(entry, total, now)
            progress = activeProgress
            downloadTrack(tracks.quality.videoUrl, tracks.quality.rawVideoUrl, destination.videoPart, false, activeProgress, current, publish, persist)
            checkCurrent(current)
            downloadTrack(tracks.audioUrl, tracks.rawAudioUrl, destination.audioPart, true, activeProgress, current, publish, persist)
            checkCurrent(current)
            committed = true
            storage.commit(destination.videoPart, destination.videoFile)
            storage.commit(destination.audioPart, destination.audioFile)
            entry = activeProgress.current
            val coverPath = transfer.cover(entry.cover, destination.coverFile)
            checkCurrent(current)
            val bytes = storage.size(destination.videoFile) + storage.size(destination.audioFile)
            entry = entry.copy(transfer = CacheTransferState(1f, bytes, bytes, CacheStatus.Completed),
                files = entry.files.copy(videoPath = destination.videoFile, audioPath = destination.audioFile, coverPath = coverPath))
            publish(entry); persist()
        } catch (cancel: CancellationException) {
            if (cleanupAllowed()) {
                storage.removePartial(destination)
                if (committed) storage.delete(request.initial.id)
            }
            throw cancel
        } catch (failure: Exception) {
            if (cleanupAllowed()) {
                storage.removePartial(destination)
                if (committed) storage.delete(request.initial.id)
            }
            if (!current()) return
            entry = progress?.current ?: entry
            entry = entry.copy(transfer = entry.transfer.copy(status = CacheStatus.Failed),
                error = failure.message ?: "下载失败")
            publish(entry); persist()
        }
    }
    private suspend fun downloadTrack(url: String, fallbackUrl: String, target: String, audio: Boolean, progress: CacheDownloadProgress,
        current: () -> Boolean, publish: suspend (CachedVideo) -> Unit, persist: suspend () -> Unit) {
        checkCurrent(current)
        val urls = listOf(url, fallbackUrl).filter { it.isNotBlank() }.distinct()
        var failure: AppError? = null
        for (candidate in urls) {
            checkCurrent(current)
            when (val result = transfer.download(candidate, target) { done ->
                checkCurrent(current)
                progress.update(done, audio)?.let { publish(it); if (progress.persist) persist() }
            }) {
                is Outcome.Success -> return
                is Outcome.Failure -> failure = result.error
            }
        }
        throw CacheTransferException(failure ?: AppError.Network("下载地址为空"))
    }
    private suspend fun checkCurrent(current: () -> Boolean) {
        currentCoroutineContext().ensureActive()
        if (!current()) throw CancellationException("已删除")
    }
}
internal data class CacheDownloadRequest(val initial: CachedVideo, val destination: CacheDestination,
    val resolve: suspend () -> CacheTracks)
internal data class CacheTracks(val quality: Quality, val audioUrl: String, val rawAudioUrl: String)
private class CacheTransferException(error: AppError) : Exception(when (error) {
    is AppError.Network -> error.message
    is AppError.Unknown -> error.message
    is AppError.Parsing -> error.message
    is AppError.RiskControl -> error.message
    AppError.LoginExpired -> "请先登录"
})
