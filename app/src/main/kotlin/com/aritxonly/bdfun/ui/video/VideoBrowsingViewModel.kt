package com.aritxonly.bdfun.ui

import androidx.lifecycle.ViewModel
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingSession

internal class VideoBrowsingViewModel : ViewModel() {
    val session = VideoBrowsingSession()

    override fun onCleared() {
        session.clear()
    }
}

internal class VideoBrowsingPageActions(
    val onBack: () -> Unit,
    val onOpenRelated: (VideoItem, Boolean) -> Boolean,
    val hasPreviousVideo: Boolean,
    val isCellular: () -> Boolean,
    val onRemoveVisit: (String) -> Unit,
    val playRelatedTransition: (VideoItem, android.graphics.Rect?, Float, Boolean) -> Unit,
)
