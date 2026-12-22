package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.video.DanmakuItem
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.TlsVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpClientsAndDnsTest {
    @Test fun cachingDnsReusesFreshEntryAndRefreshesAfterTtl() {
        val now = AtomicLong(1_000L)
        val lookups = AtomicInteger(0)
        val addr1 = InetAddress.getByAddress("api.bilibili.com", byteArrayOf(10, 0, 0, 1))
        val addr2 = InetAddress.getByAddress("api.bilibili.com", byteArrayOf(10, 0, 0, 2))
        val dns = BiliCachingDns(
            delegate = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    if (lookups.incrementAndGet() == 1) listOf(addr1) else listOf(addr2)
            },
            ttlMs = 60_000L,
            staleMaxAgeMs = 300_000L,
            clockMs = now::get,
        )

        assertEquals(listOf(addr1), dns.lookup("api.bilibili.com"))
        now.addAndGet(30_000L)
        assertEquals(listOf(addr1), dns.lookup("API.BILIBILI.COM"))
        assertEquals(1, lookups.get())

        now.addAndGet(31_000L)
        assertEquals(listOf(addr2), dns.lookup("api.bilibili.com"))
        assertEquals(2, lookups.get())
    }

    @Test fun cachingDnsFallsBackToStaleWithinWindowAndFailsPastStaleWindow() {
        val now = AtomicLong(1_000L)
        var failLookup = false
        val addr = InetAddress.getByAddress("api.vc.bilibili.com", byteArrayOf(10, 0, 0, 3))
        val dns = BiliCachingDns(
            delegate = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    if (failLookup) throw UnknownHostException("offline")
                    return listOf(addr)
                }
            },
            ttlMs = 10_000L,
            staleMaxAgeMs = 60_000L,
            clockMs = now::get,
        )

        assertEquals(listOf(addr), dns.lookup("api.vc.bilibili.com"))
        failLookup = true
        now.addAndGet(20_000L)
        assertEquals(listOf(addr), dns.lookup("api.vc.bilibili.com"))

        now.addAndGet(45_000L)
        val error = runCatching { dns.lookup("api.vc.bilibili.com") }.exceptionOrNull()
        assertTrue(error is UnknownHostException)
    }

    @Test fun cachingDnsCoalescesConcurrentLookupsForSameHost() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val lookups = AtomicInteger(0)
        val addr = InetAddress.getByAddress("upos-sz-mirrorcos.bilivideo.com", byteArrayOf(10, 0, 0, 4))
        val dns = BiliCachingDns(
            delegate = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    lookups.incrementAndGet()
                    entered.countDown()
                    release.await(2, TimeUnit.SECONDS)
                    return listOf(addr)
                }
            },
        )

        val pool = Executors.newFixedThreadPool(2)
        try {
            val first = pool.submit<List<InetAddress>> { dns.lookup("upos-sz-mirrorcos.bilivideo.com") }
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            val second = pool.submit<List<InetAddress>> { dns.lookup("upos-sz-mirrorcos.bilivideo.com") }
            Thread.sleep(50)
            release.countDown()
            assertEquals(listOf(addr), first.get(2, TimeUnit.SECONDS))
            assertEquals(listOf(addr), second.get(2, TimeUnit.SECONDS))
            assertEquals(1, lookups.get())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun networkWarmupPreResolvesCoreAndUposHostsWithoutBlockingCaller() {
        val resolved = mutableListOf<String>()
        val done = CountDownLatch(CORE_BILI_HOSTS.size + 1)
        val dns = BiliCachingDns(
            delegate = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    synchronized(resolved) { resolved += hostname }
                    done.countDown()
                    return listOf(InetAddress.getByAddress(hostname, byteArrayOf(127, 0, 0, 1)))
                }
            },
        )
        val clock = AtomicLong(10_000L)
        val bg = Executors.newSingleThreadExecutor()
        try {
            val warmup = BiliNetworkWarmup(dns = dns, clockMs = clock::get, executor = bg)
            assertTrue(warmup.warmupCoreAsync())
            assertFalse("cooldown blocks duplicate warmup", warmup.warmupCoreAsync())
            assertTrue(warmup.preResolveHostAsync("https://upos-sz-mirroralib.bilivideo.com/upgcxcode/1.m4s"))
            assertFalse(warmup.preResolveHostAsync("https://example.com/other"))
            assertTrue(done.await(3, TimeUnit.SECONDS))
            assertTrue("api.bilibili.com" in resolved)
            assertTrue("api.vc.bilibili.com" in resolved)
            assertTrue("upos-sz-mirroralib.bilivideo.com" in resolved)
        } finally {
            bg.shutdownNow()
        }
    }

    @Test fun baseHttpClientUsesModernAndroid17TlsWithoutCipherDowngradeAndSharedPool() {
        val base = HttpClients.base
        assertTrue(base.retryOnConnectionFailure)
        assertEquals(48, base.dispatcher.maxRequests)
        assertEquals(10, base.dispatcher.maxRequestsPerHost)
        assertTrue(base.dns is BiliCachingDns)

        val tls = HttpClients.modernTlsSpec
        assertEquals(listOf(tls), base.connectionSpecs)
        assertFalse(ConnectionSpec.CLEARTEXT in base.connectionSpecs)
        assertTrue(tls.isTls)
        assertTrue(tls.supportsTlsExtensions)
        // cipherSuites == null 代表保留 Android 平台全部现代加密套件，不手动降级或裁剪。
        assertNull(tls.cipherSuites)
        assertEquals(listOf(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2), tls.tlsVersions)
        assertNotNull(base.connectionPool)
    }

    @Test fun danmakuSegmentCacheTrimsLruAndClearsOnCriticalMemoryPressure() {
        val cache = DanmakuSegmentCache()
        for (i in 1..8) {
            cache.put(
                100L,
                i,
                listOf(DanmakuItem(timeMs = i * 100L, mode = 1, color = 0xFFFFFF, size = 25f, text = "dm-$i", id = i.toLong())),
            )
        }
        assertEquals(8, cache.size)
        cache.trimToSize(4)
        assertEquals(4, cache.size)
        assertNull(cache.get(100L, 1))
        assertNotNull(cache.get(100L, 8))
        cache.clearAll()
        assertEquals(0, cache.size)
    }
}
