package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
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
        ui.withActivity(entry) {
            awaitActiveTab("首页", "消息")
            ui.await("开屏退出并释放点击") {
                AppGraph.homeFirstScreenReady.value && ui.find("生于澎湃，回归视频") == null
            }
            val tabs = ui.settledBounds("首页", "动态", "我的")
            check(tabs.zipWithNext().all { (left, right) -> left.right <= right.left && left.centerY() == right.centerY() }) {
                "底栏点击范围重叠或未对齐：$tabs"
            }
            ui.tap("我的")
            awaitActiveTab("我的", "尚未登录")
            // 页签选中对应目标页。返回键要等实际页面落定，才验证已切页后的行为。
            ui.settledBounds("尚未登录")
            ui.back()
            awaitActiveTab("首页", "消息")
            ui.tap("我的")
            awaitActiveTab("我的", "尚未登录")
            ui.tap("首页")
            awaitActiveTab("首页", "消息")
            ui.screenshot("home-dock") { }
        }
    }

    private fun awaitActiveTab(tab: String, marker: String) {
        ui.await("底栏选中 $tab 并显示 $marker") {
            // 点击语义在页签祖先节点，标签节点主要用于定位和触摸。
            val selected = generateSequence(ui.find(tab)) { it.parent }.any { it.isSelected }
            selected && ui.find(marker) != null
        }
    }
}
