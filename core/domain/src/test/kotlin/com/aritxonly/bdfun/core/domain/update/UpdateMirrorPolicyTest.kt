package com.aritxonly.bdfun.core.domain.update

import org.junit.Assert.*
import org.junit.Test

class UpdateMirrorPolicyTest {
    private val validApk = "https://github.com/macisi/hyper-bdfun/releases/download/v2.1.0/hyper-bdfun-v2.1.0.apk"

    @Test fun validatesOfficialApkUrlsStrictly() {
        assertTrue(UpdateMirrorPolicy.isOfficialApkUrl(validApk))
        assertFalse(UpdateMirrorPolicy.isOfficialApkUrl(null))
        assertFalse(UpdateMirrorPolicy.isOfficialApkUrl("https://github.com/QxTeak/bdFun/releases/download/v2.1.0/app.apk"))
        assertFalse(UpdateMirrorPolicy.isOfficialApkUrl("https://github.com/macisi/hyper-bdfun/releases/download/v2.1.0/SHA256SUMS.txt"))
        assertFalse(UpdateMirrorPolicy.isOfficialApkUrl("$validApk?evil=1"))
        assertFalse(UpdateMirrorPolicy.isOfficialApkUrl("https://github.com/macisi/hyper-bdfun/releases/download/../evil.apk"))
    }

    @Test fun filtersUnsafeMirrorPrefixesAndDeduplicates() {
        val prefixes = UpdateMirrorPolicy.normalizeMirrorPrefixes(listOf(
            "https://ghfast.top",
            "http://insecure.example.com/",
            "https://user@evil.example.com/",
            "https://gh-proxy.com/?a=1",
            "https://ghfast.top/",
            "https://hk.gh-proxy.com/proxy",
        ))
        assertEquals(listOf("https://ghfast.top/", "https://hk.gh-proxy.com/proxy/"), prefixes)
    }

    @Test fun buildsMirrorThenDirectCandidatesInAutoMode() {
        val candidates = UpdateMirrorPolicy.buildDownloadCandidates(
            officialApkUrl = validApk,
            mirrorPrefixes = listOf("https://ghfast.top/", "https://gh-proxy.com"),
            mode = UpdateDownloadMode.AUTO_ACCELERATE,
        )
        assertEquals(3, candidates.size)
        assertEquals("https://ghfast.top/$validApk", candidates[0].url)
        assertTrue(candidates[0].isMirror)
        assertEquals("加速节点 · ghfast.top", candidates[0].label)
        assertEquals("https://gh-proxy.com/$validApk", candidates[1].url)
        assertEquals(validApk, candidates[2].url)
        assertFalse(candidates[2].isMirror)
    }

    @Test fun buildsDirectOnlyCandidateInDirectMode() {
        val candidates = UpdateMirrorPolicy.buildDownloadCandidates(
            officialApkUrl = validApk,
            mode = UpdateDownloadMode.DIRECT_GITHUB,
        )
        assertEquals(1, candidates.size)
        assertEquals(validApk, candidates.single().url)
        assertFalse(candidates.single().isMirror)
    }

    @Test fun normalizesSha256HexOnly() {
        val upper = "A".repeat(64)
        assertEquals("a".repeat(64), UpdateMirrorPolicy.normalizeSha256("  $upper  "))
        assertNull(UpdateMirrorPolicy.normalizeSha256("abc123"))
        assertNull(UpdateMirrorPolicy.normalizeSha256("g".repeat(64)))
    }

    @Test fun manifestSourcesIncludeReleaseAssetBeforeRawAndJsDelivr() {
        val urls = UpdateMirrorPolicy.MANIFEST_SOURCES.map { it.url }
        assertTrue(urls.any { it == UpdateMirrorPolicy.RELEASE_LATEST_MANIFEST_URL })
        assertTrue(urls.any { it == "https://ghfast.top/${UpdateMirrorPolicy.RELEASE_LATEST_MANIFEST_URL}" })
        assertTrue(urls.any { it == UpdateMirrorPolicy.RAW_MANIFEST_URL })
        assertTrue(urls.any { it == "https://ghfast.top/${UpdateMirrorPolicy.RAW_MANIFEST_URL}" })
        assertTrue(urls.any { it.contains("fastly.jsdelivr.net") })
        val releaseIndex = urls.indexOf(UpdateMirrorPolicy.RELEASE_LATEST_MANIFEST_URL)
        val rawIndex = urls.indexOf(UpdateMirrorPolicy.RAW_MANIFEST_URL)
        assertTrue(releaseIndex in 0 until rawIndex)
        assertTrue(
            UpdateMirrorPolicy.MANIFEST_SOURCES
                .filter { it.url.contains("raw.githubusercontent.com") }
                .all { it.cacheBust }
        )
        assertTrue(
            UpdateMirrorPolicy.MANIFEST_SOURCES
                .filter { it.url.contains("jsdelivr.net") }
                .none { it.cacheBust }
        )
    }
}
