package com.aritxonly.bdfun.cast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.aritxonly.bdfun.LocalVideoActivity
import com.aritxonly.bdfun.R

/** 本地视频投屏期间的轻量前台保活服务，防止切后台后系统冻结本地 HTTP 推流。 */
class LocalCastForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                sendBroadcast(Intent(ACTION_CAST_STOPPED).setPackage(packageName))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            else -> {
                ensureChannel()
                val device = intent?.getStringExtra(EXTRA_DEVICE_NAME).orEmpty().ifBlank { "投屏设备" }
                val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "本地视频" }
                startForeground(NOTIFICATION_ID, buildNotification(device, title))
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "本地视频投屏", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun buildNotification(deviceName: String, title: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, LocalVideoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, LocalCastForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("正在投屏至 $deviceName")
            .setContentText("$title · 点击返回")
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "退出投屏", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.aritxonly.bdfun.cast.ACTION_START"
        const val ACTION_STOP = "com.aritxonly.bdfun.cast.ACTION_STOP"
        const val ACTION_CAST_STOPPED = "com.aritxonly.bdfun.cast.ACTION_CAST_STOPPED"
        private const val EXTRA_DEVICE_NAME = "device_name"
        private const val EXTRA_TITLE = "title"
        private const val CHANNEL_ID = "local_cast_keepalive"
        private const val NOTIFICATION_ID = 4207

        fun start(context: Context, deviceName: String, title: String) {
            try {
                val intent = Intent(context, LocalCastForegroundService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_DEVICE_NAME, deviceName)
                    .putExtra(EXTRA_TITLE, title)
                context.startForegroundService(intent)
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, LocalCastForegroundService::class.java))
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        }
    }
}
