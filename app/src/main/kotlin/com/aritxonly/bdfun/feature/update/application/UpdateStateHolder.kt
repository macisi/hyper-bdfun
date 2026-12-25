package com.aritxonly.bdfun.feature.update.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UpdateUiState(
    val checking: Boolean = false,
    val checked: Boolean = false,
    val release: UpdateRelease? = null,
    val error: String? = null,
    val releases: List<UpdateRelease> = emptyList(),
    val currentRelease: UpdateRelease? = null,
    val history: Boolean = false,
    val mirrorPrefixes: List<String> = UpdateMirrorPolicy.DEFAULT_MIRROR_PREFIXES,
    val sourceLabel: String = "",
    val downloadMode: UpdateDownloadMode = UpdateDownloadMode.AUTO_ACCELERATE,
)

class UpdateStateHolder(private val repository: UpdateRepository, private val current: AppVersion) {
    private val mutable = MutableStateFlow(UpdateUiState())
    val state = mutable.asStateFlow()

    fun showHistory(show: Boolean) {
        mutable.value = mutable.value.copy(history = show)
    }

    fun setDownloadMode(mode: UpdateDownloadMode) {
        mutable.value = mutable.value.copy(downloadMode = mode)
    }

    suspend fun check() {
        if (mutable.value.checking) return
        mutable.value = mutable.value.copy(checking = true, error = null)
        try {
            when (val result = repository.catalog()) {
                is Outcome.Success -> {
                    val catalog = result.value
                    val includePreview = current.name.startsWith("preview-")
                    mutable.value = mutable.value.copy(
                        checking = false,
                        checked = true,
                        release = latestRelease(catalog.releases, includePreview)
                            ?.takeIf { it.version.code > current.code },
                        releases = catalog.releases.sortedByDescending { it.version.code },
                        currentRelease = catalog.releases.firstOrNull { it.version.name == current.name },
                        mirrorPrefixes = catalog.mirrorPrefixes,
                        sourceLabel = catalog.sourceLabel,
                    )
                }
                is Outcome.Failure -> mutable.value = mutable.value.copy(
                    checking = false,
                    checked = true,
                    error = "无法获取更新信息，请检查网络后重试",
                )
            }
        } finally {
            mutable.value = mutable.value.copy(checking = false)
        }
    }
}
