package com.aritxonly.bdfun

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.createRouteIntent
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.textclassifier.TextClassifier
import com.aritxonly.bdfun.input.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.presentation.update.StartupUpdateDialog
import kotlinx.coroutines.flow.MutableStateFlow
import com.aritxonly.bdfun.data.SettingsStore
import kotlinx.coroutines.launch

class MainActivity : BdFunActivity() {
    private lateinit var settings: SettingsStore
    private val startupUpdate = MutableStateFlow<UpdateRelease?>(null)

    private val incomingLinksLazy = lazy(LazyThreadSafetyMode.NONE) { AppGraph.incomingVideoLinks() }
    private val incomingLinks get() = incomingLinksLazy.value

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val hasExternalPayload = intent?.data != null || intent?.getStringExtra(Intent.EXTRA_TEXT) != null
        val isSystemEntry = com.aritxonly.bdfun.widget.SystemEntryRouter.isSystemEntryIntent(intent)
        if (handleNonRootEntryIfNeeded(hasExternalPayload, isSystemEntry)) return
        settings = AppGraph.settings
        if (savedInstanceState == null &&
            shouldLaunchOnboarding(settings.onboardingAcked, hasExternalPayload, isSystemEntry)
        ) {
            startActivity(createRouteIntent(this, Route.Terms(replay = false)))
            finish()
            return
        }
        // App 内深浅色不一定跟随系统：首帧窗口背景按用户设置先铺好，避免深色模式闪白。
        runCatching {
            val dark = when (settings.darkMode) {
                1 -> false
                2 -> true
                else -> resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    if (dark) 0xFF000000.toInt() else 0xFFF3F3F3.toInt(),
                ),
            )
        }
        // 信息流 120Hz 投票随前后台生命周期切换：后台时归零，避免透明 VideoActivity 下残留 120Hz 投票。
        // 自动 CDN 测速只在用户打开 CDN 选择框时进行（与 PiliPlus 一致），
        // 冷启动不再静默下载十几个节点的测速样本。
        runStartupEntryFlow(savedInstanceState, intent)
        setContent {
            val splashDark = when (settings.darkMode) {
                1 -> false
                2 -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            val morphMenu = androidx.compose.runtime.remember {
                com.aritxonly.teakui.navigation.TeakMorphMenuController()
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.aritxonly.teakui.navigation.LocalTeakMorphMenu provides morphMenu,
            ) {
                // 必须在菜单控制器的 CompositionLocal 内创建处理器。
                val videoMorph = com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler(
                    com.aritxonly.bdfun.ui.rememberVideoShareMorphItems(),
                )
                androidx.compose.runtime.CompositionLocalProvider(
                    com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu provides videoMorph,
                ) {
            // 图片查看器挂在窗口最外层，才能盖住底栏、顶栏和状态栏（和 Telegram 一致）。
            com.aritxonly.bdfun.ui.PhotoViewerRoot(animationsEnabled = settings.animationsEnabled) {
                androidx.compose.foundation.layout.Box {
                    BdFunApp(settings = settings) {
                        com.aritxonly.teakui.navigation.TeakMorphMenuOverlay(morphMenu)
                        val release by startupUpdate.collectAsStateWithLifecycle()
                        StartupUpdateDialog(
                            release = release,
                            onDismiss = { startupUpdate.value = null },
                            onOpenUpdate = { startActivity(createRouteIntent(this@MainActivity, Route.Update())) },
                        )
                    }
                    BdFunSplash(settings, splashDark, AppGraph.homeFirstScreenReady)
                }
            }
            }
            }
        }
        installScrollToTopDispatcher()
    }

    private fun handleNonRootEntryIfNeeded(
        hasExternalPayload: Boolean,
        isSystemEntry: Boolean,
    ): Boolean {
        val isLauncherIntent =
            intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        val isBroughtToFront = ((intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) != 0
        val alreadyRetargeted = intent?.getBooleanExtra(EXTRA_RETARGETED_TO_ROOT, false) == true
        return when (
            resolveMainEntryAction(
                isTaskRoot = isTaskRoot,
                isLauncherIntent = isLauncherIntent,
                isBroughtToFront = isBroughtToFront,
                hasExternalPayload = hasExternalPayload,
                isSystemEntry = isSystemEntry,
                alreadyRetargeted = alreadyRetargeted,
            )
        ) {
            MainEntryAction.FinishDuplicateLauncher -> {
                finish()
                true
            }
            MainEntryAction.RetargetToRoot -> {
                val forward = (intent?.let(::Intent) ?: Intent()).apply {
                    setClass(this@MainActivity, MainActivity::class.java)
                    putExtra(EXTRA_RETARGETED_TO_ROOT, true)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                }
                startActivity(forward)
                finish()
                true
            }
            MainEntryAction.Proceed -> false
        }
    }

    /**
     * 垫一个透明全屏 ViewGroup 承接 MIUI 的系统回顶：状态栏点击本身进不了应用，
     * 但 MIUI 会在窗口里找满足条件的可滚动 ViewGroup 调 scroll 方法。
     */
    private fun installScrollToTopDispatcher() {
        val content = findViewById<android.view.ViewGroup>(android.R.id.content) ?: return
        if (content.findViewWithTag<android.view.View>(SCROLL_TO_TOP_DISPATCHER_TAG) != null) return
        val dispatcher = ScrollToTopDispatcherGroup(this).apply { tag = SCROLL_TO_TOP_DISPATCHER_TAG }
        content.addView(
            dispatcher,
            0,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    private fun runStartupEntryFlow(savedInstanceState: Bundle?, intent: Intent?) {
        val cachedForce = UpdateEnforcementStore.readActive(this)
        if (cachedForce != null) {
            openForcedUpdatePage(cachedForce.message)
            return
        }
        if (savedInstanceState == null) {
            checkUpdateOnStartup(
                onOptionalUpdate = { startupUpdate.value = it },
                onForcedUpdate = { openForcedUpdatePage(it.forceMessage) },
            )
        }
        handleIntent(intent)
        maybeEnterPortraitOnColdStart(savedInstanceState, intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        updateFeedPreferredRefreshRate(active = true)
        UpdateEnforcementStore.readActive(this)?.let {
            openForcedUpdatePage(it.message)
            return
        }
        AppGraph.refreshRemoteSettings()
        // 只在这次进程的第一次前台读取剪贴板：旋转重建、从视频页返回都不再重复弹跳转。
        if (!clipboardChecked) {
            clipboardChecked = true
            handleClipboard()
        }
    }

    override fun onPause() {
        updateFeedPreferredRefreshRate(active = false)
        super.onPause()
    }

    private fun updateFeedPreferredRefreshRate(active: Boolean) {
        if (com.aritxonly.bdfun.core.domain.isTabletDevice(resources.configuration.smallestScreenWidthDp)) return
        val target = if (active) com.aritxonly.bdfun.core.domain.DEFAULT_FEED_REFRESH_RATE.toFloat() else 0f
        if (window.attributes.preferredRefreshRate != target) {
            window.attributes = window.attributes.apply { preferredRefreshRate = target }
        }
    }

    /**
     * 「首次启动自动进入竖屏模式」：冷启动直接把竖屏信息流盖在首页之上。
     * 首页仍在栈底，退出竖屏就回到首页；只在这个进程第一次创建时触发一次，
     * 旋转重建、从竖屏返回、带外部链接启动都不会再自动进入。
     */
    private fun maybeEnterPortraitOnColdStart(savedInstanceState: Bundle?, intent: Intent?) {
        if (savedInstanceState != null || portraitLaunched || !settings.launchPortraitFeed) return
        // 竖屏模式被屏蔽时，冷启动也不再进入（连带不创建竖屏信息流）。
        if (settings.portraitModeDisabled) return
        val external = intent?.data != null ||
            intent?.getStringExtra(Intent.EXTRA_TEXT) != null ||
            com.aritxonly.bdfun.widget.SystemEntryRouter.isSystemEntryIntent(intent)
        if (external) return
        portraitLaunched = true
        startActivity(Intent(this, PortraitFeedActivity::class.java))
    }

    private fun handleIntent(intent: Intent?) {
        if (com.aritxonly.bdfun.widget.SystemEntryRouter.handle(this, intent)) return
        val raw = intent?.data?.toString()
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: return
        openLink(raw)
    }

    private fun handleClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val desc = cm.primaryClipDescription ?: return
        val hasTextMime = desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
            desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
        val isSensitive = desc.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
        val classificationComplete = desc.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE
        val urlConfidence = if (classificationComplete) {
            desc.getConfidenceScore(TextClassifier.TYPE_URL)
        } else {
            1f
        }
        if (!shouldInspectClipboardDescription(hasTextMime, isSensitive, classificationComplete, urlConfidence)) {
            return
        }
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        if (tryOpenTopicLink(text, fromClipboard = true)) return
        incomingLinks.clipboard(text)?.let(::openLink)
    }

    private fun openLink(text: String) {
        if (tryOpenTopicLink(text, fromClipboard = false)) return
        incomingLinks.begin(text)?.let(::openLink)
    }

    private fun tryOpenTopicLink(text: String, fromClipboard: Boolean): Boolean {
        if (text.isBlank()) return false
        if (fromClipboard) {
            if (text == lastTopicClipboard) return false
            lastTopicClipboard = text
        }
        val target = com.aritxonly.bdfun.core.domain.parseTopicLink(text) ?: return false
        if (text == lastHandledTopicLink) return true
        lastHandledTopicLink = text
        startActivity(
            createRouteIntent(
                this@MainActivity,
                com.aritxonly.bdfun.core.navigation.Route.Topic(target.topicId, target.topicName),
            ),
        )
        return true
    }

    private fun openLink(request: com.aritxonly.bdfun.core.application.PendingVideoLink) {
        lifecycleScope.launch {
            val route = incomingLinks.resolve(request) ?: return@launch
            startActivity(createRouteIntent(this@MainActivity, route))
        }
    }

    override fun onDestroy() {
        if (incomingLinksLazy.isInitialized()) incomingLinks.close()
        super.onDestroy()
    }

    private var lastHandledTopicLink: String = ""
    private var lastTopicClipboard: String = ""

    private companion object {
        private const val EXTRA_RETARGETED_TO_ROOT = "com.aritxonly.bdfun.RETARGETED_TO_ROOT"
        /** 进程级：Activity 旋转重建不重复读剪贴板；进程重启后重新检查一次。 */
        var clipboardChecked = false
        /** 进程级：自动进入竖屏只做一次，退出竖屏回首页后不再弹回来。 */
        var portraitLaunched = false
    }
}

/** 开屏遮住首页加载过程，等缓存可用或首个当前请求真正结束（成功、空结果或失败）后再退出。 */
@androidx.compose.runtime.Composable
private fun BdFunSplash(
    settings: SettingsStore,
    dark: Boolean,
    readyFlow: kotlinx.coroutines.flow.StateFlow<Boolean>,
) {
    val ready by readyFlow.collectAsStateWithLifecycle()
    com.aritxonly.bdfun.ui.SplashWallpaper(settings.splashWallpaper, dark = dark, ready = ready)
}

internal fun shouldInspectClipboardDescription(
    hasTextMime: Boolean,
    isSensitive: Boolean,
    classificationComplete: Boolean,
    urlConfidence: Float,
): Boolean {
    if (!hasTextMime || isSensitive) return false
    if (classificationComplete && urlConfidence <= 0f) return false
    return true
}

internal fun shouldLaunchOnboarding(
    onboardingAcked: Boolean,
    hasExternalPayload: Boolean,
    isSystemEntry: Boolean,
): Boolean = !onboardingAcked && !hasExternalPayload && !isSystemEntry

internal enum class MainEntryAction {
    Proceed,
    FinishDuplicateLauncher,
    RetargetToRoot,
}

internal fun resolveMainEntryAction(
    isTaskRoot: Boolean,
    isLauncherIntent: Boolean,
    isBroughtToFront: Boolean,
    hasExternalPayload: Boolean,
    isSystemEntry: Boolean,
    alreadyRetargeted: Boolean,
): MainEntryAction {
    if (isTaskRoot) return MainEntryAction.Proceed
    if ((isLauncherIntent || isBroughtToFront) && !hasExternalPayload && !isSystemEntry) {
        return MainEntryAction.FinishDuplicateLauncher
    }
    return if (alreadyRetargeted) MainEntryAction.Proceed else MainEntryAction.RetargetToRoot
}
