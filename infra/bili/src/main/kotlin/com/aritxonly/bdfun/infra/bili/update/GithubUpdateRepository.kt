package com.aritxonly.bdfun.infra.bili.update

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.*
import com.aritxonly.bdfun.infra.bili.HttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

class GithubUpdateRepository(
    private val manifestSources: List<UpdateManifestSource> = UpdateMirrorPolicy.MANIFEST_SOURCES,
    private val manifestClient: OkHttpClient = HttpClients.base.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build(),
    private val apiClient: OkHttpClient = HttpClients.base.newBuilder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val apiReleasesBaseUrl: String = "https://api.github.com/repos/macisi/hyper-bdfun/releases",
) : UpdateRepository {

    override suspend fun releases(): Outcome<List<UpdateRelease>> = when (val result = catalog()) {
        is Outcome.Success -> Outcome.Success(result.value.releases)
        is Outcome.Failure -> result
    }

    override suspend fun catalog(): Outcome<UpdateCatalog> = withContext(Dispatchers.IO) {
        var lastError: String? = null
        for (source in manifestSources) {
            try {
                val loaded = fetchManifest(source)
                if (loaded.releases.isNotEmpty()) return@withContext Outcome.Success(loaded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = "${source.label}: ${e.message ?: "请求失败"}"
            }
        }
        fetchGithubApiFallback(lastError)
    }

    private fun fetchManifest(source: UpdateManifestSource): UpdateCatalog {
        val request = Request.Builder()
            .url(source.url)
            .header("Accept", "application/json")
            .header("User-Agent", "hyper-bdfun")
            .build()
        return manifestClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = requireNotNull(response.body).string()
            parseUpdateManifest(body, source.label)
        }
    }

    private fun fetchGithubApiFallback(previousError: String?): Outcome<UpdateCatalog> = try {
        val releases = mutableListOf<UpdateRelease>()
        // releases/latest 排除 preview，因此必须读取列表。
        for (page in 1..5) {
            val request = Request.Builder()
                .url("$apiReleasesBaseUrl?per_page=100&page=$page")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "hyper-bdfun")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            val array = apiClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "GitHub HTTP ${response.code}" }
                JSONArray(requireNotNull(response.body).string())
            }
            for (i in 0 until array.length()) {
                githubRelease(array.getJSONObject(i))?.let(releases::add)
            }
            if (array.length() < 100) break
        }
        Outcome.Success(
            UpdateCatalog(
                releases = releases.sortedByDescending { it.version.code },
                mirrorPrefixes = UpdateMirrorPolicy.DEFAULT_MIRROR_PREFIXES,
                sourceLabel = "GitHub API",
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failure(AppError.Network(e.message ?: previousError ?: "更新检查失败"))
    }
}
