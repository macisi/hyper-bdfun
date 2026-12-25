package com.aritxonly.bdfun.core.domain

import java.util.concurrent.atomic.AtomicLong

/** 视频 SurfaceView 合成器级掉帧快照（API 37.2 `SurfaceControl.JankData` 聚合）。 */
data class SurfaceJankSnapshot(
    val totalFrames: Long = 0L,
    val appJankFrames: Long = 0L,
    val composerJankFrames: Long = 0L,
    val otherJankFrames: Long = 0L,
) {
    val totalJankFrames: Long
        get() = appJankFrames + composerJankFrames + otherJankFrames

    val hasSamples: Boolean
        get() = totalFrames > 0L
}

/** 线程安全的视频表面掉帧计数累加器。 */
class SurfaceJankTracker {
    private val total = AtomicLong(0L)
    private val appJank = AtomicLong(0L)
    private val composerJank = AtomicLong(0L)
    private val otherJank = AtomicLong(0L)

    fun recordBatch(
        totalFrames: Int,
        appJankFrames: Int,
        composerJankFrames: Int,
        otherJankFrames: Int,
    ) {
        if (totalFrames > 0) total.addAndGet(totalFrames.toLong())
        if (appJankFrames > 0) appJank.addAndGet(appJankFrames.toLong())
        if (composerJankFrames > 0) composerJank.addAndGet(composerJankFrames.toLong())
        if (otherJankFrames > 0) otherJank.addAndGet(otherJankFrames.toLong())
    }

    fun snapshot(): SurfaceJankSnapshot = SurfaceJankSnapshot(
        totalFrames = total.get(),
        appJankFrames = appJank.get(),
        composerJankFrames = composerJank.get(),
        otherJankFrames = otherJank.get(),
    )

    fun reset() {
        total.set(0L)
        appJank.set(0L)
        composerJank.set(0L)
        otherJank.set(0L)
    }
}
