package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.navigation.Route
import java.io.File

/** 同一台游客设备上走真实 Activity、底栏和设置弹层，验证 HyperOS 4 材质与交互。 */
internal class AdaptiveShellRegression(private val test: Instrumentation, private val mode: String) {
    fun run(interactions: Boolean, settingsMaterial: Boolean = false) {
        val failure = runCatching {
            require(mode in listOf("device", "hyper"))
            test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
            if (!settingsMaterial) check(!AppGraph.loginStatus.isLoggedIn()) { "请使用游客测试实例" }
            when {
                settingsMaterial -> verifySettingsMaterial()
                interactions -> verifyInteractions()
                else -> verifyShell()
            }
        }.exceptionOrNull()
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: adaptive shell $mode") },
        )
    }

    fun captureIcons() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val failure = runCatching {
            withActivity(SettingsActivity::class.java) {
                awaitNode("外观与显示")
                snapshot("icons-hyper-settings")
            }
            withActivity(LibraryActivity::class.java) {
                awaitMatching("收藏页") { node ->
                    node.text?.toString() in setOf("收藏", "登录后可查看收藏与历史")
                }
                snapshot("icons-hyper-toolbar")
            }
            withActivity(SettingsActivity::class.java) { activity ->
                test.runOnMainSync { showAdaptiveIconComparison(activity as SettingsActivity) }
                awaitNode("Hyper")
                snapshot("icons-comparison")
            }
        }.exceptionOrNull()
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: adaptive icons") },
        )
    }

    fun verifyPhoneHomeSegment() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val originalDark = settings.darkMode
        val originalChannels = settings.homeChannels
        val originalOrder = settings.homeChannelOrder
        val policy = com.aritxonly.bdfun.core.domain.HomeChannelPolicy
        val appearance = listOf(1 to "hyper-light", 2 to "hyper-dark")
        val failure = runCatching {
            try {
                for ((darkMode, name) in appearance) {
                    test.runOnMainSync {
                        settings.darkMode = darkMode
                        settings.homeChannels = policy.defaults
                        settings.homeChannelOrder = policy.defaultOrder
                    }
                    withActivity(MainActivity::class.java) { activity ->
                        val window = activity.windowManager.currentWindowMetrics.bounds
                        val density = activity.resources.displayMetrics.density
                        check(window.width() / density < 600)
                        val first = homeSegmentBounds("推荐")
                        val last = homeSegmentBounds("影视")
                        check((first.left - window.left) / density in 10f..24f) { "$name 首个选项：$first" }
                        check((window.right - last.right) / density in 10f..24f) { "$name 最后一个选项：$last" }
                        snapshot("home-segment-$name")
                    }
                }
            } finally {
                test.runOnMainSync {
                    settings.darkMode = originalDark
                    settings.homeChannels = originalChannels
                    settings.homeChannelOrder = originalOrder
                }
            }
        }.exceptionOrNull()
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: full-width home segment") },
        )
    }

    fun verifyScrollMaterial() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val failure = runCatching {
            withActivity(SettingsActivity::class.java) {
                click("外观与显示")
                awaitNode("主题")
                var initial = IntArray(0)
                snapshot("hyper-edge-rest") { initial = sampleSettingsBody(it) }
                val metrics = test.targetContext.resources.displayMetrics
                val x = metrics.widthPixels / 2
                val bottom = metrics.heightPixels * 3 / 4
                val top = metrics.heightPixels / 3
                test.uiAutomation.executeShellCommand("input swipe $x $bottom $x $top 480").use {
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
                }
                snapshot("hyper-edge-scrolled") {
                    check(settingsBodyDifference(initial, sampleSettingsBody(it)) > .06f) { "hyper 设置列表没有滚动" }
                }
                val toTop = awaitMatching("顶栏回顶动作") {
                    it.contentDescription?.toString() == "回到顶部" && it.isClickable
                }
                check(toTop.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                SystemClock.sleep(1000)
                awaitNode("主题")
                snapshot("hyper-edge-returned") {
                    val tolerance = kotlin.math.ceil(metrics.density).toInt()
                    val difference = (-tolerance..tolerance).minOf { dy ->
                        settingsBodyDifference(initial, sampleSettingsBody(it, dy))
                    }
                    check(difference < .03f) { "hyper 设置列表没有回顶 ($difference)" }
                }
            }
            withActivity(MessageActivity::class.java) {
                awaitNode("联系人")
                awaitNode("全部已读")
                awaitNode("更多消息操作")
                snapshot("hyper-message-toolbar")
                click("更多消息操作")
                snapshot("hyper-message-toolbar-menu")
            }
        }.exceptionOrNull()
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: scroll material") },
        )
    }

    fun verifyActionMenus() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val result = runCatching {
            withActivity(CacheActivity::class.java) {
                click("更多")
                awaitNode("回到顶部")
                snapshot("cache-menu-hyper")
                click("批量管理")
                awaitNode("取消")
            }
            withActivity(SettingsActivity::class.java) { activity ->
                val selected = java.util.concurrent.CountDownLatch(1)
                test.runOnMainSync { showVideoActionTest(activity as SettingsActivity) { selected.countDown() } }
                val card = awaitMatching("视频卡片长按") { it.isLongClickable }
                check(card.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
                awaitNode("稍后再看")
                snapshot("long-press-hyper")
                click("稍后再看")
                check(selected.await(4, java.util.concurrent.TimeUnit.SECONDS))
            }
        }
        test.finish(
            if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: action menus") },
        )
    }

    fun verifyPhotoViewer() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val image = File(test.targetContext.cacheDir, "photo-viewer@preview.png")
        val bitmap = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(45, 115, 185))
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val item = FeedItem(
            id = "0",
            author = FeedItemAuthor("bdFun", "", 0L),
            time = "",
            text = "动态详情",
            images = listOf(image.toURI().toString()),
            video = null,
            counts = FeedCounts(0, 0, 0),
        )
        val route = Route.Feed(item.id, item)
        val result = runCatching {
            withActivity(SettingsActivity::class.java) { activity ->
                val settingsActivity = activity as SettingsActivity
                val imageUri = image.toURI().toString()
                test.runOnMainSync { showPhotoTestRows(settingsActivity, imageUri) }
                click("查看评论图片 1/1")
                click("旋转图片")
                snapshot("photo-comment")
                click("关闭")
                click("查看私信图片")
                awaitNode("私信图片，可双指缩放")
                snapshot("photo-chat")
                test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                awaitNode("查看私信图片")
                for (fullscreen in listOf(false, true)) {
                    test.runOnMainSync { showPhotoTestRows(settingsActivity, imageUri, fullscreen) }
                    click("查看评论图片 1/1")
                    click("旋转图片")
                    snapshot("photo-thread-$fullscreen")
                    click("关闭")
                    awaitNode("查看评论图片 1/1")
                }
            }
            withActivity(FeedDetailActivity::class.java, route) {
                click("查看图片 1/1")
                click("旋转图片")
                snapshot("photo-viewer-hyper")
                click("关闭")
                awaitNode("查看图片 1/1")
            }
        }
        test.finish(
            if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: photo viewer") },
        )
    }

    fun verifyLiquidChrome(dockOnly: Boolean = false) {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val appearance = settings.colorStyle
        val dark = settings.darkMode
        val blur = settings.blurEnabled
        val refraction = settings.refractionEnabled
        val failure = runCatching {
            check(!AppGraph.loginStatus.isLoggedIn())
            test.runOnMainSync {
                settings.darkMode = 1
                settings.blurEnabled = true
                settings.refractionEnabled = true
                settings.colorStyle = 0
            }
            withActivity(MainActivity::class.java) {
                val from = Rect().also(awaitNode("首页")::getBoundsInScreen)
                val to = Rect().also(awaitNode("我的")::getBoundsInScreen)
                if (dockOnly) {
                    verifyDockGestures(from, to)
                    return@withActivity
                }
                snapshot("pink-home")
                val down = SystemClock.uptimeMillis()
                fun touch(action: Int, x: Float) {
                    val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, from.exactCenterY(), 0)
                    e.source = InputDevice.SOURCE_TOUCHSCREEN
                    try { check(test.uiAutomation.injectInputEvent(e, true)) } finally { e.recycle() }
                }
                touch(MotionEvent.ACTION_DOWN, from.exactCenterX())
                for (step in 1..10) {
                    SystemClock.sleep(25)
                    touch(MotionEvent.ACTION_MOVE, from.exactCenterX() + (to.exactCenterX() - from.exactCenterX()) * step / 10)
                    if (step == 5) snapshot("drag")
                }
                touch(MotionEvent.ACTION_UP, to.exactCenterX())
                awaitNode("尚未登录")
                snapshot("pink-mine") { checkTabAccent(it, to, 0xFB7299) }
                test.runOnMainSync { settings.colorStyle = 1 }
                snapshot("blue-mine") { checkTabAccent(it, to, 0x3482FF) }
                click("首页")
                awaitNode("消息")
                test.uiAutomation.waitForIdle(350, 5_000)
                click("我的")
                awaitNode("尚未登录")
            }
        }.exceptionOrNull()
        test.runOnMainSync {
            settings.colorStyle = appearance
            settings.darkMode = dark
            settings.blurEnabled = blur
            settings.refractionEnabled = refraction
        }
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: hyper dock") },
        )
    }

    private fun verifyDockGestures(home: Rect, mine: Rect) {
        val ready = File(test.targetContext.cacheDir, "dock-motion-ready")
        ready.writeText("ready")
        try {
            SystemClock.sleep(1500)
            click("我的")
            awaitNode("尚未登录")
            click("首页")
            SystemClock.sleep(350)
            awaitNode("消息")
            val density = test.targetContext.resources.displayMetrics.density
            val middle = Rect().also(awaitNode("动态")::getBoundsInScreen)
            val itemLimit = 80f * density + 1f
            check(middle.exactCenterX() - home.exactCenterX() in 1f..itemLimit)
            check(mine.exactCenterX() - middle.exactCenterX() in 1f..itemLimit) { "底栏 Tab 超出 80dp" }
            val down = SystemClock.uptimeMillis()
            val start = home.exactCenterX()
            val end = mine.exactCenterX()
            fun event(action: Int, x: Float) {
                val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, home.exactCenterY(), 0)
                e.source = InputDevice.SOURCE_TOUCHSCREEN
                try { check(test.uiAutomation.injectInputEvent(e, true)) } finally { e.recycle() }
            }
            event(MotionEvent.ACTION_DOWN, start)
            SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout().toLong() + 100)
            for (n in 1..16) {
                event(MotionEvent.ACTION_MOVE, start + (end - start) * n / 16f)
                SystemClock.sleep(32)
                if (n == 8) snapshot("motion-drag-held")
            }
            event(MotionEvent.ACTION_UP, end)
            awaitNode("尚未登录")
            snapshot("motion-settled") { checkTabAccent(it, mine, 0xFB7299) }
            click("首页")
            SystemClock.sleep(90)
            click("我的")
            awaitNode("尚未登录")
            SystemClock.sleep(500)
        } finally {
            ready.delete()
        }
    }

    private fun checkTabAccent(bitmap: Bitmap, bounds: Rect, rgb: Int) {
        val expected = android.graphics.Color.valueOf(rgb or android.graphics.Color.BLACK)
        var matched = 0
        for (y in bounds.top until bounds.bottom) for (x in bounds.left until bounds.right) {
            val pixel = bitmap.getColor(x, y)
            if (kotlin.math.abs(pixel.red() - expected.red() * .9f) < .05f &&
                kotlin.math.abs(pixel.green() - expected.green() * .9f) < .05f &&
                kotlin.math.abs(pixel.blue() - expected.blue() * .9f) < .05f
            ) {
                matched++
            }
        }
        check(matched >= 8) { "Tab 选中项未绘制当前主题色" }
    }

    private fun verifyShell() {
        withActivity(MainActivity::class.java) {
            awaitNode("我的")
            snapshot("home")
            click("我的")
            awaitNode("尚未登录")
            snapshot("mine")
        }
        withActivity(SettingsActivity::class.java) {
            awaitNode("外观与显示")
            snapshot("settings")
            click("外观与显示")
            awaitNode("色彩风格")
            snapshot("appearance")
            click("主题")
            awaitNode("深色")
            snapshot("dropdown")
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitNode("色彩风格")
        }
    }

    private fun verifyInteractions() {
        withActivity(MainActivity::class.java) {
            click("搜索")
            awaitMatching("搜索输入框") { it.isEditable }
            snapshot("search")
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            SystemClock.sleep(550)
            if (findInWindows { it.isEditable } != null) test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitNode("我的")
        }
        withActivity(SettingsActivity::class.java) {
            click("外观与显示")
            awaitNode("高级材质")
            val original = AppGraph.settings.blurEnabled
            try {
                if (original) click("高级材质")
                awaitValue(false)
                snapshot("material-disabled")
                if (original) click("高级材质")
                awaitValue(original)
            } finally {
                test.runOnMainSync { AppGraph.settings.blurEnabled = original }
            }
            val display = test.targetContext.resources.displayMetrics
            val x = display.widthPixels / 2
            val start = display.heightPixels * 3 / 4
            val end = display.heightPixels / 3
            test.uiAutomation.executeShellCommand("input swipe $x $start $x $end 450").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
            awaitNode("外观与显示")
            val deadline = SystemClock.uptimeMillis() + 4_000
            while (SystemClock.uptimeMillis() < deadline && findInWindows { it.text?.toString() == "主题与风格" } != null) {
                SystemClock.sleep(100)
            }
            check(findInWindows { it.text?.toString() == "主题与风格" } == null) { "设置列表未滚动" }
            snapshot("settings-scrolled")
        }
    }

    private fun verifySettingsMaterial() {
        val settings = AppGraph.settings
        val oldDark = settings.darkMode
        try {
            test.runOnMainSync {
                if (oldDark != 1) settings.darkMode = 1
            }
            withActivity(SettingsActivity::class.java) {
                val search = clickableBounds("搜索设置")
                val density = test.targetContext.resources.displayMetrics.density
                snapshot("settings-material-hyper") { image ->
                    checkSettingsSearchShadow(image, search, density)
                }
            }
        } finally {
            test.runOnMainSync {
                if (oldDark != 1) settings.darkMode = oldDark
            }
        }
    }

    private fun homeSegmentBounds(label: String): Rect {
        val tab = awaitMatching(label) { node ->
            node.text?.toString() == label && generateSequence(node) { it.parent }
                .any { it.isSelected || it.isClickable }
        }
        val slot = generateSequence(tab) { it.parent }.first { it.isSelected || it.isClickable }
        return Rect().also(slot::getBoundsInScreen)
    }

    private fun clickableBounds(label: String): Rect {
        var node: AccessibilityNodeInfo? = awaitNode(label)
        while (node != null) {
            if (node.isClickable) return Rect().also(node::getBoundsInScreen)
            node = node.parent
        }
        error("找不到可点击的设置控件：$label")
    }

    private fun awaitValue(value: Boolean) {
        repeat(60) {
            if (AppGraph.settings.blurEnabled == value) return
            SystemClock.sleep(50)
        }
        error("高级材质没有切换为 $value")
    }

    private fun withActivity(type: Class<out Activity>, route: Route? = null, block: (Activity) -> Unit) {
        val intent = (route?.let { com.aritxonly.bdfun.navigation.createRouteIntent(test.targetContext, it) }
            ?: Intent(test.targetContext, type)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val activity = test.startActivitySync(intent)
        try {
            if (mode != "device") test.runOnMainSync { injectShellTestTheme(activity, mode) }
            block(activity)
        } catch (failure: Throwable) {
            snapshot("failure")
            throw failure
        } finally {
            test.runOnMainSync { activity.finish() }
        }
    }

    private fun awaitNode(label: String): AccessibilityNodeInfo = awaitMatching(label) {
        it.text?.toString() == label || it.contentDescription?.toString() == label
    }

    private fun awaitMatching(description: String, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + 12_000
        while (SystemClock.uptimeMillis() < end) {
            findInWindows(match)?.let { return it }
            SystemClock.sleep(100)
        }
        error("未找到 $mode 页面的控件 $description")
    }

    private fun findInWindows(match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val roots = test.uiAutomation.windows.mapNotNull { it.root } + listOfNotNull(test.uiAutomation.rootInActiveWindow)
        return roots.firstNotNullOfOrNull { find(it, match) }
    }

    private fun find(node: AccessibilityNodeInfo, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && match(node)) return node
        for (index in 0 until node.childCount) node.getChild(index)?.let { find(it, match) }?.let { return it }
        return null
    }

    private fun click(label: String) {
        val node = awaitNode(label)
        val bounds = Rect().also(node::getBoundsInScreen)
        check(!bounds.isEmpty) { "控件没有点击区域：$label" }
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { check(test.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
        }
    }

    private fun snapshot(name: String, verify: (Bitmap) -> Unit = {}) {
        SystemClock.sleep(950)
        val bitmap = checkNotNull(test.uiAutomation.takeScreenshot())
        try {
            File(test.targetContext.cacheDir, "adaptive-$mode-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            verify(bitmap)
        } finally {
            bitmap.recycle()
        }
    }
}
