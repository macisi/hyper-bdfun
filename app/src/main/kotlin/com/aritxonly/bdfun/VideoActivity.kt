package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.playback.createVideoPageLifecycle
import com.aritxonly.bdfun.playback.createVideoWindowCoordinator
import com.aritxonly.bdfun.playback.handleVideoNewIntent
import com.aritxonly.bdfun.playback.logVideoExitState
import com.aritxonly.bdfun.playback.registerVideoExitBackFallback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.aritxonly.bdfun.input.setContent
import androidx.lifecycle.lifecycleScope
import com.aritxonly.bdfun.ui.LocalVideoPageState
import com.aritxonly.bdfun.design.releaseWindowBrightness
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** 视频详情：独立 Activity；评论页留在本 Activity 内，避免播放器被销毁。 */
open class VideoActivity : VendorTransitionActivity() {
    override val usesPlaybackWindow = true
    override val managesEdgeToEdge = true
    override val playbackWindow by lazy { createVideoWindowCoordinator(playbackWindowAdapter) }
    internal val browsing by viewModels<com.aritxonly.bdfun.ui.VideoBrowsingViewModel>()
    internal val pipHost = com.aritxonly.bdfun.playback.VideoPipHost()
    internal val pageLifecycle by lazy { createVideoPageLifecycle() }
    private val pageState by lazy { AppGraph.videoPageState(lifecycleScope) }
    private val VideoPageBus get() = pageState

    private val windowState = com.aritxonly.bdfun.ui.VideoActivityWindowStateHolder()
    private var multiWindowMode by windowState.multiWindowMode

    override fun onResume() {
        super.onResume()
        browsing.session.onHostResumed()
        pageLifecycle.onResume()
    }

    override fun onPause() {
        window.releaseWindowBrightness()
        pageLifecycle.onPause()
        super.onPause()
    }

    /** 退出视频：由 PlayerPageLifecycle 统一裁决画中画 / 后台唱片交棒 / 暂停与关闭。 */
    private fun exitVideoPage() {
        logVideoExitState("exitVideoPage")
        pageLifecycle.requestExit(com.aritxonly.bdfun.core.application.ExitReason.Back)
    }

