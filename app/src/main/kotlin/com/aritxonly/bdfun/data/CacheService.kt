package com.aritxonly.bdfun.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.model.cache.CacheStatus
import com.aritxonly.bdfun.core.model.cache.CachedVideo
import com.aritxonly.bdfun.CacheActivity
import com.aritxonly.bdfun.infra.playback.HyperLiveUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class CacheNotice(val text: String, val percent: Int)

private data class CacheProgressSnapshot(
    val notice: CacheNotice,
    val activeCount: Int,
    val totalCount: Int,
)

internal fun cacheNotice(items: List<CachedVideo>): CacheNotice? {
    var count = 0
    var sum = 0.0
    var title = ""
    for (item in items) {
        if (item.status != CacheStatus.Queued && item.status != CacheStatus.Downloading) continue
        count++
        sum += item.progress
        title = item.title
    }
    if (count == 0) return null
    val raw = if (count == 1) (sum.toFloat() * 100).toInt() else (sum / count * 100).toInt()
    val percent = raw.coerceIn(0, 100)
    val label = if (count == 1) title.take(18) else "$count 个视频"
    return CacheNotice("$label · $percent%", percent)
}

/** 缓存下载的前台服务：只负责保活 + 通知进度，下载队列由进程容器持有。 */
class CacheService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        AppGraph.ensure(applicationContext)
        createChannel()
        val queue = AppGraph.videoCache
        val initialNotice = cacheNotice(queue.items) ?: CacheNotice("准备中", 0)
        val initial = CacheProgressSnapshot(
            notice = initialNotice,
            activeCount = countActive(queue.items).coerceAtLeast(1),
            totalCount = queue.items.size.coerceAtLeast(1),
        )
        val notification = buildNotification(initial)
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        }
        scope.launch {
            var shown = initial
            val manager = getSystemService(NotificationManager::class.java)
            // StateFlow 合并高频字节进度。队列静止时挂起，整数进度与活跃任务数不变时不重建通知。
            queue.state.collect { items ->
                val notice = cacheNotice(items)
                if (notice == null) {
                    stopSelf()
                } else {
                    val next = CacheProgressSnapshot(
                        notice = notice,
                        activeCount = countActive(items).coerceAtLeast(1),
                        totalCount = items.size.coerceAtLeast(1),
                    )
                    if (next != shown && manager != null) {
                        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(next)) }
                            .onSuccess { shown = next }
                    }
                }
                delay(1000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AppGraph.videoCache.hasActive()) stopSelf()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        super.onDestroy()
    }

    private fun countActive(items: List<CachedVideo>): Int =
        items.count { it.status == CacheStatus.Queued || it.status == CacheStatus.Downloading }

    private fun buildNotification(snapshot: CacheProgressSnapshot): android.app.Notification {
        val intent = Intent(this, CacheActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val spec = HyperLiveUpdates.buildCacheLiveUpdateSpec(
            channelId = CHANNEL_ID,
            notificationId = NOTIFICATION_ID,
            summaryText = snapshot.notice.text,
            percent = snapshot.notice.percent,
            activeCount = snapshot.activeCount,
            totalTasks = snapshot.totalCount,
            smallIconRes = android.R.drawable.stat_sys_download,
            contentIntent = pending,
        )
        return HyperLiveUpdates.buildNotification(this, spec)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "视频缓存",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "显示视频缓存下载进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "video_cache"
        private const val NOTIFICATION_ID = 4301

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, CacheService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, CacheService::class.java)) }
        }
    }
}
