package com.aritxonly.bdfun.infra.bili

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import okhttp3.Dns

/**
 * 线程安全的有界 DNS 缓存：
 * - 命中 TTL 内结果直接返回，降低重复 API/UPOS 请求的解析耗时；
 * - 同一域名的并发过期刷新合并为单次系统查询，不阻塞主线程；
 * - 瞬时解析失败时在 stale 窗口内回退旧地址，提升弱网与切网恢复率。
 */
internal class BiliCachingDns(
    private val delegate: Dns = Dns.SYSTEM,
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val staleMaxAgeMs: Long = DEFAULT_STALE_MAX_AGE_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : Dns {
    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val resolvedAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<List<InetAddress>>>()

    override fun lookup(hostname: String): List<InetAddress> {
        val key = hostname.trim().lowercase(Locale.ROOT)
        if (key.isEmpty()) throw UnknownHostException("Empty hostname")

        val now = clockMs()
        val cached = cache[key]
        if (cached != null && now - cached.resolvedAtMs <= ttlMs) {
            return cached.addresses
        }

        val created = CompletableFuture<List<InetAddress>>()
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) {
            return awaitInFlight(existing)
        }

        return try {
            val resolved = delegate.lookup(key)
            if (resolved.isEmpty()) throw UnknownHostException("Empty DNS result for $key")
            putEntry(key, resolved, clockMs())
            created.complete(resolved)
            resolved
        } catch (t: Throwable) {
            val fallback = cached?.takeIf { clockMs() - it.resolvedAtMs <= staleMaxAgeMs }?.addresses
            if (fallback != null) {
                created.complete(fallback)
                fallback
            } else {
                val failure = t as? UnknownHostException
                    ?: UnknownHostException(t.message ?: "DNS lookup failed for $key").apply { initCause(t) }
                created.completeExceptionally(failure)
                throw failure
            }
        } finally {
            inFlight.remove(key, created)
        }
    }

    fun preResolve(hosts: Collection<String>): Int {
        var succeeded = 0
        for (raw in hosts) {
            val host = raw.trim()
            if (host.isEmpty()) continue
            val ok = runCatching { lookup(host).isNotEmpty() }.getOrDefault(false)
            if (ok) succeeded++
        }
        return succeeded
    }

    fun cachedAddresses(hostname: String): List<InetAddress>? {
        val key = hostname.trim().lowercase(Locale.ROOT)
        if (key.isEmpty()) return null
        val entry = cache[key] ?: return null
        return if (clockMs() - entry.resolvedAtMs <= ttlMs) entry.addresses else null
    }

    fun trimToSize(targetMaxEntries: Int) {
        val limit = targetMaxEntries.coerceAtLeast(0)
        if (limit == 0) {
            cache.clear()
            return
        }
        if (cache.size <= limit) return
        val now = clockMs()
        cache.entries.removeIf { now - it.value.resolvedAtMs > staleMaxAgeMs }
        if (cache.size <= limit) return
        val victims = cache.entries
            .sortedBy { it.value.resolvedAtMs }
            .take(cache.size - limit)
            .map { it.key }
        victims.forEach { cache.remove(it) }
    }

    fun evictAll() {
        cache.clear()
    }

    fun size(): Int = cache.size

    private fun putEntry(key: String, addresses: List<InetAddress>, now: Long) {
        if (!cache.containsKey(key) && cache.size >= maxEntries) {
            trimToSize((maxEntries - 1).coerceAtLeast(0))
        }
        cache[key] = CacheEntry(addresses.toList(), now)
    }

    private fun awaitInFlight(future: CompletableFuture<List<InetAddress>>): List<InetAddress> {
        return try {
            future.get()
        } catch (e: ExecutionException) {
            val cause = e.cause
            throw cause as? UnknownHostException
                ?: UnknownHostException(cause?.message ?: "Concurrent DNS lookup failed").apply {
                    if (cause != null) initCause(cause)
                }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw UnknownHostException("Interrupted during DNS lookup").apply { initCause(e) }
        }
    }

    companion object {
        const val DEFAULT_TTL_MS = 60_000L
        const val DEFAULT_STALE_MAX_AGE_MS = 300_000L
        const val DEFAULT_MAX_ENTRIES = 128
    }
}
