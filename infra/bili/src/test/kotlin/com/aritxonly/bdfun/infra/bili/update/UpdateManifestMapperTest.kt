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
}
