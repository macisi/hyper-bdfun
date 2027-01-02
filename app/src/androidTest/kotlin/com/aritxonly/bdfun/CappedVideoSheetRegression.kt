package com.aritxonly.bdfun

import android.app.Instrumentation
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.ui.TeakBareTheme

/** 使用生产窗口及合集的禁模糊组合，画面和列表数据固定以验证可见范围。 */
internal class CappedVideoSheetRegression(private val test: Instrumentation, private val ui: UiRegressionDriver) {
    fun verify() {
        val settings = AppGraph.settings
        val original = settings.darkMode
        try {
            for (darkMode in listOf(1, 2)) {
                test.runOnMainSync { settings.darkMode = darkMode }
                ui.withActivity(SettingsActivity::class.java) { activity ->
                    test.runOnMainSync { (activity as SettingsActivity).setContent { CappedVideoSheetFixture() } }
                    verifySheet(darkMode)
                }
            }
        } finally {
            test.runOnMainSync { settings.darkMode = original }
        }
    }

    private fun verifySheet(darkMode: Int) {
        val player = ui.bounds(playerLabel)
        val expected = ui.screenshot { it.getPixel(player.centerX(), player.centerY()) }
        ui.tap(openLabel)
        val (title, row) = ui.settledBounds(sheetTitle, "测试分集 01")
        check(title.top >= player.bottom && row.top >= title.bottom) {
            "限高抽屉覆盖播放器或标题与列表重叠：播放器 $player，标题 $title，列表项 $row"
        }
        ui.screenshot("capped-video-sheet-$darkMode") {
            check(it.getPixel(player.centerX(), player.centerY()) == expected) { "限高抽屉压暗或覆盖了底层画面" }
            val paper = it.getPixel(row.centerX(), row.bottom + 4)
            val background = it.getPixel(player.centerX(), player.bottom + 4)
            check(paper != background) { "未观察到抽屉与底页的色阶区分" }
        }
        ui.back()
        ui.await("关闭限高抽屉") { ui.find(sheetTitle) == null && ui.find(openLabel) != null }
        ui.tap(openLabel)
        ui.node("测试分集 01")
    }
}

private const val playerLabel = "本地测试画面"
private const val openLabel = "打开测试合集"
private const val sheetTitle = "合集抽屉回归"

@Composable
private fun CappedVideoSheetFixture() {
    TeakBareTheme(AppGraph.settings) { _, _ ->
        var show by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Color(0xFF47576A))) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.27f).background(Color(0xFFB66D43))
                .semantics { contentDescription = playerLabel })
            Text(openLabel, Modifier.align(Alignment.Center).clickable { show = true }.padding(12.dp), color = Color.White)
        }
        HyperWindowBottomSheet(show = show, title = sheetTitle, onDismissRequest = { show = false },
            maxBodyHeight = 240.dp, enableWindowBlur = false) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Text("测试分集 01")
            }
        }
    }
}
