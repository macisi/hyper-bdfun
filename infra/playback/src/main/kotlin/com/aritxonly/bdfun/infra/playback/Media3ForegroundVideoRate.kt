@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import android.os.SystemClock
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.IdentityHashMap

/** 只统计当前播放源的前台视频媒体读取。缓存命中、音频和初始化分片不会产生样本。 */
internal class Media3ForegroundVideoRate(
    resources: Map<String, Long>,
    private val clockMs: () -> Long = SystemClock::elapsedRealtime,
) : TransferListener {
    private val mediaStartsByPath = resources.entries.associate { Uri.parse(it.key).path to it.value }
    private val reads = IdentityHashMap<DataSource, Read>()
    private val recent = ArrayDeque<Sample>(2)
    private var currentRoute: String? = null
    private var networkIdentity: Any? = null
    private var foreground = false

    @Synchronized
    fun updateNetwork(identity: Any?, foreground: Boolean) {
        if (networkIdentity == identity && this.foreground == foreground) return
        networkIdentity = identity
        this.foreground = foreground
        reads.clear()
        currentRoute = null
        recent.clear()
    }

    @Synchronized
    fun recentRates(nowMs: Long): List<Long> = recent
        .filter { nowMs - it.completedAtMs in 0..10_000L }
        .map(Sample::bitrateBps)

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

    @Synchronized
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        if (!isNetwork || !foreground || networkIdentity == null) return
        val mediaStart = mediaStartsByPath[dataSpec.uri.path] ?: return
        if (dataSpec.position < mediaStart) return
        val route = (source.uri ?: dataSpec.uri).host ?: return
        if (currentRoute != route) {
            currentRoute = route
            recent.clear()
            reads.clear()
        }
        reads[source] = Read(route, clockMs())
    }

    @Synchronized
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) reads[source]?.let { it.bytes += bytesTransferred }
    }

    @Synchronized
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        if (!isNetwork) return
        val read = reads.remove(source) ?: return
        val now = clockMs()
        val elapsed = now - read.startedAtMs
        if (read.route != currentRoute || read.bytes < 64 * 1024 || elapsed < 150) return
        // 中途取消的分片或范围读取失败没有完整请求的吞吐样本。
        if (dataSpec.length > 0 && read.bytes < dataSpec.length) return
        if (recent.size == 2) recent.removeFirst()
        recent.addLast(Sample(now, read.bytes * 8_000 / elapsed))
    }

    private data class Read(val route: String, val startedAtMs: Long, var bytes: Long = 0L)
    private data class Sample(val completedAtMs: Long, val bitrateBps: Long)
}
