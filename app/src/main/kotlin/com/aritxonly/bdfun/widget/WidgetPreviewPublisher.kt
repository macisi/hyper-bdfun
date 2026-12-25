package com.aritxonly.bdfun.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.aritxonly.bdfun.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

private val widgetPreviewScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val lastPreviewPublishMs = AtomicLong(-1L)
private const val PREVIEW_PUBLISH_THROTTLE_MS = 2_000L

/**
 * 在 Android 15+（API 35+）后台刷新桌面小组件选择器动态实时预览（`setWidgetPreview`）。
 * 节流 2s，且仅使用轻量文字/矢量图，绝不携带大位图或重复 PendingIntent。
 */
internal fun publishWidgetPreviewsAsync(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val now = SystemClock.elapsedRealtime()
    val prev = lastPreviewPublishMs.get()
    if (prev >= 0L && now - prev < PREVIEW_PUBLISH_THROTTLE_MS) return
    if (!lastPreviewPublishMs.compareAndSet(prev, now)) return
    val appContext = context.applicationContext
    widgetPreviewScope.launch {
        publishAllWidgetPreviews(appContext)
    }
}

internal fun publishAllWidgetPreviews(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    runCatching { WidgetPreviewApi35.publishAll(context) }
}

internal fun buildLiveFollowersPreview(
    context: Context,
    entries: List<LiveFollowerWidgetEntry>,
    updatedAtMs: Long,
    compact: Boolean,
): RemoteViews {
    val items = entries.ifEmpty { sampleLiveFollowerEntries() }
    val layoutRes = if (compact) R.layout.widget_live_followers_compact else R.layout.widget_live_followers
    val views = RemoteViews(context.packageName, layoutRes)
    views.setTextViewText(R.id.widget_badge, items.size.toString())
    if (!compact) {
        val timeText = if (updatedAtMs > 0L) "更新于 ${formatWidgetTime(updatedAtMs)}" else "实时动态预览"
        views.setTextViewText(R.id.widget_updated_at, timeText)
    }
    views.setViewVisibility(R.id.widget_empty, View.GONE)
    views.setViewVisibility(R.id.widget_rows, View.VISIBLE)
    val rowSpecs = listOf(
        Triple(R.id.widget_row_1, R.id.widget_row_1_name, R.id.widget_row_1_title),
        Triple(R.id.widget_row_2, R.id.widget_row_2_name, R.id.widget_row_2_title),
        Triple(R.id.widget_row_3, R.id.widget_row_3_name, R.id.widget_row_3_title),
    ).take(if (compact) 2 else 3)
    rowSpecs.forEachIndexed { index, (rowId, nameId, titleId) ->
        val item = items.getOrNull(index)
        if (item == null) {
            views.setViewVisibility(rowId, View.GONE)
        } else {
            views.setViewVisibility(rowId, View.VISIBLE)
            views.setTextViewText(nameId, item.name.ifBlank { "主播" })
            views.setTextViewText(titleId, item.title.ifBlank { "直播中" })
        }
    }
    return views
}

internal fun buildWatchLaterPreview(
    context: Context,
    entries: List<ResumeWidgetEntry>,
    updatedAtMs: Long,
    compact: Boolean,
): RemoteViews {
    val items = entries.ifEmpty { sampleResumeEntries() }
    val layoutRes = if (compact) R.layout.widget_watch_later_compact else R.layout.widget_watch_later
    val views = RemoteViews(context.packageName, layoutRes)
    if (!compact) {
        val timeText = if (updatedAtMs > 0L) "更新于 ${formatWidgetTime(updatedAtMs)}" else "实时动态预览"
        views.setTextViewText(R.id.widget_updated_at, timeText)
    }
    views.setViewVisibility(R.id.widget_empty, View.GONE)
    views.setViewVisibility(R.id.widget_rows, View.VISIBLE)
    val rowSpecs = listOf(
        Triple(R.id.widget_row_1, R.id.widget_row_1_title, R.id.widget_row_1_sub),
        Triple(R.id.widget_row_2, R.id.widget_row_2_title, R.id.widget_row_2_sub),
        Triple(R.id.widget_row_3, R.id.widget_row_3_title, R.id.widget_row_3_sub),
    ).take(if (compact) 2 else 3)
    rowSpecs.forEachIndexed { index, (rowId, titleId, subId) ->
        val item = items.getOrNull(index)
        if (item == null) {
            views.setViewVisibility(rowId, View.GONE)
        } else {
            views.setViewVisibility(rowId, View.VISIBLE)
            views.setTextViewText(titleId, item.title.ifBlank { item.bvid })
            views.setTextViewText(subId, formatResumeSubtitle(item))
        }
    }
    return views
}

