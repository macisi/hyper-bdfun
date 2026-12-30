package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.testing.MemorySharedPreferences
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliCookieJarTest {
    @Test fun rejectsThirdPartyHostCookiesAndEvictsExpiredEntries() {
        val jar = BiliCookieJar(MemorySharedPreferences())

        val thirdParty = "https://bsb.prts.cc/api/skipSegments".toHttpUrl()
        val bili = "https://api.bilibili.com/x/web-interface/nav".toHttpUrl()
        val validCookie = Cookie.Builder()
            .name("SESSDATA")
            .value("good-sess")
            .domain("bilibili.com")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 3_600_000L)
            .build()
        val rogueCookie = Cookie.Builder()
            .name("SESSDATA")
            .value("evil-sess")
            .domain("prts.cc")
            .path("/")
            .build()
        jar.saveFromResponse(bili, listOf(validCookie))
        jar.saveFromResponse(thirdParty, listOf(rogueCookie))
        assertEquals("good-sess", jar.value("SESSDATA"))
        assertTrue(jar.hasSession)

        val expired = Cookie.Builder()
            .name("SESSDATA")
            .value("good-sess")
            .domain("bilibili.com")
            .path("/")
            .expiresAt(System.currentTimeMillis() - 1_000L)
            .build()
        jar.saveFromResponse(bili, listOf(expired))
        assertEquals("", jar.value("SESSDATA"))
        assertFalse(jar.hasSession)
        assertFalse(jar.header().contains("SESSDATA="))
    }

    @Test fun replaceTvSessionAndClearAdvanceGenerationAndRejectStaleCommit() {
        val jar = BiliCookieJar(MemorySharedPreferences())
        val initialGen = jar.sessionGeneration

        jar.replaceTvSession(
            tvCookies = mapOf("SESSDATA" to "sess-a", "DedeUserID" to "101"),
            accessKey = "ak-a",
            refreshToken = "rt-a",
            expiresAtSec = 9_999_999_999L,
        )
        val genA = jar.sessionGeneration
        assertTrue(genA > initialGen)
        assertEquals(101L, jar.mid)

        jar.clear()
        val genAfterClear = jar.sessionGeneration
        assertTrue(genAfterClear > genA)
        assertFalse(
            jar.applyRefreshedOAuthSession(
                accessKey = "stale-ak",
                refreshToken = "stale-rt",
                expiresAtSec = 9_999_999_999L,
                refreshedCookies = mapOf("SESSDATA" to "stale-sess", "DedeUserID" to "101"),
                expectedGeneration = genA,
            ),
        )
        assertEquals("", jar.value("SESSDATA"))
        assertEquals("", jar.value("access_key"))
    }
}
