package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File

internal class UiRegressionDriver(private val test: Instrumentation) {
    fun withActivity(type: Class<out Activity>, block: (Activity) -> Unit) =
        withActivity(Intent(test.targetContext, type), block)

    fun withActivity(intent: Intent, block: (Activity) -> Unit) {
        val activity = test.startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            block(activity)
        } finally {
            test.runOnMainSync { activity.finish() }
        }
    }

    fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 12_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        error("等待超时：$description")
    }

    fun node(label: String): AccessibilityNodeInfo {
        var result: AccessibilityNodeInfo? = null
        await("显示 $label") { find(label).also { result = it } != null }
        return checkNotNull(result)
    }

    fun find(label: String): AccessibilityNodeInfo? {
        val roots = test.uiAutomation.windows.mapNotNull { it.root } +
            listOfNotNull(test.uiAutomation.rootInActiveWindow)
        return roots.firstNotNullOfOrNull { findNode(it, label) }
    }

    private fun findNode(node: AccessibilityNodeInfo, label: String): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && (node.text?.toString() == label || node.contentDescription?.toString() == label)) {
            return node
        }
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { findNode(it, label) }?.let { return it }
        }
        return null
    }

    fun bounds(label: String): Rect = Rect().also(node(label)::getBoundsInScreen)

    fun settledBounds(vararg labels: String): List<Rect> {
        var previous = emptyList<Rect>()
        var matches = 0
        await("控件位置稳定 ${labels.joinToString()}") {
            val current = labels.mapNotNull { label -> find(label)?.let { Rect().also(it::getBoundsInScreen) } }
            matches = if (current.size == labels.size && current.none { it.isEmpty } && current == previous) matches + 1 else 0
            previous = current
            matches >= 3
        }
        return previous
    }

    fun tap(label: String) {
        val area = bounds(label)
        check(!area.isEmpty) { "控件没有点击区域：$label" }
        val down = SystemClock.uptimeMillis()
        for (eventType in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), eventType,
                area.exactCenterX(), area.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                check(test.uiAutomation.injectInputEvent(event, true)) { "点击失败：$label" }
            } finally {
                event.recycle()
            }
        }
    }

    fun back() {
        ParcelFileDescriptor.AutoCloseInputStream(test.uiAutomation.executeShellCommand("input keyevent BACK")).use {
            val output = it.readBytes().decodeToString()
            check(output.isBlank()) { "系统返回键命令失败：$output" }
        }
    }

    fun <T> screenshot(name: String? = null, sample: (Bitmap) -> T): T {
        val bitmap = checkNotNull(test.uiAutomation.takeScreenshot())
        try {
            if (name != null) File(test.targetContext.cacheDir, "ui-regression-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            return sample(bitmap)
        } finally {
            bitmap.recycle()
        }
    }
}