internal fun buildSpecialUpPreview(
    context: Context,
    snapshot: SpecialUpSnapshot?,
    compact: Boolean,
): RemoteViews {
    val sample = snapshot ?: sampleSpecialUpSnapshot()
    val layoutRes = if (compact) R.layout.widget_special_up_compact else R.layout.widget_special_up
    val views = RemoteViews(context.packageName, layoutRes)
    val displayName = sample.name.ifBlank { "特别关注 UP 主" }
    views.setTextViewText(R.id.widget_up_name, displayName)
    views.setImageViewResource(R.id.widget_up_avatar, R.drawable.ic_widget_avatar_fallback)

    val highlightBadge = sample.isLive || sample.hasUnreadUpdate
    views.setInt(
        R.id.widget_status_badge,
        "setBackgroundResource",
        if (highlightBadge) R.drawable.widget_hyper_badge_pink else R.drawable.widget_hyper_badge_muted,
    )
    views.setTextColor(
        R.id.widget_status_badge,
        if (highlightBadge) 0xFFFFFFFF.toInt() else ContextCompat.getColor(context, R.color.widget_badge_muted_text),
    )
    views.setTextViewText(
        R.id.widget_status_badge,
        when {
            sample.isLive -> "直播中"
            sample.hasUnreadUpdate -> "新更新"
            else -> "已最新"
        },
    )

    val contentTitle = when {
        sample.isLive -> sample.liveTitle.ifBlank { "$displayName 正在直播" }
        sample.latestTitle.isNotBlank() -> sample.latestTitle
        else -> "最新投稿动态"
    }
    views.setTextViewText(R.id.widget_content_title, contentTitle)
    views.setViewVisibility(R.id.widget_cover_thumb, View.VISIBLE)
    views.setImageViewResource(R.id.widget_cover_thumb, R.drawable.widget_cover_placeholder)
    if (!compact) {
        views.setTextViewText(
            R.id.widget_updated_at,
            if (sample.updatedAtMs > 0L) formatWidgetTime(sample.updatedAtMs) else "实时预览",
        )
        views.setTextViewText(
            R.id.widget_content_sub,
            if (sample.isLive) "直播中 · 点击直接进入直播间" else "点击查看最新投稿或进入空间",
        )
    }
    return views
}

private fun sampleLiveFollowerEntries(): List<LiveFollowerWidgetEntry> = listOf(
    LiveFollowerWidgetEntry(roomId = 1L, mid = 1L, name = "科技美学官方", title = "HyperOS 4 深度流畅度对比"),
    LiveFollowerWidgetEntry(roomId = 2L, mid = 2L, name = "影视飓风", title = "4K HDR10 全流程调色直播"),
    LiveFollowerWidgetEntry(roomId = 3L, mid = 3L, name = "硬件茶谈", title = "高刷自适应帧率机制解析"),
)

private fun sampleResumeEntries(): List<ResumeWidgetEntry> = listOf(
    ResumeWidgetEntry("BV1xx411c7mD", 1L, "为什么内置播放器做起来这么丝滑", "影视飓风", 315, 720, isWatchLater = true),
    ResumeWidgetEntry("BV1yy411d8kP", 2L, "Android 17 合成器模糊原理实测", "极客湾", 142, 600, isWatchLater = false),
    ResumeWidgetEntry("BV1zz411e9mQ", 3L, "杜比视界与 HDR10 观看指南", "先看评测", 0, 480, isWatchLater = true),
)

private fun sampleSpecialUpSnapshot(): SpecialUpSnapshot = SpecialUpSnapshot(
    mid = 1L,
    name = "影视飓风",
    latestBvid = "BV1xx411c7mD",
    seenBvid = "",
    latestTitle = "从零构建 120Hz 物理动效：HyperBili 体验升级",
)

@RequiresApi(35)
private object WidgetPreviewApi35 {
    fun publishAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val category = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN

        val (liveEntries, liveUpdatedAt) = WidgetSnapshotStore.readLiveFollowers(context)
        manager.setWidgetPreview(
            ComponentName(context, LiveFollowersWidgetProvider::class.java),
            category,
            buildLiveFollowersPreview(context, liveEntries, liveUpdatedAt, compact = false),
        )
        manager.setWidgetPreview(
            ComponentName(context, LiveFollowersCompactWidgetProvider::class.java),
            category,
            buildLiveFollowersPreview(context, liveEntries, liveUpdatedAt, compact = true),
        )

        val (resumeEntries, resumeUpdatedAt) = WidgetSnapshotStore.readResumeEntries(context)
        manager.setWidgetPreview(
            ComponentName(context, WatchLaterWidgetProvider::class.java),
            category,
            buildWatchLaterPreview(context, resumeEntries, resumeUpdatedAt, compact = false),
        )
        manager.setWidgetPreview(
            ComponentName(context, WatchLaterCompactWidgetProvider::class.java),
            category,
            buildWatchLaterPreview(context, resumeEntries, resumeUpdatedAt, compact = true),
        )

        val specialSnap = WidgetSnapshotStore.listConfiguredSpecialUpMids(context)
            .firstNotNullOfOrNull { WidgetSnapshotStore.readSpecialUpSnapshot(context, it) }
        manager.setWidgetPreview(
            ComponentName(context, SpecialUpWidgetProvider::class.java),
            category,
            buildSpecialUpPreview(context, specialSnap, compact = false),
        )
        manager.setWidgetPreview(
            ComponentName(context, SpecialUpCompactWidgetProvider::class.java),
            category,
            buildSpecialUpPreview(context, specialSnap, compact = true),
        )
    }
}
