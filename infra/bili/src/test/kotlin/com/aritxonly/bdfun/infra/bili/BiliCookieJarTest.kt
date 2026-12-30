package com.aritxonly.bdfun.infra.bili

import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliCookieJarTest {
    private class MemoryPrefs : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            }
        }
    }

    @Test fun rejectsThirdPartyHostCookiesAndEvictsExpiredEntries() {
        val jar = BiliCookieJar(MemoryPrefs())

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
        val jar = BiliCookieJar(MemoryPrefs())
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
