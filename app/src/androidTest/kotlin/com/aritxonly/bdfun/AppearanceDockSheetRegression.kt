package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.view.WindowInsets
import com.aritxonly.bdfun.core.domain.MainNavigationPolicy
import com.aritxonly.bdfun.widget.SystemEntryRouter

/** 走真实设置和主壳。抽屉使用本地画面夹具，避免网络质量影响窗口断言。 */
internal class AppearanceDockSheetRegression(private val test: Instrumentation) {
    private val ui = UiRegressionDriver(test)

    fun run(suite: String) {
        val failure = runCatching {
            test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
            check(!AppGraph.loginStatus.isLoggedIn()) { "请使用游客测试实例" }
            when (suite) {
                "theme-switch" -> verifyThemeSwitch()
                "home-dock" -> verifyHomeDock()
                "wide-dock-insets" -> verifyWideDockInsets()
                "capped-video-sheet" -> CappedVideoSheetRegression(test, ui).verify()
                else -> error("未知测试：$suite")
            }
        }.exceptionOrNull()
        test.finish(
            if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: $suite") },
        )
    }

    private fun verifyThemeSwitch() {
        val settings = AppGraph.settings
        val original = settings.darkMode
        try {
            test.runOnMainSync { settings.darkMode = 1 }
            ui.withActivity(SettingsActivity::class.java) {
                openAppearance()
                verifyRenderedTheme(1)
                ui.tap("深色模式")
                verifyRenderedTheme(2)
            }
            ui.withActivity(SettingsActivity::class.java) {
                openAppearance()
                verifyRenderedTheme(2)
                ui.tap("浅色模式")
                verifyRenderedTheme(1)
            }
        } finally {
            test.runOnMainSync { settings.darkMode = original }
        }
    }

    private fun openAppearance() {
        ui.tap("外观与显示")
        ui.node("浅色模式")
        ui.node("深色模式")
    }

    private fun verifyRenderedTheme(mode: Int) {
        ui.await("主题模式更新为 $mode") { AppGraph.settings.darkMode == mode }
        ui.await("实际窗口切换为主题 $mode") {
            val luminance = ui.screenshot(sample = ::medianBrightness)
            if (mode == 2) luminance < 85 else luminance > 170
        }
        ui.screenshot(if (mode == 2) "theme-dark" else "theme-light") { }
    }

    private fun medianBrightness(image: Bitmap): Int {
        val samples = (1..9).flatMap { y ->
            (1..9).map { x ->
                val pixel = image.getPixel(image.width * x / 10, image.height * y / 10)
                (Color.red(pixel) * 3 + Color.green(pixel) * 6 + Color.blue(pixel)) / 10
            }
        }
        return samples.sorted()[samples.size / 2]
    }

    private fun verifyHomeDock() {
        val entry = SystemEntryRouter.mainShortcutIntent(test.targetContext, "home")
        ui.withActivity(entry) { activity ->
            awaitHomeDockReady(activity)
            val tabs = ui.settledBounds("首页", "动态", "我的")
            check(tabs.zipWithNext().all { (left, right) -> left.right <= right.left && left.centerY() == right.centerY() }) {
                "底栏点击范围重叠或未对齐：$tabs"
            }
            verifyDockInsets(activity, tabs)
            ui.tap("我的")
            awaitDockPage("我的", "尚未登录", "消息")
            // 返回键要等实际页面落定，才验证已切页后的行为。
            ui.settledBounds("尚未登录")
            ui.back()
            awaitDockPage("首页", "消息", "尚未登录")
            ui.tap("我的")
            awaitDockPage("我的", "尚未登录", "消息")
            ui.tap("首页")
            awaitDockPage("首页", "消息", "尚未登录")
            ui.screenshot("home-dock") { }
        }
    }

    private fun awaitHomeDockReady(activity: Activity) {
        awaitDockPage("首页", "消息", "尚未登录")
        ui.await("开屏退出并释放点击") {
            var ready = false
            test.runOnMainSync {
                ready = activity.hasWindowFocus() && AppGraph.mainTabRequests.pendingShortcut == null &&
                    AppGraph.homeFirstScreenReady.value
            }
            ready && ui.find("生于澎湃，回归视频") == null
        }
    }

    private fun verifyWideDockInsets() {
        val settings = AppGraph.settings
        val original = settings.wideDockAlignment
        val poses = listOf(MainNavigationPolicy.DockAlignStart, MainNavigationPolicy.DockAlignCenter, MainNavigationPolicy.DockAlignEnd)
        val entry = SystemEntryRouter.mainShortcutIntent(test.targetContext, "home")
        ui.withActivity(entry) { activity ->
            awaitHomeDockReady(activity)
            val positions = mutableListOf<Int>()
            try {
                for (pose in poses) {
                    val previous = ui.bounds("动态").centerX()
                    val changed = settings.wideDockAlignment != pose
                    test.runOnMainSync { settings.wideDockAlignment = pose }
                    if (changed) awaitDockPositionChange(previous)
                    val (home, dynamics, mine, search) = ui.settledBounds("首页", "动态", "我的", "搜索")
                    verifyDockInsets(activity, listOf(home, dynamics, mine, search))
                    positions += dynamics.centerX()
                    ui.screenshot("wide-dock-$pose") { }
                }
                check(positions.zipWithNext().all { (left, right) -> left < right }) {
                    "请在宽屏拆分底栏运行，靠左、居中、靠右应依次移动：$positions"
                }
            } finally {
                val previous = ui.find("动态")?.let { Rect().also(it::getBoundsInScreen).centerX() }
                val changed = settings.wideDockAlignment != original
                test.runOnMainSync { settings.wideDockAlignment = original }
                if (changed && previous != null) awaitDockPositionChange(previous)
            }
        }
    }

    private fun awaitDockPositionChange(previous: Int) {
        ui.await("宽屏底栏停靠位置更新") {
            ui.find("动态")?.let { node -> Rect().also(node::getBoundsInScreen).centerX() != previous } == true
        }
    }

    private fun verifyDockInsets(activity: Activity, controls: List<Rect>) {
        val safe = Rect()
        test.runOnMainSync {
            val decor = activity.window.decorView
            val insets = checkNotNull(decor.rootWindowInsets).getInsets(WindowInsets.Type.navigationBars())
            val position = IntArray(2).also(decor::getLocationOnScreen)
            safe.set(position[0] + insets.left, position[1] + insets.top,
                position[0] + decor.width - insets.right, position[1] + decor.height - insets.bottom)
        }
        check(controls.all(safe::contains)) { "系统导航栏遮挡底栏控件：安全区域=$safe，底栏=$controls" }
    }

    private fun awaitDockPage(tab: String, marker: String, previousMarker: String) {
        // 直接验证点击后的内容与上一页离场，避免横屏语义树将选中态挂在另一节点。
        try {
            ui.await("底栏 $tab 显示 $marker") {
                ui.find(tab) != null && ui.find(marker) != null && ui.find(previousMarker) == null
            }
        } catch (failure: IllegalStateException) {
            ui.screenshot("home-dock-failure") { }
            throw failure
        }
    }
}
