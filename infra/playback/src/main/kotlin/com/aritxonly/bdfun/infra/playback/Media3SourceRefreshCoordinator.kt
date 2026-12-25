@file:OptIn(UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.application.isExpiredAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val PLAYBACK_REFRESH_COOLDOWN_MS = 30_000L

internal fun isExpiredMediaHttpError(error: Throwable?): Boolean {
    var cursor = error
    repeat(8) {
        if (cursor == null) return false
        if (cursor is HttpDataSource.InvalidResponseCodeException &&
            (cursor.responseCode == 403 || cursor.responseCode == 410)
        ) {
            return true
        }
        cursor = cursor.cause
    }
    return false
}

internal interface Media3RefreshHost {
    fun currentPositionMs(): Long
    fun currentAutoPlay(): Boolean
    fun currentSpeed(): Float
    fun isRevisionCurrent(revision: Long): Boolean
    fun commitRefreshedSource(source: PlaybackSource)
}

/** Single-flight coordination for refreshing expired Bilibili play URLs without clobbering newer episodes or qualities. */
internal class Media3SourceRefreshCoordinator(
    private val scope: CoroutineScope,
    private val host: Media3RefreshHost,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private var refresher: PlaybackSourceRefresher? = null
    private var boundRevision: Long = -1L
    private var activeJob: Job? = null
    private var activeRevision: Long = -1L
    private var failedForRevision: Long = -1L
    private var lastRefreshRevision: Long = -1L
    private var lastRefreshAtMs: Long = 0L
    private var pendingPositionMs: Long? = null
    private var pendingAutoPlay: Boolean? = null

    fun bind(revision: Long, refresher: PlaybackSourceRefresher?) {
        activeJob?.cancel()
        activeJob = null
        activeRevision = -1L
        boundRevision = revision
        this.refresher = refresher
        failedForRevision = -1L
        pendingPositionMs = null
        pendingAutoPlay = null
    }

    fun updateRefresher(revision: Long, refresher: PlaybackSourceRefresher?) {
        boundRevision = revision
        this.refresher = refresher
        if (failedForRevision == revision) failedForRevision = -1L
    }

    fun updatePendingAutoPlay(revision: Long, autoPlay: Boolean) {
        if (activeJob?.isActive == true && activeRevision == revision) {
            pendingAutoPlay = autoPlay
        }
    }

    fun shouldRefreshOnError(source: PlaybackSource?, error: Throwable?): Boolean =
        source != null && (isExpiredMediaHttpError(error) || source.isExpiredAt(clockMs() / 1000L))

    fun tryRefresh(
        revision: Long,
        source: PlaybackSource?,
        force: Boolean,
        requestedPositionMs: Long? = null,
        requestedAutoPlay: Boolean? = null,
        onFallback: () -> Unit,
    ): Boolean {
        val activeRefresher = refresher ?: return false
        if (source == null || revision != boundRevision || failedForRevision == revision) return false
        val nowMs = clockMs()
        if (!force && !source.isExpiredAt(nowMs / 1000L)) return false
        if (force && lastRefreshRevision == revision && (nowMs - lastRefreshAtMs) < PLAYBACK_REFRESH_COOLDOWN_MS) {
            return false
        }
        if (activeJob?.isActive == true && activeRevision == revision) {
            if (requestedPositionMs != null) pendingPositionMs = requestedPositionMs
            if (requestedAutoPlay != null) pendingAutoPlay = requestedAutoPlay
            return true
        }
        pendingPositionMs = requestedPositionMs
        pendingAutoPlay = requestedAutoPlay
        activeRevision = revision
        lastRefreshRevision = revision
        lastRefreshAtMs = nowMs
        activeJob = scope.launch {
            val refreshed = try {
                activeRefresher.refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (!host.isRevisionCurrent(revision)) return@launch
            activeJob = null
            activeRevision = -1L
            val targetPos = (pendingPositionMs ?: host.currentPositionMs()).coerceAtLeast(0L)
            val targetAutoPlay = pendingAutoPlay ?: host.currentAutoPlay()
            pendingPositionMs = null
            pendingAutoPlay = null
            if (refreshed == null) {
                failedForRevision = revision
                onFallback()
                return@launch
            }
            refreshed.onCommitted()
            host.commitRefreshedSource(
                refreshed.source.copy(
                    resumePositionMs = targetPos,
                    autoPlay = targetAutoPlay,
                    speed = host.currentSpeed(),
                ),
            )
        }
        return true
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        activeRevision = -1L
        pendingPositionMs = null
        pendingAutoPlay = null
    }
}
