package com.aritxonly.bdfun.infra.bili

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal val CORE_BILI_HOSTS = listOf(
    "api.bilibili.com",
    "api.vc.bilibili.com",
    "upos-sz-mirrorcos.bilivideo.com",
    "upos-sz-mirrorali.bilivideo.com",
    "upos-sz-mirrorhw.bilivideo.com",
)

/**
 * 后台 DNS 热身调度器：全程在守护后台线程执行，零主线程阻塞。
 */
internal class BiliNetworkWarmup(
    private val dns: BiliCachingDns,
    private val coreHosts: List<String> = CORE_BILI_HOSTS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val executor: Executor = defaultWarmupExecutor(),
) {
    private val lastCoreWarmupAtMs = AtomicLong(Long.MIN_VALUE)

    fun warmupCoreAsync(force: Boolean = false): Boolean {
        val now = clockMs()
        val prev = lastCoreWarmupAtMs.get()
        if (!force && prev != Long.MIN_VALUE && now - prev < cooldownMs) {
            return false
        }
        if (!lastCoreWarmupAtMs.compareAndSet(prev, now)) {
            return false
        }
        executor.execute {
            dns.preResolve(coreHosts)
        }
        return true
    }

    fun preResolveHostAsync(urlOrHost: String): Boolean {
        val host = extractHost(urlOrHost) ?: return false
        if (!isWarmupCandidateHost(host)) return false
        if (dns.cachedAddresses(host) != null) return false
        executor.execute {
            dns.preResolve(listOf(host))
        }
        return true
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 30_000L

        internal fun extractHost(urlOrHost: String): String? {
            val trimmed = urlOrHost.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.contains("://")) {
                return trimmed.toHttpUrlOrNull()?.host
            }
            return trimmed.substringBefore('/').substringBefore(':').takeIf { it.isNotEmpty() }
        }

        internal fun isWarmupCandidateHost(host: String): Boolean {
            return host.equals("api.bilibili.com", ignoreCase = true) ||
                host.equals("api.vc.bilibili.com", ignoreCase = true) ||
                host.startsWith("upos-", ignoreCase = true) ||
                host.endsWith(".bilivideo.com", ignoreCase = true)
        }

        private fun defaultWarmupExecutor(): Executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "bdfun-net-warmup").apply { isDaemon = true }
        }
    }
}

/** 启动或切回网络活跃时异步热身核心 B 站域名（API / VC / 主力 UPOS 节点）。 */
fun warmupBiliNetworkAsync() {
    HttpClients.warmup.warmupCoreAsync()
}

/** 根据 CDN 重写后的播放地址或域名异步预解析节点（重点覆盖 `upos-*`）。 */
fun preResolveBiliHostAsync(urlOrHost: String) {
    HttpClients.warmup.preResolveHostAsync(urlOrHost)
}
