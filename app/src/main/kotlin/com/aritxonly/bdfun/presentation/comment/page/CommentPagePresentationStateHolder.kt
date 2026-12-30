package com.aritxonly.bdfun.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 短暂高亮状态跟随原评论组合的生命周期。 */
internal class CommentPagePresentationStateHolder {
    var highlightRpid by mutableStateOf(0L)
    /** 高亮序号；同一条评论再次定位时也要重新闪烁。 */
    var flashSeq by mutableIntStateOf(0)
}
