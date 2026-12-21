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
import androidx.core.content.ContextCompat
import com.aritxonly.bdfun.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

open class SpecialUpWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (widgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context, widgetId))
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        for (widgetId in appWidgetIds) {
            WidgetSnapshotStore.deleteSpecialUpConfig(context, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH -> handleRefresh(context, intent)
            ACTION_OPEN_LATEST -> handleOpenLatest(context, intent)
        }
    }

    private fun handleRefresh(context: Context, intent: Intent) {
        val targetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (targetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val cfg = WidgetSnapshotStore.readSpecialUpConfig(context, targetId)
                    if (cfg != null) WidgetDataRepository.refreshSpecialUp(context, cfg.mid, cfg.name)
                } else {
                    for (mid in WidgetSnapshotStore.listConfiguredSpecialUpMids(context)) {
                        WidgetDataRepository.refreshSpecialUp(context, mid)
                    }
                }
                pushUpdates(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleOpenLatest(context: Context, intent: Intent) {
        val mid = intent.getLongExtra(EXTRA_MID, 0L)
        val bvid = intent.getStringExtra(EXTRA_BVID).orEmpty()
        val aid = intent.getLongExtra(EXTRA_AID, 0L)
        val roomId = intent.getLongExtra(EXTRA_ROOM_ID, 0L)
        if (mid > 0L && bvid.isNotBlank()) {
            WidgetSnapshotStore.markSpecialUpSeen(context, mid, bvid)
            pushUpdates(context)
        }
        val launch = when {
            roomId > 0L -> SystemEntryRouter.openLiveRoomIntent(context, roomId)
            bvid.isNotBlank() || aid > 0L -> SystemEntryRouter.openVideoIntent(context, bvid, aid)
            mid > 0L -> SystemEntryRouter.openSpaceIntent(context, mid)
            else -> return
        }
        runCatching { context.startActivity(launch) }
    }

    companion object {
        const val ACTION_REFRESH = "com.aritxonly.bdfun.widget.ACTION_REFRESH_SPECIAL_UP"
        const val ACTION_OPEN_LATEST = "com.aritxonly.bdfun.widget.ACTION_OPEN_SPECIAL_UP_LATEST"
        private const val EXTRA_MID = "special_mid"
        private const val EXTRA_BVID = "special_bvid"
        private const val EXTRA_AID = "special_aid"
        private const val EXTRA_ROOM_ID = "special_room_id"

        fun updateWidget(context: Context, widgetId: Int) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.updateAppWidget(widgetId, buildRemoteViews(context, widgetId))
        }

        fun pushUpdates(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val allIds = (
                manager.getAppWidgetIds(ComponentName(context, SpecialUpWidgetProvider::class.java)).toList() +
                    manager.getAppWidgetIds(ComponentName(context, SpecialUpCompactWidgetProvider::class.java)).toList()
                ).distinct()
            for (widgetId in allIds) {
                manager.updateAppWidget(widgetId, buildRemoteViews(context, widgetId))
            }
        }

        private fun buildRemoteViews(context: Context, widgetId: Int): RemoteViews {
            val config = WidgetSnapshotStore.readSpecialUpConfig(context, widgetId)
            val snapshot = config?.let { WidgetSnapshotStore.readSpecialUpSnapshot(context, it.mid) }
            val compactViews = buildVariant(
                context = context,
                widgetId = widgetId,
                layoutRes = R.layout.widget_special_up_compact,
                config = config,
                snapshot = snapshot,
                compact = true,
            )
            val wideViews = buildVariant(
                context = context,
                widgetId = widgetId,
                layoutRes = R.layout.widget_special_up,
                config = config,
                snapshot = snapshot,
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
            config: SpecialUpWidgetConfig?,
            snapshot: SpecialUpSnapshot?,
            compact: Boolean,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)
            val configPending = PendingIntent.getActivity(
                context,
                3100 + widgetId,
                Intent(context, SpecialUpWidgetConfigActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (!compact) {
                views.setOnClickPendingIntent(R.id.widget_config_btn, configPending)
            }

            val refreshPending = PendingIntent.getBroadcast(
                context,
                3200 + widgetId,
                Intent(context, SpecialUpWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

            if (config == null) {
                bindUnconfigured(views, configPending, compact)
            } else {
                bindConfigured(context, views, widgetId, config, snapshot, compact)
            }
            return views
        }

        private fun bindUnconfigured(
            views: RemoteViews,
            configPending: PendingIntent,
            compact: Boolean,
        ) {
            views.setTextViewText(R.id.widget_up_name, "特别关注 UP 主")
            views.setTextViewText(R.id.widget_status_badge, "未配置")
            views.setImageViewResource(R.id.widget_up_avatar, R.drawable.ic_widget_avatar_fallback)
            views.setViewVisibility(R.id.widget_cover_thumb, View.GONE)
            views.setTextViewText(R.id.widget_content_title, if (compact) "点击选择 UP 主" else "点击选择特别关注 UP 主")
            if (!compact) {
                views.setTextViewText(R.id.widget_updated_at, "")
                views.setTextViewText(R.id.widget_content_sub, "支持已关注列表或直接输入 UID（零后台轮询）")
            }
            views.setOnClickPendingIntent(R.id.widget_content_card, configPending)
            views.setOnClickPendingIntent(R.id.widget_up_name, configPending)
            views.setOnClickPendingIntent(R.id.widget_up_avatar, configPending)
        }

        private fun bindConfigured(
            context: Context,
            views: RemoteViews,
            widgetId: Int,
            config: SpecialUpWidgetConfig,
            snapshot: SpecialUpSnapshot?,
            compact: Boolean,
        ) {
            val displayName = snapshot?.name?.ifBlank { config.name } ?: config.name
            views.setTextViewText(R.id.widget_up_name, displayName.ifBlank { "UID ${config.mid}" })

            val spacePending = PendingIntent.getActivity(
                context,
                3300 + widgetId,
                SystemEntryRouter.openSpaceIntent(context, config.mid),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_up_name, spacePending)
            views.setOnClickPendingIntent(R.id.widget_up_avatar, spacePending)

            val faceUrl = snapshot?.faceUrl?.ifBlank { config.face } ?: config.face
            val avatarBmp = WidgetImageCache.loadAvatarBitmap(context, faceUrl)
            if (avatarBmp != null) {
                views.setImageViewBitmap(R.id.widget_up_avatar, avatarBmp)
            } else {
                views.setImageViewResource(R.id.widget_up_avatar, R.drawable.ic_widget_avatar_fallback)
            }

            bindBadge(context, views, snapshot)
            bindCardContent(context, views, widgetId, config, snapshot, displayName, compact)
        }

        private fun bindBadge(context: Context, views: RemoteViews, snapshot: SpecialUpSnapshot?) {
            val isLive = snapshot?.isLive == true
            val hasUnread = snapshot?.hasUnreadUpdate == true
            val highlightBadge = isLive || hasUnread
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
                    isLive -> "直播中"
                    hasUnread -> "新更新"
                    else -> "已最新"
                },
            )
        }

        private fun bindCardContent(
            context: Context,
            views: RemoteViews,
            widgetId: Int,
            config: SpecialUpWidgetConfig,
            snapshot: SpecialUpSnapshot?,
            displayName: String,
            compact: Boolean,
        ) {
            val isLive = snapshot?.isLive == true
            val latestTitle = snapshot?.latestTitle.orEmpty()
            val contentTitle = when {
                isLive -> snapshot.liveTitle.ifBlank { "$displayName 正在直播" }
                latestTitle.isNotBlank() -> latestTitle
                else -> if (compact) "点击右上角刷新" else "暂无缓存投稿 · 点击右上角刷新"
            }
            views.setTextViewText(R.id.widget_content_title, contentTitle)
            if (!compact) {
                views.setTextViewText(R.id.widget_updated_at, formatWidgetTime(snapshot?.updatedAtMs ?: 0L))
                val contentSub = when {
                    isLive -> "直播中 · 点击直接进入直播间"
                    latestTitle.isNotBlank() -> "点击查看最新投稿并消除提醒"
                    else -> "点击进入 UP 主个人空间"
                }
                views.setTextViewText(R.id.widget_content_sub, contentSub)
            }

            val coverUrl = snapshot?.latestCoverUrl.orEmpty()
            if (coverUrl.isBlank() && latestTitle.isBlank()) {
                views.setViewVisibility(R.id.widget_cover_thumb, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_cover_thumb, View.VISIBLE)
                val coverBmp = WidgetImageCache.loadCoverBitmap(context, coverUrl)
                if (coverBmp != null) {
                    views.setImageViewBitmap(R.id.widget_cover_thumb, coverBmp)
                } else {
                    views.setImageViewResource(R.id.widget_cover_thumb, R.drawable.widget_cover_placeholder)
                }
            }

            val openIntent = Intent(context, SpecialUpWidgetProvider::class.java).apply {
                action = ACTION_OPEN_LATEST
                putExtra(EXTRA_MID, config.mid)
                putExtra(EXTRA_BVID, snapshot?.latestBvid.orEmpty())
                putExtra(EXTRA_AID, snapshot?.latestAid ?: 0L)
                putExtra(EXTRA_ROOM_ID, snapshot?.liveRoomId ?: 0L)
            }
            val cardPending = PendingIntent.getBroadcast(
                context,
                3400 + widgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_content_card, cardPending)
        }
    }
}

class SpecialUpCompactWidgetProvider : SpecialUpWidgetProvider()
