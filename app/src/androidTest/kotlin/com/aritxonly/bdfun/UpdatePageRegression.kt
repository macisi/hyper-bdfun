package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.update.AppVersion
import com.aritxonly.bdfun.core.domain.update.UpdateDownloadState
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.feature.update.application.UpdateUiState
import com.aritxonly.bdfun.presentation.update.UpdatePage
import com.aritxonly.bdfun.presentation.update.UpdatePageActions
import com.aritxonly.bdfun.ui.WithOfficialMiuixGlass
import com.aritxonly.teakui.TeakUITheme
import com.aritxonly.teakui.ThemeMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** 用离线版本数据复现更新页的真实文字、按钮材质和滚动边界。 */
internal class UpdatePageRegression(private val test: Instrumentation) {
    private val release = UpdateRelease(
        AppVersion("2.5.0", 20500),
        (1..18).joinToString("\n") { "更新条目 $it 优化视频播放与更新体验，适配窄屏和长文字换行" },
        "https://example.com/releases",
        "https://example.com/app.apk",
        apkSize = 12_500_000,
    )
    private val checkClicks = AtomicInteger()
    private val actions = UpdatePageActions({ checkClicks.incrementAndGet() }, {}, {}, {}, {}, {}, {}, {})

    fun run() {
        val errors = runCatching { verify() }.exceptionOrNull()
        test.finish(if (errors == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", errors?.stackTraceToString() ?: "OK: update page") })
    }

    private fun verify() {
        val intent = Intent(test.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = test.startActivitySync(intent) as SettingsActivity
        try {
            val errors = listOf(
                runCatching { verifyCheckButton(activity) },
                runCatching { verifyDownload(activity, dark = false, fontScale = 1f) },
                runCatching { verifyDownload(activity, dark = true, fontScale = 1.4f) },
            ).mapNotNull { it.exceptionOrNull()?.stackTraceToString() }
            check(errors.isEmpty()) { errors.joinToString("\n") }
        } finally {
            test.runOnMainSync { activity.finish() }
        }
    }

    private fun verifyCheckButton(activity: SettingsActivity) {
        show(activity, UpdateUiState(checked = true, currentRelease = release), UpdateDownloadState.Idle)
        val button = awaitNode { it.text?.toString() == "检查更新" }.bounds()
        val bitmap = snapshot("update-current-light")
        try {
            val fill = android.graphics.Color.valueOf(bitmap.getPixel(button.left + button.width() / 5, button.centerY())).luminance()
            val label = hyperLightColors().onPrimary.luminance()
            val contrast = (maxOf(fill, label) + .05f) / (minOf(fill, label) + .05f)
            check(contrast >= 4.5f) { "检查更新的按钮文字对比度过低：$contrast" }
        } finally {
            bitmap.recycle()
        }
        input("tap ${button.centerX()} ${button.centerY()}")
        check(checkClicks.get() == 1) { "检查更新按钮没有响应点击" }

        show(activity, UpdateUiState(checking = true, currentRelease = release), UpdateDownloadState.Idle)
        val checking = awaitNode { it.text?.toString() == "正在检查…" }.bounds()
        input("tap ${checking.centerX()} ${checking.centerY()}")
        check(checkClicks.get() == 1) { "正在检查时按钮仍响应了点击" }
    }

    private fun verifyDownload(activity: SettingsActivity, dark: Boolean, fontScale: Float) {
        show(activity, UpdateUiState(checked = true, release = release),
            UpdateDownloadState.Downloading("加速节点 · gh-proxy.com", 2_900_000, 12_500_000, 1_500_000),
            dark, fontScale)
        val footerTop = awaitNode { it.text?.toString()?.startsWith("加速节点") == true }.bounds().top
        val bottom = awaitNode { it.text?.toString() == "取消下载" }.bounds().bottom
        val notes = visibleNodes().filter { it.text?.toString()?.startsWith("更新条目") == true }
        snapshot(if (dark) "update-download-dark-large" else "update-download-light").recycle()
        check(notes.isNotEmpty() && notes.all { it.bounds().bottom <= footerTop }) {
            "下载进度与更新日志重叠，操作区顶部 $footerTop，条目底部 ${notes.map { it.bounds().bottom }}"
        }
        repeat(10) {
            if (visibleNodes().any { it.text?.toString()?.startsWith("更新条目 18 ") == true }) {
                check(awaitNode { it.text?.toString() == "取消下载" }.bounds().bottom == bottom)
                return
            }
            val x = test.targetContext.resources.displayMetrics.widthPixels / 2
            input("swipe $x ${footerTop * 4 / 5} $x ${footerTop / 4} 400")
            SystemClock.sleep(330)
        }
        error("更新日志无法滚动到最后一项")
    }

    private fun show(
        activity: SettingsActivity, state: UpdateUiState, download: UpdateDownloadState,
        dark: Boolean = false, fontScale: Float = 1f,
    ) {
        test.runOnMainSync {
            activity.setContent {
                TeakUITheme(
                    mode = ThemeMode.Hyper, dark = dark, lightColors = hyperLightColors(), darkColors = hyperDarkColors(),
                    materialColors = appMaterialColors(dark), cornerRadius = 20.dp, fontScale = fontScale,
                ) {
                    key(state.checking, state.release != null, dark) {
                        WithOfficialMiuixGlass { UpdatePage("2.5.0", state, download, actions, animationsEnabled = false) }
                    }
                }
            }
        }
        test.waitForIdleSync()
        SystemClock.sleep(450)
    }

    private fun awaitNode(predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        repeat(50) {
            visibleNodes().firstOrNull(predicate)?.let { return it }
            SystemClock.sleep(100)
        }
        error("未找到更新页控件")
    }

    private fun input(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(test.uiAutomation.executeShellCommand("input $command")).use {
            it.readBytes()
        }
        test.waitForIdleSync()
    }

    private fun visibleNodes(): List<AccessibilityNodeInfo> = buildList {
        fun visit(node: AccessibilityNodeInfo) {
            if (node.isVisibleToUser) add(node)
            for (index in 0 until node.childCount) node.getChild(index)?.let(::visit)
        }
        test.uiAutomation.rootInActiveWindow?.let(::visit)
    }

    private fun AccessibilityNodeInfo.bounds(): Rect = Rect().also(::getBoundsInScreen)

    private fun snapshot(name: String): Bitmap = checkNotNull(test.uiAutomation.takeScreenshot()).also { bitmap ->
        File(test.targetContext.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
