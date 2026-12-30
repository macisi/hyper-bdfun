package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoItem

internal data class LibrarySearchContent(
    val title: String,
    val history: List<String>,
    val results: List<VideoItem>,
    val loading: Boolean,
    val error: String?,
    val historyEntries: Map<Pair<String, Long>, HistoryItem>,
)

internal class LibrarySearchActions(
    val onDraftChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onChooseHistory: (String) -> Unit,
    val onClearInput: () -> Unit,
    val onClearHistory: () -> Unit,
    val onBack: () -> Unit,
    val onOpenVideo: (VideoItem) -> Unit,
)
