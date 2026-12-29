package com.aritxonly.bdfun.infra.bili.update

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.UpdateManifestSource
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class UpdateManifestMapperTest {
    private val sampleSha = "a1b2c3d4".repeat(8)

    private val sampleManifest = """
        {
          "schemaVersion": 1,
          "generatedAt": "2026-12-25T14:00:00Z",
          "mirrorPrefixes": [
            "https://ghfast.top",
            "http://insecure.example.com/",
            "https://hk.gh-proxy.com/"
          ],
          "releases": [
            {
              "tag": "v2.0.0",
              "version": "2.0.0",
              "versionCode": 20000,
              "prerelease": false,
              "notes": "- 老版本",
              "pageUrl": "https://github.com/macisi/hyper-bdfun/releases/tag/v2.0.0",
              "apkUrl": "https://github.com/QxTeak/bdFun/releases/download/v2.0.0/foreign.apk",
              "apkSize": 1024,
              "sha256": "$sampleSha"
            },
            {
              "tag": "v2.1.0",
              "version": "2.1.0",
              "versionCode": 20100,
              "prerelease": false,
              "notes": "- 新版本",
              "pageUrl": "https://github.com/macisi/hyper-bdfun/releases/tag/v2.1.0",
              "apkUrl": "https://github.com/macisi/hyper-bdfun/releases/download/v2.1.0/hyper-bdfun-v2.1.0.apk",
              "apkSize": 18888888,
              "sha256": "${sampleSha.uppercase()}"
            }
          ]
        }
    """.trimIndent()

    @Test fun parsesManifestSortsReleasesAndRejectsForeignApk() {
        val catalog = parseUpdateManifest(sampleManifest, "jsDelivr Fastly")
        assertEquals("jsDelivr Fastly", catalog.sourceLabel)
        assertEquals(listOf("https://ghfast.top/", "https://hk.gh-proxy.com/"), catalog.mirrorPrefixes)
        assertEquals(listOf("2.1.0", "2.0.0"), catalog.releases.map { it.version.name })
        assertEquals(1798207200000L, catalog.generatedAtMs)
        assertEquals(sampleSha, catalog.releases[0].sha256)
        assertEquals(18888888L, catalog.releases[0].apkSize)
        assertNotNull(catalog.releases[0].apk)
        assertNull(catalog.releases[1].apk)
    }

    @Test fun repositoryFallsBackAcrossManifestSourcesThenApi() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            when {
                url.contains("source1") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Unavailable")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
                url.contains("source2") -> Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(sampleManifest.toResponseBody("application/json".toMediaType()))
                    .build()
                else -> error("unexpected request $url")
            }
        }.build()
        val repo = GithubUpdateRepository(
            manifestSources = listOf(
                UpdateManifestSource("Node 1", "https://source1.test/update-manifest.json"),
                UpdateManifestSource("Node 2", "https://source2.test/update-manifest.json"),
            ),
            manifestClient = client,
            apiClient = client,
        )
        val result = repo.catalog()
        assertTrue(result is Outcome.Success)
        val catalog = (result as Outcome.Success).value
        assertEquals("Node 2", catalog.sourceLabel)
        assertEquals("2.1.0", catalog.releases.first().version.name)
    }

    @Test fun repositoryPrefersFreshestManifestOverFastStaleJsdelivr() = runBlocking {
        val fresherManifest = sampleManifest
            .replace("\"generatedAt\": \"2026-12-25T14:00:00Z\"", "\"generatedAt\": \"2026-12-26T05:00:00Z\"")
            .replace("\"tag\": \"v2.1.0\"", "\"tag\": \"v2.2.0\"")
            .replace("\"version\": \"2.1.0\"", "\"version\": \"2.2.0\"")
            .replace("\"versionCode\": 20100", "\"versionCode\": 20200")
        var rawCacheBusterSeen = false
        var noCacheHeaderSeen = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val url = request.url.toString()
            if (request.header("Cache-Control")?.contains("no-cache") == true) {
                noCacheHeaderSeen = true
            }
            when {
                url.contains("jsdelivr.test") -> Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(sampleManifest.toResponseBody("application/json".toMediaType()))
                    .build()
                url.contains("raw.test") -> {
                    rawCacheBusterSeen = request.url.queryParameter("t") != null
                    Thread.sleep(40)
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(fresherManifest.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                else -> error("unexpected request $url")
            }
        }.build()
        val repo = GithubUpdateRepository(
            manifestSources = listOf(
                UpdateManifestSource("jsDelivr Fastly", "https://jsdelivr.test/update-manifest.json", cacheBust = false),
                UpdateManifestSource("GitHub Raw", "https://raw.test/update-manifest.json", cacheBust = true),
            ),
            manifestClient = client,
            apiClient = client,
        )
        val result = repo.catalog()
        assertTrue(result is Outcome.Success)
        val catalog = (result as Outcome.Success).value
        assertEquals("GitHub Raw", catalog.sourceLabel)
        assertEquals("2.2.0", catalog.releases.first().version.name)
        assertTrue(rawCacheBusterSeen)
        assertTrue(noCacheHeaderSeen)
    }

    @Test fun repositoryBreaksSameVersionTieByNewerGeneratedAt() = runBlocking {
        val newerSameVersion = sampleManifest
            .replace("\"generatedAt\": \"2026-12-25T14:00:00Z\"", "\"generatedAt\": \"2026-12-25T18:30:00Z\"")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            val body = if (url.contains("mirror-raw")) newerSameVersion else sampleManifest
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val repo = GithubUpdateRepository(
            manifestSources = listOf(
                UpdateManifestSource("jsDelivr Fastly", "https://jsdelivr.test/update-manifest.json"),
                UpdateManifestSource("镜像 Raw", "https://mirror-raw.test/update-manifest.json", cacheBust = true),
            ),
            manifestClient = client,
            apiClient = client,
        )
        val result = repo.catalog() as Outcome.Success
        assertEquals("镜像 Raw", result.value.sourceLabel)
    }

    @Test fun parsesOptionalForceUpdatePolicyKeepingSchemaV1Compatible() {
        val legacy = parseUpdateManifest(sampleManifest, "legacy")
        assertNull(legacy.policy.minSupportedVersion)

        val forcedJson = sampleManifest.replace(
            "\"schemaVersion\": 1,",
            "\"schemaVersion\": 1, \"minSupportedVersion\": \"2.1.0\", \"minSupportedVersionCode\": 20100, \"forceUpdateMessage\": \"必须升级\",",
        )
        val forced = parseUpdateManifest(forcedJson, "forced")
        assertEquals("2.1.0", forced.policy.minSupportedVersion?.name)
        assertEquals(20100, forced.policy.minSupportedVersion?.code)
        assertEquals("必须升级", forced.policy.forceUpdateMessage)
    }
}
