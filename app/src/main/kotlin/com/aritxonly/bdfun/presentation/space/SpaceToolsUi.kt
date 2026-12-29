package com.aritxonly.bdfun

import com.aritxonly.bdfun.openInAppWebPage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperDialogButton
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import kotlinx.coroutines.launch
import com.aritxonly.teakui.TeakMenuItem

internal class SpaceToolsUiState {
    var search by mutableStateOf(false)
    var confirmBlock by mutableStateOf(false)
    var submitted by mutableStateOf(false)
    var dynamic by mutableStateOf(false)
}

private val SpaceDangerRed = Color(0xFFE5484D)

/** 与收藏页省略号完全同一套形变菜单：按钮被吸进玻璃，菜单从按钮位置长出来。 */
@Composable
internal fun SpaceToolsMenu(runtime: SpaceScreenRuntime, chrome: SpaceChromeState) {
    val ui = chrome.tools
    val controller = runtime.controller.tools
    val state by controller.state.collectAsStateWithLifecycle()
    val content = runtime.content
    val context = LocalContext.current
    val panel = com.aritxonly.bdfun.ui.rememberSharePanel()
    TeakMorphMenuHost(chrome.morphMenu, minWidth = 168.dp, maxWidth = 216.dp, maxHeight = 420.dp) { dismiss ->
        // 分享放最上面；拉黑/举报是危险操作，统一红色。
        TeakMenuItem(text = "分享", onClick = {
            dismiss {
                panel.open("https://space.bilibili.com/${content.mid}")
            }
        })
        if (!content.isSelf) TeakMenuItem(
            text = if (state.blocked) "已拉黑" else "拉黑",
            enabled = !state.blocked && !state.blockBusy,
            contentColor = SpaceDangerRed,
            onClick = { dismiss { ui.confirmBlock = true } },
        )
        if (!content.isSelf) TeakMenuItem(
            text = "举报",
            contentColor = SpaceDangerRed,
            onClick = {
                dismiss {
                    openInAppWebPage(context, "https://www.bilibili.com/appeal/?prefid=0&mid=${content.mid}")
                }
            },
        )
    }
}

/** 拉黑确认等弹窗与菜单分开，避免形变菜单宿主被弹窗打断。 */
@Composable
internal fun SpaceToolsDialogs(
    runtime: SpaceScreenRuntime,
    chrome: SpaceChromeState,
    onBlocked: () -> Unit = {},
) {
    val ui = chrome.tools
    val controller = runtime.controller.tools
    val state by controller.state.collectAsStateWithLifecycle()
    val content = runtime.content
    val scope = runtime.scope
    HyperAlertDialog(
        show = ui.confirmBlock,
        // 无条件响应返回关闭，避免 Miuix 预测性返回将弹窗锁死在屏外。
        onDismissRequest = { ui.confirmBlock = false },
        miuixTitle = if (content.loggedIn) "拉黑此用户？" else "请先登录",
        miuixSummary = state.message ?: "拉黑后可在消息设置的黑名单中管理。",
        confirmButton = {
            HyperDialogButton(
                text = if (state.blockBusy) "处理中…" else "拉黑",
                enabled = !state.blockBusy,
                destructive = true,
                onClick = {
                    if (!content.loggedIn) {
                        ui.confirmBlock = false
                    } else {
                        scope.launch {
                            // 拉黑成功立即退出该用户主页，避免继续展示已拉黑关系。
                            if (controller.block()) {
                                ui.confirmBlock = false
                                onBlocked()
                            }
                        }
                    }
                },
            )
        },
        dismissButton = {
            HyperDialogButton(
                text = "取消",
                enabled = !state.blockBusy,
                onClick = { ui.confirmBlock = false },
            )
        },
    )
}