    /** 后台播放开启「默认画中画」时，用户离开 App 自动进画中画；退出视频页不触发。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pageLifecycle.onUserLeaveHint()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        multiWindowMode = isInMultiWindowMode
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        window.releaseWindowBrightness()
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pageLifecycle.onPictureInPictureModeChanged(
            inPictureInPicture = isInPictureInPictureMode,
            isActivityStopped = lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED,
        )
    }

    internal fun pauseForExit() {
        logVideoExitState("pauseForExit")
        pageLifecycle.pauseForExit()
    }

    override fun onStop() {
        // 后台播放可保留播放器组合，窗口不可见时仍需归还亮度。
        window.releaseWindowBrightness()
        logVideoExitState("onStop")
        pageLifecycle.onStop()
        super.onStop()
    }

    @androidx.annotation.RequiresApi(37)
    override fun onHandoffActivityDataRequested(
        requestInfo: android.app.HandoffActivityDataRequestInfo,
    ): android.app.HandoffActivityData? {
        val current = browsing.session.currentVideo
        val payload = com.aritxonly.bdfun.core.domain.VideoHandoffPayload(
            bvid = VideoPageBus.currentBvid.ifBlank { current?.bvid.orEmpty() },
            aid = VideoPageBus.aid.takeIf { it > 0L } ?: current?.aid ?: 0L,
            cid = VideoPageBus.cid.takeIf { it > 0L } ?: current?.cid ?: 0L,
            positionMs = VideoPageBus.danmakuProgressMs.coerceAtLeast(0L),
            title = current?.title.orEmpty(),
        )
        return com.aritxonly.bdfun.handoff.buildVideoHandoffActivityData(this, payload)
    }

    override fun onProvideAssistContent(outContent: android.app.assist.AssistContent) {
        super.onProvideAssistContent(outContent)
        com.aritxonly.bdfun.assist.populateVideoAssistContent(
            outContent, pageState.assistSnapshot?.copy(positionMs = VideoPageBus.danmakuProgressMs.coerceAtLeast(0L)))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val currentState = browsing.session.state.value
        val currentVideo = browsing.session.currentVideo
        val currentBvid = VideoPageBus.currentBvid.ifBlank { currentVideo?.bvid.orEmpty() }
        val currentAid = VideoPageBus.aid.takeIf { it > 0L } ?: currentVideo?.aid ?: 0L
        if (currentBvid.isNotBlank()) outState.putString(KEY_SAVED_BVID, currentBvid)
        if (currentAid > 0L) outState.putLong(KEY_SAVED_AID, currentAid)
        outState.putBoolean(KEY_SAVED_ROOT_OPENED_FROM_PLAYER, currentState.rootOpenedFromPlayer)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        browsing.session.onHostDestroyed(isFinishing)
        // 会话内切片保留视频缓存，退出页面时关闭当前缓存句柄。
        pageState.readCache.close(if (isFinishing) VideoPageBus.currentBvid else null)
        super.onDestroy()
        pageLifecycle.onPageDestroyed()
    }

    internal var activeBackHandler: (() -> Unit)? = null

    override fun onNewIntent(intent: android.content.Intent) {
        val prev = this.intent; super.onNewIntent(intent); setIntent(intent)
        handleVideoNewIntent(intent, prev)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (BuildConfig.DEBUG) {
            android.util.Log.d(
                "ROTDBG",
                "onConfigChanged orientation=${newConfig.orientation} rotation=${display?.rotation} " +
                    "size=${resources.displayMetrics.widthPixels}x${resources.displayMetrics.heightPixels} " +
                    "reqOri=$requestedOrientation",
            )
        }
    }

    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.aritxonly.bdfun.handoff.enableVideoActivityHandoff(this)
        pipHost.attach(this)
        registerVideoExitBackFallback { activeBackHandler?.invoke() ?: exitVideoPage() }
        multiWindowMode = isInMultiWindowMode
        VideoBrowsingHandoff.consume(intent)?.let {
            browsing.session.restoreFromHandoff(it.snapshot, it.toRetainedParent(this))
        }
        val intentRoute = com.aritxonly.bdfun.handoff.resolveVideoHandoffRoute(intent, readRouteIntent(intent) as? com.aritxonly.bdfun.core.navigation.Route.Video)
        val capsuleTarget = com.aritxonly.bdfun.ui.BackgroundPlaybackService.resolveLiveCapsuleRoute(intent, intentRoute)
        if (capsuleTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Live) {
            startActivity(
                com.aritxonly.bdfun.navigation.createRouteIntent(
                    this,
                    com.aritxonly.bdfun.core.navigation.Route.LiveRoom(roomId = capsuleTarget.roomId),
                ),
            )
            finish()
            return
        }
        val rawRoute = (capsuleTarget as com.aritxonly.bdfun.ui.LiveCapsuleTarget.Video).route
        val rootOpenedFromPlayer = savedInstanceState?.getBoolean(
            KEY_SAVED_ROOT_OPENED_FROM_PLAYER,
            rawRoute?.openedFromPlayer == true,
        ) ?: (rawRoute?.openedFromPlayer == true)
        val (route, requestedBvid, requestedAid) = resolveInitialVideoTarget(rawRoute, savedInstanceState, rootOpenedFromPlayer)
        // 同一视频从后台唱片点回时保留存活播放器交由 VideoPlayerEntry 无损回收；其它视频仍先停旧声。
        if (!com.aritxonly.bdfun.ui.BackgroundPlayback.matchesDetachedVideo(requestedBvid.orEmpty())) com.aritxonly.bdfun.ui.BackgroundPlayback.stopDetached()
        // 同理：旧视频页若还在画中画小窗里，新视频页打开时把它关掉。
        pageLifecycle.onPageCreated()
        applyVideoEdgeToEdge()
        playbackWindow.onCreate()
        ensureNotificationPermission()
        val isLoggedIn = AppGraph.loginStatus::isLoggedIn
        val settings = AppGraph.settings
        if (this !is PortraitFeedActivity && route?.snapshot == null && requestedBvid.isNullOrBlank() && requestedAid <= 0L) {
            finishForMissingRoute("视频标识")
            return
        }
        setContent {
            val lifecycleState by pageLifecycle.state.collectAsStateWithLifecycle()
            com.aritxonly.bdfun.ui.PhotoViewerRoot(animationsEnabled = settings.animationsEnabled) {
            val morphMenu = androidx.compose.runtime.remember {
                com.aritxonly.teakui.navigation.TeakMorphMenuController()
            }
            // 相关推荐复用搜索结果的视频行，也走同一套省略号/长按形变菜单。
            // 处理器必须在 LocalTeakMorphMenu 提供之后创建，否则读不到宿主、省略号不会出现。
            androidx.compose.runtime.CompositionLocalProvider(LocalVideoPageState provides pageState,
                com.aritxonly.bdfun.playback.LocalPlayerPageLifecycle provides pageLifecycle,
                com.aritxonly.bdfun.ui.LocalPlaybackWindowCoordinator provides playbackWindow,
                com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings provides settings,
                com.aritxonly.teakui.navigation.LocalTeakMorphMenu provides morphMenu,
                com.aritxonly.bdfun.ui.LocalRichTextDependencies provides AppGraph.richTextDependencies,
                com.aritxonly.bdfun.ui.LocalCollectionDependencies provides AppGraph.collectionDependencies,
                com.aritxonly.bdfun.ui.LocalVideoExitLogger provides pageState.dependencies.log) {
            val videoMorph = com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler(
                com.aritxonly.bdfun.ui.rememberRelatedVideoMorphItems(),
            )
            androidx.compose.runtime.CompositionLocalProvider(
                com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu provides videoMorph,
            ) {
            androidx.compose.foundation.layout.Box {
            com.aritxonly.bdfun.ui.VideoActivityContent(isLoggedIn, settings, route, requestedBvid, requestedAid, lifecycleState.inPip,
                com.aritxonly.bdfun.ui.VideoActivityHostActions(
                    onBack = ::exitVideoPage,
                    finish = ::finish,
                    openVideo = { navigateToVideo(this@VideoActivity, it) },
                    isReturningToPlayer = { browsing.session.isReturningToPlayer },
                    isCellular = { AppGraph.networkSource.isCellular() },
                ), browsing.session, rootOpenedFromPlayer = rootOpenedFromPlayer,
                rootSeasonId = route?.seasonId ?: 0L, multiWindowMode = multiWindowMode)
            }
            }
            }
            }
        }
    }

    private fun ensureNotificationPermission() {
        if (AppGraph.settings.notifAsked) return
        val granted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            AppGraph.settings.notifAsked = true
            runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001) }
        }
    }

    private fun resolveInitialVideoTarget(
        rawRoute: com.aritxonly.bdfun.core.navigation.Route.Video?,
        savedInstanceState: Bundle?,
        rootOpenedFromPlayer: Boolean,
    ): Triple<com.aritxonly.bdfun.core.navigation.Route.Video?, String?, Long> {
        val handoffVideo = browsing.session.currentVideo
        val savedBvid = savedInstanceState?.getString(KEY_SAVED_BVID)?.takeIf { it.isNotBlank() }
        val savedAid = savedInstanceState?.getLong(KEY_SAVED_AID, 0L) ?: 0L
        val requestedBvid = handoffVideo?.bvid?.takeIf { it.isNotBlank() }
            ?: savedBvid
            ?: rawRoute?.bvid?.takeIf { it.isNotBlank() }
            ?: intent?.getStringExtra("bvid")
        val requestedAid = handoffVideo?.aid?.takeIf { it > 0L }
            ?: savedAid.takeIf { it > 0L }
            ?: rawRoute?.aid
            ?: intent?.getLongExtra("aid", 0L)
            ?: 0L
        val route = if (handoffVideo == null && savedBvid != null && savedBvid != rawRoute?.bvid) {
            com.aritxonly.bdfun.core.navigation.Route.Video(
                bvid = savedBvid,
                aid = requestedAid,
                openedFromPlayer = rootOpenedFromPlayer,
            )
        } else {
            rawRoute
        }
        return Triple(route, requestedBvid, requestedAid)
    }

    private companion object {
        const val KEY_SAVED_BVID = "saved_video_bvid"
        const val KEY_SAVED_AID = "saved_video_aid"
        const val KEY_SAVED_ROOT_OPENED_FROM_PLAYER = "saved_root_opened_from_player"
    }
}
