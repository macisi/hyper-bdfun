package com.aritxonly.bdfun.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.application.PlaybackTelemetry

/** 详情页与播放器共享的实时媒体诊断/规格与模式桥接。 */
class VideoPlayerStatsBridge {
    val telemetry: MutableState<PlaybackTelemetry> = mutableStateOf(PlaybackTelemetry())
    val statsVisible: MutableState<Boolean> = mutableStateOf(false)
    val audioOnly: MutableState<Boolean> = mutableStateOf(false)
    val fallbackActive: MutableState<Boolean> = mutableStateOf(false)
    val failedSwitchPage: MutableState<com.aritxonly.bdfun.core.model.video.VideoPage?> = mutableStateOf(null)
}

/** 页面瞬时控制；真实全屏、播放、请求和互动状态由外部坐标器与各应用层容器发布。 */
class VideoDetailUiStateHolder(
    initialFullscreen: Boolean = false,
    fullscreenState: MutableState<Boolean>? = null,
) {
    /** 全屏状态优先直连 PlaybackWindowCoordinator 的单一真源；无宿主场景时回退本地状态。 */
    val fullscreen: MutableState<Boolean> = fullscreenState ?: mutableStateOf(initialFullscreen)
    val playing = mutableStateOf(false)
    val metaReady = mutableStateOf(false)
    val coinSheet = mutableStateOf(false)
    val favSheet = mutableStateOf(false)
    val aiSummarySheet = mutableStateOf(false)
    /** 非空时在播放器下方打开「发现音乐」半屏弹层，初始选中该 music_id。 */
    val bgmSheetMusicId = mutableStateOf<String?>(null)
    val halfMoreOpen = mutableStateOf(false)
    val statsBridge = VideoPlayerStatsBridge()
}
