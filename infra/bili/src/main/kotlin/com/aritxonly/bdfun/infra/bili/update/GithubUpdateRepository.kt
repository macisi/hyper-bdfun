package com.aritxonly.bdfun.infra.bili.update

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.*
import com.aritxonly.bdfun.infra.bili.HttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
        val race = if (manifestSources.isEmpty()) RaceOutcome(null, null) else fetchFreshestManifest()
        race.catalog?.let { return@withContext Outcome.Success(it) }
        fetchGithubApiFallback(race.lastError)
    }

    private suspend fun fetchFreshestManifest(): RaceOutcome = coroutineScope {
        val channel = Channel<SourceResult>(manifestSources.size)
        val jobs = manifestSources.mapIndexed { index, source ->
            launch {
                val result = try {
                    val loaded = fetchManifest(source)
                    if (loaded.releases.isNotEmpty()) SourceResult(index, loaded, null)
                    else SourceResult(index, null, "${source.label}: 空更新清单")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SourceResult(index, null, "${source.label}: ${e.message ?: "请求失败"}")
                }
                channel.trySend(result)
            }
        }
        val catalogs = mutableListOf<IndexedCatalog>()
        var lastError: String? = null
        var firstSuccessAt: Long? = null
        val startedAt = System.currentTimeMillis()
        var completed = 0
        try {
            while (completed < manifestSources.size) {
                val now = System.currentTimeMillis()
                val overallRemaining = (startedAt + MANIFEST_RACE_TIMEOUT_MS) - now
                val settleRemaining = firstSuccessAt?.let { (it + MANIFEST_SETTLE_MS) - now } ?: overallRemaining
                val waitMs = minOf(overallRemaining, settleRemaining)
                if (waitMs <= 0L) break
                val item = withTimeoutOrNull(waitMs) { channel.receive() } ?: break
                completed++
                if (item.catalog != null) {
                    catalogs.add(IndexedCatalog(item.index, item.catalog))
                    if (firstSuccessAt == null) firstSuccessAt = System.currentTimeMillis()
                } else if (item.error != null) {
                    lastError = item.error
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }
        RaceOutcome(pickFreshestCatalog(catalogs), lastError)
    }

    private suspend fun fetchManifest(source: UpdateManifestSource): UpdateCatalog {
        val requestUrl = if (source.cacheBust) {
            val sep = if ('?' in source.url) '&' else '?'
            "${source.url}${sep}t=${System.currentTimeMillis()}"
        } else {
            source.url
        }
        val request = Request.Builder()
            .url(requestUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
            .header("User-Agent", "hyper-bdfun")
            .build()
        val call = manifestClient.newCall(request)
        val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val body = requireNotNull(response.body).string()
                parseUpdateManifest(body, source.label)
            }
        } finally {
            handle?.dispose()
        }
    }

    private fun pickFreshestCatalog(catalogs: List<IndexedCatalog>): UpdateCatalog? =
        catalogs.maxWithOrNull(
            compareBy<IndexedCatalog>(
                { it.catalog.releases.maxOfOrNull { release -> release.version.code } ?: Int.MIN_VALUE },
                { it.catalog.generatedAtMs },
                { it.catalog.releases.size },
                { -it.index },
            )
        )?.catalog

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

    private data class IndexedCatalog(val index: Int, val catalog: UpdateCatalog)
    private data class SourceResult(val index: Int, val catalog: UpdateCatalog?, val error: String?)
    private data class RaceOutcome(val catalog: UpdateCatalog?, val lastError: String?)

    private companion object {
        const val MANIFEST_RACE_TIMEOUT_MS = 8_000L
        const val MANIFEST_SETTLE_MS = 1_500L
    }
}
