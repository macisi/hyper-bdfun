package com.aritxonly.bdfun.infra.playback

import com.aritxonly.bdfun.core.application.PlaybackDashTrackResource
import java.nio.ByteBuffer

private const val BOX_TYPE_SIDX = 0x73696478
private const val INDEPENDENT_SAP_AT_BOUNDARY = 0x90000000.toInt()
private const val REFERENCE_BYTES = 12

internal class DashSegmentIndex(private val timescale: Long, private val boundaries: LongArray) {
    fun hasSameBoundaries(other: DashSegmentIndex): Boolean {
        if (boundaries.size != other.boundaries.size) return false
        val common = gcd(timescale, other.timescale)
        val leftFactor = timescale / common
        val rightFactor = other.timescale / common
        // 用约分后的整除关系判断精确相等，避免时间戳相乘溢出或微秒舍入掩盖边界差异。
        return boundaries.indices.all { index ->
            val left = boundaries[index]
            val right = other.boundaries[index]
            left % leftFactor == 0L && right % rightFactor == 0L && left / leftFactor == right / rightFactor
        }
    }
}

internal fun parseDashSegmentIndex(
    bytes: ByteArray,
    resource: PlaybackDashTrackResource,
    onInvalidSap: ((Int) -> Unit)? = null,
): DashSegmentIndex? {
    val box = findDashSegmentIndexBox(bytes) ?: return null
    val data = ByteBuffer.wrap(bytes, box.payloadStart, box.end - box.payloadStart)
    if (data.remaining() < 24) return null
    val version = when (data.int) {
        0 -> 0
        1 shl 24 -> 1
        else -> return null
    }
    data.int // reference_ID
    val timescale = data.readUnsignedInt().takeIf { it > 0L } ?: return null
    if (version == 1 && data.remaining() < 20) return null
    val earliestTime = if (version == 0) data.readUnsignedInt() else data.long
    val firstOffset = if (version == 0) data.readUnsignedInt() else data.long
    if (earliestTime < 0L || firstOffset < 0L || data.short.toInt() != 0) return null
    val count = data.short.toInt() and 0xFFFF
    if (count == 0 || data.remaining() != count * REFERENCE_BYTES) return null
    val afterSidx = addWithoutOverflow(resource.indexStart, box.end.toLong()) ?: return null
    var bytePosition = addWithoutOverflow(afterSidx, firstOffset) ?: return null
    if (bytePosition < resource.firstPossibleMediaByte) return null
    val boundaries = LongArray(count + 1)
    boundaries[0] = earliestTime
    for (index in 1..count) {
        val size = data.int
        val duration = data.readUnsignedInt()
        // 最高位为 1 表示嵌套索引。仅接受直接媒体引用及每段起点的零偏移 Type 1 SAP。
        val sap = data.int
        if (size <= 0 || duration <= 0L) return null
        if (sap != INDEPENDENT_SAP_AT_BOUNDARY) {
            onInvalidSap?.invoke(sap)
            return null
        }
        bytePosition = addWithoutOverflow(bytePosition, size.toLong()) ?: return null
        boundaries[index] = addWithoutOverflow(boundaries[index - 1], duration) ?: return null
    }
    return DashSegmentIndex(timescale, boundaries)
}

private data class DashSegmentIndexBox(val payloadStart: Int, val end: Int)

private fun findDashSegmentIndexBox(bytes: ByteArray): DashSegmentIndexBox? {
    val data = ByteBuffer.wrap(bytes)
    var found: DashSegmentIndexBox? = null
    while (data.hasRemaining()) {
        if (data.remaining() < 8) return null
        val start = data.position()
        val declaredSize = data.readUnsignedInt()
        val type = data.int
        val size = if (declaredSize == 1L) {
            if (data.remaining() < 8) return null
            data.long
        } else declaredSize
        if (size < data.position() - start || size > bytes.size - start) return null
        val end = start + size.toInt()
        if (type == BOX_TYPE_SIDX) {
            if (found != null) return null
            found = DashSegmentIndexBox(data.position(), end)
        }
        data.position(end)
    }
    return found
}

private fun ByteBuffer.readUnsignedInt(): Long = int.toLong() and 0xFFFFFFFFL

private fun addWithoutOverflow(left: Long, right: Long): Long? =
    if (left < 0L || right < 0L || left > Long.MAX_VALUE - right) null else left + right

private tailrec fun gcd(left: Long, right: Long): Long = if (right == 0L) left else gcd(right, left % right)
