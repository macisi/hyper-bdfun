package com.aritxonly.bdfun.infra.bili.update

import com.aritxonly.bdfun.core.domain.update.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

internal fun parseUpdateManifest(rawJson: String, sourceLabel: String): UpdateCatalog {
    val root = JSONObject(rawJson)
    val mirrorsJson = root.optJSONArray("mirrorPrefixes") ?: JSONArray()
    val rawMirrors = (0 until mirrorsJson.length()).mapNotNull { idx ->
        mirrorsJson.optString(idx).takeIf { it.isNotBlank() }
    }
    val mirrorPrefixes = UpdateMirrorPolicy.normalizeMirrorPrefixes(rawMirrors)
    val releasesJson = root.optJSONArray("releases") ?: JSONArray()
    val releases = (0 until releasesJson.length()).mapNotNull { idx ->
        manifestRelease(releasesJson.optJSONObject(idx))
    }.sortedByDescending { it.version.code }
    return UpdateCatalog(
        releases = releases,
        mirrorPrefixes = mirrorPrefixes,
        sourceLabel = sourceLabel,
        generatedAtMs = parseIsoInstantMs(root.optString("generatedAt")),
        policy = parseUpdatePolicy(root),
    )
}

private fun parseUpdatePolicy(root: JSONObject): UpdatePolicy {
    val rawMin = if (root.isNull("minSupportedVersion")) "" else root.optString("minSupportedVersion").trim()
    val rawCode = root.optInt("minSupportedVersionCode", -1)
    val minVersion = when {
        rawMin.isNotEmpty() -> AppVersion.parse(rawMin)
            ?: rawCode.takeIf { it > 0 }?.let { AppVersion(rawMin.removePrefix("v"), it) }
        rawCode > 0 -> AppVersion(rawCode.toString(), rawCode)
        else -> null
    }
    val message = if (root.isNull("forceUpdateMessage")) "" else root.optString("forceUpdateMessage").trim()
    return UpdatePolicy(
        minSupportedVersion = minVersion,
        forceUpdateMessage = message,
    )
}

private fun parseIsoInstantMs(raw: String): Long {
    val text = raw.trim()
    if (text.isEmpty()) return 0L
    return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        .getOrElse { runCatching { Instant.parse(text).toEpochMilli() }.getOrDefault(0L) }
}

private fun manifestRelease(item: JSONObject?): UpdateRelease? {
    if (item == null) return null
    val rawTag = item.optString("tag").ifBlank { item.optString("version") }.trim()
    if (rawTag.isEmpty()) return null
    val version = AppVersion.parse(rawTag) ?: AppVersion(rawTag.removePrefix("v"), -1)
    val apk = item.optString("apkUrl").takeIf { UpdateMirrorPolicy.isOfficialApkUrl(it) }
    val sha256 = UpdateMirrorPolicy.normalizeSha256(item.optString("sha256"))
    val apkSize = item.optLong("apkSize", -1L).takeIf { it > 0L }
    val prerelease = item.optBoolean("prerelease", false) || version.name.startsWith("preview-")
    return UpdateRelease(
        version = version,
        notes = item.optString("notes"),
        page = item.optString("pageUrl"),
        apk = apk,
        prerelease = prerelease,
        sha256 = sha256,
        apkSize = apkSize,
    )
}
