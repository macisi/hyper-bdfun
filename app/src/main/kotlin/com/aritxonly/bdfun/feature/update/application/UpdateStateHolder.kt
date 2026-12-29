package com.aritxonly.bdfun.feature.update.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UpdateForceState(
    val forced: Boolean = false,
    val message: String = "",
    val minSupportedVersion: AppVersion? = null,
)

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
    val force: UpdateForceState = UpdateForceState(),
) {
    val forced: Boolean get() = force.forced
    val forceMessage: String get() = force.message
    val minSupportedVersion: AppVersion? get() = force.minSupportedVersion
}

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
                    val evaluation = evaluateUpdate(catalog, current)
                    mutable.value = mutable.value.copy(
                        checking = false,
                        checked = true,
                        release = evaluation.release,
                        releases = catalog.releases.sortedByDescending { it.version.code },
                        currentRelease = catalog.releases.firstOrNull { it.version.name == current.name },
                        mirrorPrefixes = catalog.mirrorPrefixes,
                        sourceLabel = catalog.sourceLabel,
                        force = UpdateForceState(
                            forced = evaluation.forced,
                            message = evaluation.forceMessage,
                            minSupportedVersion = evaluation.minSupportedVersion,
                        ),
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
