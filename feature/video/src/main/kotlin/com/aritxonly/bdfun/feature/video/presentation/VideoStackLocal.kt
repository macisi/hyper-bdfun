package com.aritxonly.bdfun.ui

import androidx.compose.runtime.staticCompositionLocalOf

val LocalOpenVideoStack = staticCompositionLocalOf<(() -> Unit)?> { null }

/** 全屏更多面板等播放器子层直接打开当前视频 AI 总结面板。 */
val LocalOpenAiSummary = staticCompositionLocalOf<(() -> Unit)?> { null }

/** 半屏播放器是否已在画面下方预留独立 26dp 章节条区域。 */
val LocalInlineExternalChapterStrip = staticCompositionLocalOf { false }

/** 当前播放器截取纯净视频帧的宿主回调，由 VideoPlayerLayout 注册。 */
val LocalVideoFrameCapture = staticCompositionLocalOf<((() -> android.graphics.Bitmap?)?) -> Unit> { {} }
