@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackDashTrackResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

private const val MAX_INDEX_BYTES = 64 * 1024L
private const val MAX_METADATA_OFFSET = 1024 * 1024L

/** 对照起播档逐个校验真实索引。只读缓存或同一播放源的有限 Range，失败时保持现有档位。 */
internal suspend fun verifyAlignedDashRepresentations(
    dash: PlaybackDashSource,
    data: DataSource.Factory,
    eligibleIds: Set<Int>,
    log: ((String) -> Unit)? = null,
): Set<Int> {
    if (dash.audioOnly) return emptySet()
    val tracks = dash.videoTracks.filter { it.id in eligibleIds && it.resource != null }
    if (tracks.size !in 2..16 || tracks.distinctBy { it.id }.size != tracks.size) return emptySet()
    val anchor = tracks.firstOrNull { it.id == dash.videoQualityId } ?: return emptySet()
    val baseline = anchor.resource?.let { readDashSegmentIndex(data, it, anchor.id, log) } ?: return emptySet()
    val verified = linkedSetOf(anchor.id)
    for (track in tracks) {
        if (track.id == anchor.id) continue
        val candidate = track.resource?.let { readDashSegmentIndex(data, it, track.id, log) } ?: continue
        if (baseline.hasSameBoundaries(candidate)) verified += track.id
        else log?.invoke("abr index id=${track.id} result=boundaries-differ")
    }
    return if (verified.size >= 2) verified else emptySet()
}

private suspend fun readDashSegmentIndex(
    factory: DataSource.Factory,
    resource: PlaybackDashTrackResource,
    id: Int,
    log: ((String) -> Unit)?,
): DashSegmentIndex? {
    val start = resource.indexStart
    val end = resource.indexEndInclusive
    if (start < 0 || end !in start until MAX_METADATA_OFFSET ||
        resource.firstPossibleMediaByte !in (end + 1)..MAX_METADATA_OFFSET
    ) return null
    val length = end - start + 1
    if (length > MAX_INDEX_BYTES) return null
    return try {
        runInterruptible(Dispatchers.IO) {
            val uri = Uri.parse(resource.url)
            if ((uri.scheme != "https" && uri.scheme != "http") || uri.host.isNullOrBlank()) return@runInterruptible null
            val spec = DataSpec.Builder().setUri(uri).setPosition(start).setLength(length).build()
            factory.readExactIndexRange(spec)?.let { bytes ->
                parseDashSegmentIndex(bytes, resource) { sap ->
                    log?.invoke("abr index id=$id result=sap-unverified bits=${sap.toUInt().toString(16)}")
                }
            }.also { result ->
                log?.invoke("abr index id=$id result=${if (result == null) "unverified" else "parsed"}")
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        log?.invoke("abr index id=$id result=range-read-failed")
        null
    }
}

private fun DataSource.Factory.readExactIndexRange(spec: DataSpec): ByteArray? {
    val source = createDataSource()
    try {
        val resolvedLength = source.open(spec)
        if (resolvedLength != C.LENGTH_UNSET.toLong() && resolvedLength != spec.length) return null
        val bytes = ByteArray(spec.length.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val read = source.read(bytes, offset, bytes.size - offset)
            if (read <= 0 || read > bytes.size - offset) return null
            offset += read
        }
        return bytes
    } finally {
        source.close()
    }
}
