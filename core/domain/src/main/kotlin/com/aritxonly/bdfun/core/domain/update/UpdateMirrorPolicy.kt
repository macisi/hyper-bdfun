package com.aritxonly.bdfun.core.domain.update

enum class UpdateDownloadMode {
    AUTO_ACCELERATE,
    DIRECT_GITHUB,
}

data class UpdateDownloadCandidate(
    val label: String,
    val url: String,
    val isMirror: Boolean,
)

data class UpdateCatalog(
    val releases: List<UpdateRelease>,
    val mirrorPrefixes: List<String> = UpdateMirrorPolicy.DEFAULT_MIRROR_PREFIXES,
    val sourceLabel: String = "",
    val generatedAtMs: Long = 0L,
    val policy: UpdatePolicy = UpdatePolicy(),
)

data class UpdateManifestSource(
    val label: String,
    val url: String,
    val cacheBust: Boolean = false,
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState

    data class Probing(val candidateCount: Int) : UpdateDownloadState

    data class Downloading(
        val sourceLabel: String,
        val downloadedBytes: Long,
        val totalBytes: Long?,
        val speedBytesPerSec: Long = 0L,
    ) : UpdateDownloadState {
        val progress: Float?
            get() = totalBytes?.takeIf { it > 0L }?.let {
                (downloadedBytes.toDouble() / it.toDouble()).toFloat().coerceIn(0f, 1f)
            }
    }

    data class Verifying(val sourceLabel: String) : UpdateDownloadState

    data class ReadyToInstall(
        val version: String,
        val filePath: String,
        val sourceLabel: String,
        val verifiedSha256: Boolean,
    ) : UpdateDownloadState

    data class Failed(
        val message: String,
        val canRetryDirect: Boolean = true,
    ) : UpdateDownloadState
}

object UpdateMirrorPolicy {
    const val OFFICIAL_DOWNLOAD_PREFIX = "https://github.com/macisi/hyper-bdfun/releases/download/"
    const val RELEASE_LATEST_MANIFEST_URL =
        "https://github.com/macisi/hyper-bdfun/releases/latest/download/update-manifest.json"
    const val RAW_MANIFEST_URL =
        "https://raw.githubusercontent.com/macisi/hyper-bdfun/update-meta/update-manifest.json"

    val DEFAULT_MIRROR_PREFIXES: List<String> = listOf(
        "https://ghfast.top/",
        "https://gh-proxy.com/",
        "https://hk.gh-proxy.com/",
        "https://ghproxy.net/",
    )

    val MANIFEST_SOURCES: List<UpdateManifestSource> =
        DEFAULT_MIRROR_PREFIXES.map { prefix ->
            UpdateManifestSource(
                label = "镜像 Release · ${extractHost(prefix)}",
                url = prefix + RELEASE_LATEST_MANIFEST_URL,
                cacheBust = false,
            )
        } + listOf(
            UpdateManifestSource(
                label = "GitHub Release",
                url = RELEASE_LATEST_MANIFEST_URL,
                cacheBust = false,
            ),
        ) + DEFAULT_MIRROR_PREFIXES.map { prefix ->
            UpdateManifestSource(
                label = "镜像 Raw · ${extractHost(prefix)}",
                url = prefix + RAW_MANIFEST_URL,
                cacheBust = true,
            )
        } + listOf(
            UpdateManifestSource(
                label = "GitHub Raw",
                url = RAW_MANIFEST_URL,
                cacheBust = true,
            ),
            UpdateManifestSource(
                label = "jsDelivr Fastly",
                url = "https://fastly.jsdelivr.net/gh/macisi/hyper-bdfun@update-meta/update-manifest.json",
            ),
            UpdateManifestSource(
                label = "jsDelivr GCore",
                url = "https://gcore.jsdelivr.net/gh/macisi/hyper-bdfun@update-meta/update-manifest.json",
            ),
            UpdateManifestSource(
                label = "jsDelivr CF",
                url = "https://testingcf.jsdelivr.net/gh/macisi/hyper-bdfun@update-meta/update-manifest.json",
            ),
        )

    private val MIRROR_PREFIX_REGEX = Regex(
        "^https://[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+(?::[0-9]{1,5})?(?:/[A-Za-z0-9._~/-]*)?$"
    )
    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

    fun isOfficialApkUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.startsWith(OFFICIAL_DOWNLOAD_PREFIX)) return false
        if (!url.endsWith(".apk", ignoreCase = true)) return false
        if (url.any { it.isWhitespace() || it.code < 0x20 }) return false
        if (url.contains("..") || url.contains('?') || url.contains('#')) return false
        return true
    }

    fun normalizeMirrorPrefix(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !MIRROR_PREFIX_REGEX.matches(trimmed)) return null
        if (trimmed.contains("..")) return null
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun normalizeMirrorPrefixes(rawPrefixes: Iterable<String>): List<String> {
        val normalized = LinkedHashSet<String>()
        rawPrefixes.forEach { raw -> normalizeMirrorPrefix(raw)?.let(normalized::add) }
        return if (normalized.isEmpty()) DEFAULT_MIRROR_PREFIXES else normalized.toList()
    }

    fun normalizeSha256(raw: String?): String? {
        val candidate = raw?.trim()?.lowercase() ?: return null
        return candidate.takeIf { SHA256_REGEX.matches(it) }
    }

    fun buildDownloadCandidates(
        officialApkUrl: String?,
        mirrorPrefixes: List<String> = DEFAULT_MIRROR_PREFIXES,
        mode: UpdateDownloadMode = UpdateDownloadMode.AUTO_ACCELERATE,
    ): List<UpdateDownloadCandidate> {
        if (!isOfficialApkUrl(officialApkUrl)) return emptyList()
        val safeUrl = requireNotNull(officialApkUrl)
        val direct = UpdateDownloadCandidate(
            label = "GitHub 官方直连",
            url = safeUrl,
            isMirror = false,
        )
        if (mode == UpdateDownloadMode.DIRECT_GITHUB) return listOf(direct)
        val mirrors = normalizeMirrorPrefixes(mirrorPrefixes).map { prefix ->
            UpdateDownloadCandidate(
                label = "加速节点 · ${extractHost(prefix)}",
                url = prefix + safeUrl,
                isMirror = true,
            )
        }
        return mirrors + direct
    }

    private fun extractHost(httpsPrefix: String): String =
        httpsPrefix.removePrefix("https://").substringBefore('/').substringBefore(':')
}
