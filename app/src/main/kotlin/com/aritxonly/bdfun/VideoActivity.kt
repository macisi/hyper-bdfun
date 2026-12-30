package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.playback.applyVideoExitPlayback
import com.aritxonly.bdfun.playback.handleVideoNewIntent
import com.aritxonly.bdfun.playback.isReturningToVideoPage
import com.aritxonly.bdfun.playback.logVideoExitState
import com.aritxonly.bdfun.playback.registerVideoExitBackFallback
import com.aritxonly.bdfun.playback.tryEnterBackgroundPip
import android.content.pm.ActivityInfo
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
    override val managesOrientationOnConfigurationChange = true
    override val managesEdgeToEdge = true
    internal val browsing by viewModels<com.aritxonly.bdfun.ui.VideoBrowsingViewModel>()
    internal val pipHost = com.aritxonly.bdfun.playback.VideoPipHost()
    private val pageState by lazy { AppGraph.videoPageState(lifecycleScope) }
    private val VideoPageBus get() = pageState
    private val PlayerUiState get() = pageState.playerUi
    private val VideoOrientationLock get() = pageState.orientation

    // ---- 自己监听传感器决定横竖屏 ----
    private var splitSystemBars = false
    private val windowState = com.aritxonly.bdfun.ui.VideoActivityWindowStateHolder()
    private var pipMode by windowState.pipMode
    private var multiWindowMode by windowState.multiWindowMode
    private var closingPip = false
    private var enteringPip = false

    /**
     * 统一的小窗入口：系统确认请求与配置回调之间也可能打开另一视频，提前登记并挡住重复进入。
     * 所有显式/自动/退出路径都必须走这里，避免并发调用打断系统画中画转场。
     */
    internal fun requestVideoPip(
        params: android.app.PictureInPictureParams? = pipHost.latestParams,
    ): Boolean {
        if (isFinishing || isDestroyed || closingPip) return false
        if (enteringPip || isInPictureInPictureMode) return true
        enteringPip = true
        val accepted = runCatching {
            enterPictureInPictureMode(params ?: com.aritxonly.bdfun.playback.buildFallbackVideoPipParams(this))
        }.getOrDefault(false)
        if (!accepted) enteringPip = false
        if (accepted && enteringPip && !closingPip) registerPip()
        return accepted
    }

    private fun registerPip() = AppGraph.pictureInPicturePages.enter(this) {
        closePictureInPicturePage(removeTask = false)
    }

    private fun syncVideoSystemBars(split: Boolean = splitSystemBars) {
        splitSystemBars = split
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = split && !usesDarkPageTheme()
    }

    private val orientationTracker by lazy {
        com.aritxonly.bdfun.playback.VideoOrientationTracker(
            activity = this,
            isFullscreen = { PlayerUiState.fullscreen },
            isOrientationLocked = { VideoOrientationLock.locked },
            isPortraitVideo = { PlayerUiState.portraitVideo },
            portraitVideoFullscreenPortrait = { AppGraph.settings.portraitVideoFullscreenPortrait },
            autoRotateAllowed = ::autoRotateAllowed,
            onEnterPortraitFullscreen = { PlayerUiState.requestSensorFullscreen() },
        )
    }

    private fun autoRotateAllowed(): Boolean =
        AppGraph.settings.autoRotate && !orientationTracker.isSystemRotationLocked()

    /** 是不是我们刚为了「转屏进全屏」写下的横屏朝向：Compose 置上 fullscreen 之前不要被 idle 锁回去。 */
    private fun autoLandscapePending(): Boolean =
        !PlayerUiState.fullscreen &&
            (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ||
                requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)

    private fun startOrientationTracking() = orientationTracker.start()

    private fun stopOrientationTracking() = orientationTracker.stop()

    override fun onResume() {
        VideoPageBus.pauseOtherPages(this)
        super.onResume()
        // 从后台/相关推荐返回：只有此前是自动暂停的才续播，用户手动暂停不会被恢复。
        VideoPageBus.resumeIfPending()
        com.aritxonly.bdfun.ui.BackgroundPlayback.stopKeepAlive()
        // Split panes use the page theme under system bars; stacked/fullscreen video uses light icons.
        runCatching { syncVideoSystemBars() }
        // 回前台重新读一次系统方向锁（用户可能刚在快捷开关里改过）；之后交给 ContentObserver。
        orientationTracker.refreshSystemRotationLock()
        if (!PlayerUiState.fullscreen && !autoLandscapePending() && !isInMultiWindowMode) applyIdleOrientation()
        if (autoRotateAllowed()) startOrientationTracking() else stopOrientationTracking()
    }

    override fun onPause() {
        window.releaseWindowBrightness()
        // 在窗口仍可见的 onPause 启动，避免等 onStop 后触发后台启动限制。
        val background = com.aritxonly.bdfun.ui.BackgroundPlayback
        val playback = background.state.value
        if (com.aritxonly.bdfun.core.domain.shouldKeepPlaybackAlive(
                AppGraph.settings.backgroundPlay, playback.active, playback.playback.playWhenReady)) {
            background.startKeepAlive(this)
        }
        super.onPause()
        stopOrientationTracking()
    }

    /** 退出视频：若设置选择「画中画」，先进入系统画中画；否则正常关闭并交给唱片。 */
    private fun exitVideoPage() = applyVideoExitPlayback { VideoPageBus.pauseFor(this) }

    /** 后台播放开启「默认画中画」时，用户离开 App 自动进画中画；退出视频页不触发。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        tryEnterBackgroundPip()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        multiWindowMode = isInMultiWindowMode
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        window.releaseWindowBrightness()
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        enteringPip = false
        if (closingPip || isFinishing || isDestroyed) return
        pipMode = isInPictureInPictureMode
        val pages = AppGraph.pictureInPicturePages
        if (isInPictureInPictureMode) {
            registerPip()
            return
        }
        pages.exit(this)
        // 离开画中画时页面已 stop：用户点了小窗的关闭（展开回全屏时页面仍是 STARTED）。
        // 关闭小窗应当停止播放并移除小窗所在的独立任务，而不是让它在后台继续响。
        if (lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) {
            closePictureInPicturePage(removeTask = true)
        }
    }

    /**
     * 关闭画中画页面：先取消离开时登记的唱片交接并暂停，再结束页面。
     * 不取消交接的话，页面销毁时播放器会被交给唱片，声音继续（关闭小窗后仍在播 / 与新视频叠在一起）。
     * 被新视频页替换时不能连任务一起移除，也不能让旧页面的返回转场覆盖新页面的一镜到底。
     */
    internal fun pauseForExit() {
        logVideoExitState("pauseForExit")
        com.aritxonly.bdfun.ui.BackgroundPlayback.cancelHandOff()
        VideoPageBus.pauseFor(this)
    }

    private fun closePictureInPicturePage(removeTask: Boolean) {
        if (closingPip || isFinishing || isDestroyed) return
        closingPip = true
        AppGraph.pictureInPicturePages.exit(this)
        val background = com.aritxonly.bdfun.ui.BackgroundPlayback
        // 新视频页可能已经登记了交接；旧小窗只取消自己的，避免把新页面的播放交接一起清掉。
        if (background.ownsForeground(this)) background.cancelHandOff()
        try {
            logVideoExitState("closePictureInPicturePage")
            VideoPageBus.pauseFor(this)
        } finally {
            if (removeTask) finishAndRemoveTask() else finishWithoutVendorTransition()
        }
    }

    override fun onStop() {
        // 后台播放可保留播放器组合，窗口不可见时仍需归还亮度。
        window.releaseWindowBrightness()
        // 不可见不等于退出视频页；Home、锁屏与隐藏画中画由后台播放设置控制。
        val willPause = !closingPip && com.aritxonly.bdfun.core.domain.shouldPauseForVideoPageExit(
            !AppGraph.settings.continueAfterVideoExit, isFinishing, isChangingConfigurations)
        logVideoExitState("onStop willPause=$willPause")
        if (willPause) {
            pauseForExit()
        }
        super.onStop()
    }

    @androidx.annotation.RequiresApi(37)
    override fun onHandoffActivityDataRequested(
        requestInfo: android.app.HandoffActivityDataRequestInfo,
    ): android.app.HandoffActivityData? {
        val current = browsing.stateHolder.state.value.current?.video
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
        val currentBvid = VideoPageBus.currentBvid.ifBlank { browsing.stateHolder.state.value.current?.video?.bvid.orEmpty() }
        val currentAid = VideoPageBus.aid.takeIf { it > 0L } ?: browsing.stateHolder.state.value.current?.video?.aid ?: 0L
        if (currentBvid.isNotBlank()) outState.putString(KEY_SAVED_BVID, currentBvid)
        if (currentAid > 0L) outState.putLong(KEY_SAVED_AID, currentAid)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (isFinishing) discardTransitionParents()
        AppGraph.pictureInPicturePages.exit(this)
        // 会话内切片保留视频缓存，退出页面时关闭当前缓存句柄。
        pageState.readCache.close(if (isFinishing) VideoPageBus.currentBvid else null)
        super.onDestroy()
    }

    internal var activeBackHandler: (() -> Unit)? = null

    override fun onNewIntent(intent: android.content.Intent) {
        val prev = this.intent; super.onNewIntent(intent); setIntent(intent)
        handleVideoNewIntent(intent, prev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) runCatching { syncVideoSystemBars() }
    }

    override fun onFoldPostureChanged() {
        if (!PlayerUiState.fullscreen && !autoLandscapePending() && !isInMultiWindowMode) applyIdleOrientation()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // 刚为「转屏进全屏」请求的横屏：Compose 侧会在这一帧把 fullscreen 置上，
        // 不能在这里又用 idle 竖屏把它锁回去（否则转过去立刻弹回，看起来就是"转不动"）。
        if (!PlayerUiState.fullscreen && !autoLandscapePending() && !isInMultiWindowMode) applyIdleOrientation(newConfig)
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
            browsing.stateHolder.restore(it.snapshot)
            browsing.transitionParent = it.transitionParent
            browsing.transitionChildKey = it.snapshot.current?.key
        }
        val intentRoute = com.aritxonly.bdfun.handoff.resolveVideoHandoffRoute(intent, readRouteIntent(intent) as? com.aritxonly.bdfun.core.navigation.Route.Video)
        val capsuleTarget = com.aritxonly.bdfun.ui.BackgroundPlaybackService.resolveLiveCapsuleRoute(intent, intentRoute)
        if (capsuleTarget is com.aritxonly.bdfun.ui.LiveCapsuleTarget.Live) {
            startActivity(
                android.content.Intent(this, LiveRoomActivity::class.java)
                    .putExtra(LiveRoomActivity.EXTRA_ROOM_ID, capsuleTarget.roomId),
            )
            finish()
            return
        }
        val rawRoute = (capsuleTarget as com.aritxonly.bdfun.ui.LiveCapsuleTarget.Video).route
        val (route, requestedBvid, requestedAid) = resolveInitialVideoTarget(rawRoute, savedInstanceState)
        // 同一视频从后台唱片点回时保留存活播放器交由 VideoPlayerEntry 无损回收；其它视频仍先停旧声。
        if (!com.aritxonly.bdfun.ui.BackgroundPlayback.matchesDetachedVideo(requestedBvid.orEmpty())) com.aritxonly.bdfun.ui.BackgroundPlayback.stopDetached()
        // 同理：旧视频页若还在画中画小窗里，新视频页打开时把它关掉。
        AppGraph.pictureInPicturePages.closeOthers(this)
        applyVideoEdgeToEdge()
        if (!AppGraph.settings.notifAsked) {
            val granted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                AppGraph.settings.notifAsked = true
                runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001) }
            }
        }
        val isLoggedIn = AppGraph.loginStatus::isLoggedIn
        val settings = AppGraph.settings
        if (this !is PortraitFeedActivity && route?.snapshot == null && requestedBvid.isNullOrBlank() && requestedAid <= 0L) {
            finishForMissingRoute("视频标识")
            return
        }
        setContent {
            com.aritxonly.bdfun.ui.PhotoViewerRoot(animationsEnabled = settings.animationsEnabled) {
            val morphMenu = androidx.compose.runtime.remember {
                com.aritxonly.teakui.navigation.TeakMorphMenuController()
            }
            // 相关推荐复用搜索结果的视频行，也走同一套省略号/长按形变菜单。
            // 处理器必须在 LocalTeakMorphMenu 提供之后创建，否则读不到宿主、省略号不会出现。
            androidx.compose.runtime.CompositionLocalProvider(LocalVideoPageState provides pageState,
                com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings provides settings,
                com.aritxonly.teakui.navigation.LocalTeakMorphMenu provides morphMenu,
                com.aritxonly.bdfun.ui.LocalRichTextDependencies provides AppGraph.richTextDependencies,
                com.aritxonly.bdfun.ui.LocalVideoExitLogger provides pageState.dependencies.log) {
            val videoMorph = com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler(
                com.aritxonly.bdfun.ui.rememberRelatedVideoMorphItems(),
            )
            androidx.compose.runtime.CompositionLocalProvider(
                com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu provides videoMorph,
            ) {
            androidx.compose.foundation.layout.Box {
            com.aritxonly.bdfun.ui.VideoActivityContent(isLoggedIn, settings, route, requestedBvid, requestedAid, pipMode,
                com.aritxonly.bdfun.ui.VideoActivityHostActions(
                    onBack = ::exitVideoPage,
                    finish = ::finish,
                    applyStatusBarStyle = { applyVideoEdgeToEdge() },
                    resyncSystemBars = { syncVideoSystemBars() },
                    syncSystemBars = { syncVideoSystemBars(it) },
                    openVideo = { navigateToVideo(this@VideoActivity, it) },
                    openedFromVideoPage = { isReturningToVideoPage() },
                    hasWindow = { window != null },
                    isCellular = { AppGraph.networkSource.isCellular() },
                ), browsing.stateHolder, multiWindowMode = multiWindowMode)
            }
            }
            }
            }
        }
    }

    private fun resolveInitialVideoTarget(
        rawRoute: com.aritxonly.bdfun.core.navigation.Route.Video?,
        savedInstanceState: Bundle?,
    ): Triple<com.aritxonly.bdfun.core.navigation.Route.Video?, String?, Long> {
        val handoffVideo = browsing.stateHolder.state.value.current?.video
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
                fromVideoPage = rawRoute?.fromVideoPage == true,
            )
        } else {
            rawRoute
        }
        return Triple(route, requestedBvid, requestedAid)
    }

    private companion object {
        const val KEY_SAVED_BVID = "saved_video_bvid"
        const val KEY_SAVED_AID = "saved_video_aid"
    }
}
