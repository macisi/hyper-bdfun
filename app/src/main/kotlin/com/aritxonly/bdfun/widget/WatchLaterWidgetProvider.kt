package com.aritxonly.bdfun.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.aritxonly.bdfun.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

open class WatchLaterWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (widgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context, widgetId))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_REFRESH) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetDataRepository.refreshWatchLaterAndHistory(context)
                pushUpdates(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.aritxonly.bdfun.widget.ACTION_REFRESH_WATCH_LATER"

        fun pushUpdates(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val allIds = (
                manager.getAppWidgetIds(ComponentName(context, WatchLaterWidgetProvider::class.java)).toList() +
                    manager.getAppWidgetIds(ComponentName(context, WatchLaterCompactWidgetProvider::class.java)).toList()
                ).distinct()
            for (widgetId in allIds) {
                manager.updateAppWidget(widgetId, buildRemoteViews(context, widgetId))
            }
        }

        private fun buildRemoteViews(context: Context, widgetId: Int): RemoteViews {
            val (entries, updatedAtMs) = WidgetSnapshotStore.readResumeEntries(context)
            val compactViews = buildVariant(
                context = context,
                widgetId = widgetId,
                layoutRes = R.layout.widget_watch_later_compact,
                entries = entries,
                updatedAtMs = updatedAtMs,
                compact = true,
            )
            val wideViews = buildVariant(
                context = context,
                widgetId = widgetId,
                layoutRes = R.layout.widget_watch_later,
                entries = entries,
                updatedAtMs = updatedAtMs,
                compact = false,
            )
            return RemoteViews(
                mapOf(
                    SizeF(110f, 110f) to compactViews,
                    SizeF(250f, 110f) to wideViews,
                ),
            )
        }

        private fun buildVariant(
            context: Context,
            widgetId: Int,
            layoutRes: Int,
            entries: List<ResumeWidgetEntry>,
            updatedAtMs: Long,
            compact: Boolean,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)
            if (!compact) {
                views.setTextViewText(R.id.widget_updated_at, "更新于 ${formatWidgetTime(updatedAtMs)}")
            }
            val headerPending = PendingIntent.getActivity(
                context,
                2100 + widgetId,
                SystemEntryRouter.mainShortcutIntent(context, "watch_later"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_header, headerPending)

            val refreshPending = PendingIntent.getBroadcast(
                context,
                2200 + widgetId,
                Intent(context, WatchLaterWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

            bindRows(context, views, entries, widgetId, maxRows = if (compact) 2 else 3)
            return views
        }

        private fun bindRows(
            context: Context,
            views: RemoteViews,
            entries: List<ResumeWidgetEntry>,
            widgetId: Int,
            maxRows: Int,
        ) {
            if (entries.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                views.setViewVisibility(R.id.widget_rows, View.GONE)
                return
            }
            views.setViewVisibility(R.id.widget_empty, View.GONE)
            views.setViewVisibility(R.id.widget_rows, View.VISIBLE)
            val rowSpecs = listOf(
                Triple(R.id.widget_row_1, R.id.widget_row_1_title, R.id.widget_row_1_sub),
                Triple(R.id.widget_row_2, R.id.widget_row_2_title, R.id.widget_row_2_sub),
                Triple(R.id.widget_row_3, R.id.widget_row_3_title, R.id.widget_row_3_sub),
            ).take(maxRows)
            rowSpecs.forEachIndexed { index, (rowId, titleId, subId) ->
                val item = entries.getOrNull(index)
                if (item == null) {
                    views.setViewVisibility(rowId, View.GONE)
                } else {
                    views.setViewVisibility(rowId, View.VISIBLE)
                    views.setTextViewText(titleId, item.title.ifBlank { item.bvid })
                    views.setTextViewText(subId, formatResumeSubtitle(item))
                    val clickPending = PendingIntent.getActivity(
                        context,
                        2300 + widgetId * 10 + index,
                        SystemEntryRouter.openVideoIntent(context, item.bvid, item.aid),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    views.setOnClickPendingIntent(rowId, clickPending)
                }
            }
        }
    }
}

class WatchLaterCompactWidgetProvider : WatchLaterWidgetProvider()
