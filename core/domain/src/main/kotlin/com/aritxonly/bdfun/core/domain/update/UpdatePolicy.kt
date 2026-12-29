package com.aritxonly.bdfun.core.domain.update

const val DEFAULT_FORCE_UPDATE_MESSAGE = "当前版本已不再受支持，请更新至最新版本以继续使用。"

data class UpdatePolicy(
    val minSupportedVersion: AppVersion? = null,
    val forceUpdateMessage: String = "",
)

data class UpdateEvaluation(
    val release: UpdateRelease?,
    val forced: Boolean,
    val minSupportedVersion: AppVersion?,
    val forceMessage: String,
)

/**
 * 统一判定普通更新与强制更新：
 * - 使用最低支持版本 minSupportedVersion（而非单版本 boolean）保证跨版本升级不漏拦；
 * - 仅当存在 >= minSupportedVersion 的可用发布包/发布页时才触发强制更新，避免误配自锁。
 */
fun evaluateUpdate(catalog: UpdateCatalog, current: AppVersion): UpdateEvaluation {
    val includePreview = current.name.startsWith("preview-")
    val candidate = latestRelease(catalog.releases, includePreview)
    val availableUpdate = candidate?.takeIf { it.version.code > current.code }
    val minSupported = catalog.policy.minSupportedVersion?.takeIf { it.code > 0 }
    val canUpgradeToSupported = candidate != null &&
        minSupported != null &&
        candidate.version.code >= minSupported.code &&
        (candidate.apk != null || candidate.page.isNotBlank())
    val forced = minSupported != null && current.code < minSupported.code && canUpgradeToSupported
    val message = catalog.policy.forceUpdateMessage.trim().ifBlank { DEFAULT_FORCE_UPDATE_MESSAGE }
    return UpdateEvaluation(
        release = availableUpdate,
        forced = forced,
        minSupportedVersion = minSupported,
        forceMessage = if (forced) message else "",
    )
}
