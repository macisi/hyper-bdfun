package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat

enum class HyperLiveUpdateKind {
    VIDEO_CACHE_PROGRESS,
    FOLLOWED_UP_LIVE,
    EPISODE_AUDIO_CAPSULE,
}

data class HyperLiveSegment(
    val id: Int,
    val length: Int,
    val color: Int,
)

data class HyperLivePoint(
    val id: Int,
    val position: Int,
    val color: Int,
)

data class HyperLiveStyleSpec(
    val indeterminate: Boolean = false,
    val segments: List<HyperLiveSegment> = emptyList(),
    val points: List<HyperLivePoint> = emptyList(),
    val category: String = Notification.CATEGORY_PROGRESS,
    val accentColor: Int = Color.parseColor("#FB7299"),
)

data class HyperLiveUpdateSpec(
    val kind: HyperLiveUpdateKind,
    val channelId: String,
    val notificationId: Int,
    val title: String,
    val content: String,
    val shortCriticalText: String? = null,
    val smallIconRes: Int,
    val contentIntent: PendingIntent? = null,
    val ongoing: Boolean = true,
    val progressPercent: Int? = null,
    val styleSpec: HyperLiveStyleSpec = HyperLiveStyleSpec(),
    val islandBadge: String? = null,
)

interface LiveUpdatePlatformAdapter {
    fun buildPromotedNotification(context: Context, spec: HyperLiveUpdateSpec): Notification
}

/**
 * Android 17 / API 36+ `Notification.ProgressStyle` 与 `setRequestPromotedOngoing` 隔离适配。
 * 放在独立对象中避免 Robolectric SDK 33 预校验触发 `NoSuchMethodError`。
 */
private object Api36LiveUpdateAdapter : LiveUpdatePlatformAdapter {
    override fun buildPromotedNotification(context: Context, spec: HyperLiveUpdateSpec): Notification {
        val builder = Notification.Builder(context, spec.channelId)
            .setSmallIcon(spec.smallIconRes)
            .setContentTitle(spec.title)
            .setContentText(spec.content)
            .setOngoing(spec.ongoing)
            .setOnlyAlertOnce(true)
            .setCategory(spec.styleSpec.category)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (spec.ongoing) {
            builder.setRequestPromotedOngoing(true)
        }
        spec.contentIntent?.let(builder::setContentIntent)
        spec.shortCriticalText?.takeIf { it.isNotBlank() }?.let { builder.setShortCriticalText(it) }
        val hasProgress = spec.progressPercent != null || spec.styleSpec.indeterminate || spec.styleSpec.segments.isNotEmpty()
        if (hasProgress) {
            val style = Notification.ProgressStyle()
                .setStyledByProgress(true)
                .setProgressIndeterminate(spec.styleSpec.indeterminate)
            spec.progressPercent?.let { style.setProgress(it.coerceIn(0, 100)) }
            for (segment in spec.styleSpec.segments) {
                style.addProgressSegment(
                    Notification.ProgressStyle.Segment(segment.length.coerceAtLeast(1))
                        .setId(segment.id)
                        .setColor(segment.color),
                )
            }
            for (point in spec.styleSpec.points) {
                style.addProgressPoint(
                    Notification.ProgressStyle.Point(point.position.coerceIn(0, 100))
                        .setId(point.id)
                        .setColor(point.color),
                )
            }
            builder.setStyle(style)
        }
        val extras = Bundle().apply {
            if (spec.ongoing) {
                putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
            }
            xiaomiFocusIslandExtras(
                title = spec.title,
                content = spec.content,
                badgeText = spec.islandBadge ?: spec.shortCriticalText,
                progressPercent = spec.progressPercent,
            )?.let(::putAll)
        }
        if (!extras.isEmpty) {
            builder.addExtras(extras)
        }
        return builder.build()
    }
}

object HyperLiveUpdates {
    fun canPostPromotedNotifications(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        if (sdkInt < 36) return false
        return runCatching {
            context.getSystemService(NotificationManager::class.java)?.canPostPromotedNotifications() == true
        }.getOrDefault(false)
    }

    fun buildNotification(
        context: Context,
        spec: HyperLiveUpdateSpec,
        sdkInt: Int = Build.VERSION.SDK_INT,
        adapter: LiveUpdatePlatformAdapter? = null,
    ): Notification {
        if (sdkInt >= 36) {
            val activeAdapter = adapter ?: Api36LiveUpdateAdapter
            return activeAdapter.buildPromotedNotification(context, spec)
        }
        val compat = NotificationCompat.Builder(context, spec.channelId)
            .setSmallIcon(spec.smallIconRes)
            .setContentTitle(spec.title)
            .setContentText(spec.content)
            .setOngoing(spec.ongoing)
            .setOnlyAlertOnce(true)
            .setCategory(spec.styleSpec.category)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        spec.contentIntent?.let(compat::setContentIntent)
        if (spec.progressPercent != null || spec.styleSpec.indeterminate) {
            compat.setProgress(100, (spec.progressPercent ?: 0).coerceIn(0, 100), spec.styleSpec.indeterminate)
        }
        val extras = Bundle()
        xiaomiFocusIslandExtras(
            title = spec.title,
            content = spec.content,
            badgeText = spec.islandBadge ?: spec.shortCriticalText,
            progressPercent = spec.progressPercent,
        )?.let(extras::putAll)
        if (!extras.isEmpty) {
            compat.addExtras(extras)
        }
        return compat.build()
    }

