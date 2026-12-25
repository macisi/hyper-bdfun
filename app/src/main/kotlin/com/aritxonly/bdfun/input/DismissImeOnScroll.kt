package com.aritxonly.bdfun.input

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlin.math.abs

internal fun shouldDismissImeOnPreScroll(
    isUserInput: Boolean,
    imeVisible: Boolean,
    deltaY: Float,
): Boolean = isUserInput && imeVisible && abs(deltaY) > 0.5f

/**
 * 单向滚动收起键盘：仅在软键盘已可见且用户手指拖拽列表时收起键盘并清除焦点。
 * 绝不使用双向 `imeNestedScroll()`，避免列表触底或分页加载间隙反向拉起系统键盘。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.dismissImeOnScroll(): Modifier {
    val imeVisible = rememberUpdatedState(WindowInsets.isImeVisible)
    val focus = rememberUpdatedState(LocalFocusManager.current)
    val keyboard = rememberUpdatedState(LocalSoftwareKeyboardController.current)
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (shouldDismissImeOnPreScroll(
                        isUserInput = source == NestedScrollSource.UserInput,
                        imeVisible = imeVisible.value,
                        deltaY = available.y,
                    )
                ) {
                    focus.value.clearFocus()
                    keyboard.value?.hide()
                }
                return Offset.Zero
            }
        }
    }
    return this.nestedScroll(connection)
}