    fun buildNormalizedSegments(
        count: Int,
        activeIndex: Int,
        activeColor: Int,
        upcomingColor: Int,
        completedColor: Int = activeColor,
    ): List<HyperLiveSegment> {
        val capped = count.coerceIn(1, 10)
        val clampedActive = activeIndex.coerceIn(0, capped - 1)
        val base = 100 / capped
        val rem = 100 % capped
        return List(capped) { idx ->
            val len = base + if (idx < rem) 1 else 0
            val color = when {
                idx < clampedActive -> completedColor
                idx == clampedActive -> activeColor
                else -> upcomingColor
            }
            HyperLiveSegment(id = idx + 1, length = len, color = color)
        }
    }

    fun buildCacheLiveUpdateSpec(
        channelId: String,
        notificationId: Int,
        summaryText: String,
        percent: Int,
        activeCount: Int,
        totalTasks: Int,
        smallIconRes: Int,
        contentIntent: PendingIntent? = null,
    ): HyperLiveUpdateSpec {
        val clamped = percent.coerceIn(0, 100)
        val count = totalTasks.coerceAtLeast(activeCount).coerceAtLeast(1)
        val activeIndex = (count - activeCount).coerceIn(0, count - 1)
        val segments = buildNormalizedSegments(
            count = count,
            activeIndex = activeIndex,
            activeColor = BiliPink,
            upcomingColor = ColorTrack,
            completedColor = CompletedTeal,
        )
        val points = if (count > 1) {
            listOf(HyperLivePoint(id = 1, position = clamped, color = BiliPink))
        } else {
            emptyList()
        }
        return HyperLiveUpdateSpec(
            kind = HyperLiveUpdateKind.VIDEO_CACHE_PROGRESS,
            channelId = channelId,
            notificationId = notificationId,
            title = "正在缓存视频",
            content = summaryText,
            shortCriticalText = "$clamped%",
            smallIconRes = smallIconRes,
            contentIntent = contentIntent,
            ongoing = true,
            progressPercent = clamped,
            styleSpec = HyperLiveStyleSpec(
                indeterminate = false,
                segments = segments,
                points = points,
                category = Notification.CATEGORY_PROGRESS,
                accentColor = BiliPink,
            ),
            islandBadge = "$clamped%",
        )
    }

    fun buildFollowedUpLiveSpec(
        channelId: String,
        notificationId: Int,
        streamerName: String,
        roomTitle: String,
        liveCount: Int,
        smallIconRes: Int,
        contentIntent: PendingIntent? = null,
    ): HyperLiveUpdateSpec {
        val safeName = streamerName.ifBlank { "关注的 UP 主" }
        val title = if (liveCount > 1) "$safeName 等 $liveCount 位主播开播了" else "$safeName 开播了"
        val content = roomTitle.ifBlank { "点击进入直播间观看" }
        val badge = "${safeName.take(5)}开播"
        return HyperLiveUpdateSpec(
            kind = HyperLiveUpdateKind.FOLLOWED_UP_LIVE,
            channelId = channelId,
            notificationId = notificationId,
            title = title,
            content = content,
            shortCriticalText = badge,
            smallIconRes = smallIconRes,
            contentIntent = contentIntent,
            ongoing = false,
            progressPercent = null,
            styleSpec = HyperLiveStyleSpec(
                category = Notification.CATEGORY_EVENT,
                accentColor = LiveRose,
            ),
            islandBadge = "开播中",
        )
    }

    fun buildEpisodeAudioLiveSpec(
        channelId: String,
        notificationId: Int,
        videoTitle: String,
        episodeIndex: Int,
        episodeCount: Int,
        audioOnly: Boolean,
        playing: Boolean,
        progressPercent: Int,
        smallIconRes: Int,
        contentIntent: PendingIntent? = null,
    ): HyperLiveUpdateSpec {
        val safeTotal = episodeCount.coerceAtLeast(1)
        val safeIdx = episodeIndex.coerceIn(0, safeTotal - 1)
        val prefix = when {
            audioOnly && safeTotal > 1 -> "听视频 · P${safeIdx + 1}/$safeTotal"
            audioOnly -> if (playing) "听视频播放中" else "听视频已暂停"
            safeTotal > 1 -> "分P连播 · P${safeIdx + 1}/$safeTotal"
            else -> if (playing) "正在播放" else "已暂停"
        }
        val shortText = when {
            audioOnly && safeTotal > 1 -> "P${safeIdx + 1}/$safeTotal 听"
            audioOnly -> "听视频"
            else -> "P${safeIdx + 1}/$safeTotal"
        }
        val segments = if (safeTotal > 1) {
            buildNormalizedSegments(
                count = safeTotal,
                activeIndex = safeIdx,
                activeColor = BiliPink,
                upcomingColor = ColorTrack,
                completedColor = CompletedTeal,
            )
        } else {
            emptyList()
        }
        val clamped = progressPercent.coerceIn(0, 100)
        return HyperLiveUpdateSpec(
            kind = HyperLiveUpdateKind.EPISODE_AUDIO_CAPSULE,
            channelId = channelId,
            notificationId = notificationId,
            title = prefix,
            content = videoTitle.ifBlank { "bdFun 播放中" },
            shortCriticalText = shortText,
            smallIconRes = smallIconRes,
            contentIntent = contentIntent,
            ongoing = playing,
            progressPercent = clamped,
            styleSpec = HyperLiveStyleSpec(
                segments = segments,
                points = emptyList(),
                category = Notification.CATEGORY_PROGRESS,
                accentColor = BiliPink,
            ),
            islandBadge = shortText,
        )
    }

    private const val BiliPink = -0x48d67 // 0xFFFB7299
    private const val CompletedTeal = -0xd94366 // 0xFF26BC9A
    private const val ColorTrack = 0x55FFFFFF
    private const val LiveRose = -0xb7352 // 0xFFF48CAE
}
