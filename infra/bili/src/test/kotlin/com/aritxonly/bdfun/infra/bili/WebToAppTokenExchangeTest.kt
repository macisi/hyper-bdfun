package com.aritxonly.bdfun.infra.bili

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WebToAppTokenExchangeTest {
    private class MemoryWebStore(
        override val mid: Long = 10086L,
        override var hasWebSession: Boolean = true,
        override var csrf: String = "web-csrf",
        override var accessKey: String = "",
    ) : WebToAppTokenStore {
        var refreshToken: String = ""
        var expiresAtSec: Long = 0L
        val cookies = linkedMapOf("SESSDATA" to "web-sess", "bili_jct" to "web-csrf", "DedeUserID" to "10086")
        var committedCount = 0

        override fun applyExchangedSession(
            accessKey: String,
            refreshToken: String,
            expiresAtSec: Long,
            cookies: Map<String, String>,
        ) {
            committedCount++
            this.accessKey = accessKey
            this.refreshToken = refreshToken
            this.expiresAtSec = expiresAtSec
            this.cookies.putAll(cookies)
        }
    }

    private inner class FakeWebToAppGateway : WebToAppTokenGateway {
        var authCodeCalls = 0
        var confirmCalls = 0
        var pollCalls = 0
        var lastConfirmedCode = ""
        var lastConfirmedCsrf = ""
        var authCodeResponse = JSONObject("""{"code":0,"data":{"auth_code":"auth-123"}}""")
        var confirmResponse = JSONObject("""{"code":0,"data":{"gourl":"https://www.bilibili.com"}}""")
        var pollResponses: ArrayDeque<JSONObject> = ArrayDeque(listOf(validPollResponse()))
        var onAuthCode: (() -> Unit)? = null

        override suspend fun requestAuthCode(): JSONObject {
            authCodeCalls++
            onAuthCode?.invoke()
            return authCodeResponse
        }

        override suspend fun confirmAuthCode(authCode: String, csrf: String): JSONObject {
            confirmCalls++
            lastConfirmedCode = authCode
            lastConfirmedCsrf = csrf
            return confirmResponse
        }

        override suspend fun pollAuthCode(authCode: String): JSONObject {
            pollCalls++
            return if (pollResponses.size > 1) pollResponses.removeFirst() else pollResponses.first()
        }
    }

    @Test fun skipsWithoutNetworkWhenAccessKeyPresentOrSessionMissing() = runBlocking {
        val withKey = MemoryWebStore(accessKey = "existing-ak")
        val gateway = FakeWebToAppGateway()
        assertFalse(WebToAppTokenExchanger(withKey, gateway).ensureAccessKey())
        assertEquals(0, gateway.authCodeCalls)

        val noSession = MemoryWebStore(hasWebSession = false)
        assertFalse(WebToAppTokenExchanger(noSession, gateway).ensureAccessKey())
        assertEquals(0, gateway.authCodeCalls)

        val noCsrf = MemoryWebStore(csrf = "")
        assertFalse(WebToAppTokenExchanger(noCsrf, gateway).ensureAccessKey())
        assertEquals(0, gateway.authCodeCalls)
    }

    @Test fun exchangesWebSessionForHdOAuthTokenAndExcludesDisallowedCookies() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val store = MemoryWebStore()
        val gateway = FakeWebToAppGateway()
        var committed = 0
        var retryAt = 999L
        val exchanger = WebToAppTokenExchanger(
            store = store,
            gateway = gateway,
            clockMs = { nowMs },
            sleepMs = {},
            readRetryAtMs = { retryAt },
            writeRetryAtMs = { retryAt = it },
            onCommitted = { committed++ },
        )

        assertTrue(exchanger.ensureAccessKey())
        assertEquals(1, gateway.authCodeCalls)
        assertEquals(1, gateway.confirmCalls)
        assertEquals("auth-123", gateway.lastConfirmedCode)
        assertEquals("web-csrf", gateway.lastConfirmedCsrf)
        assertEquals(1, gateway.pollCalls)
        assertEquals(1, store.committedCount)
        assertEquals(1, committed)
        assertEquals(0L, retryAt)
        assertEquals("hd-ak", store.accessKey)
        assertEquals("hd-rt", store.refreshToken)
        assertEquals(1_700_000_000L + 15_552_000L, store.expiresAtSec)
        assertEquals("hd-sess", store.cookies["SESSDATA"])
        assertEquals("hd-sid", store.cookies["sid"])
        assertFalse(store.cookies.containsKey("refresh_token"))
    }

    @Test fun retriesPollOnceOnTransientWaitingCodeAndSucceeds() = runBlocking {
        val store = MemoryWebStore()
        val gateway = FakeWebToAppGateway().apply {
            pollResponses = ArrayDeque(
                listOf(
                    JSONObject("""{"code":86039,"message":"not yet confirmed"}"""),
                    validPollResponse(),
                ),
            )
        }
        val sleeps = mutableListOf<Long>()
        val exchanger = WebToAppTokenExchanger(
            store = store,
            gateway = gateway,
            sleepMs = { sleeps += it },
        )

        assertTrue(exchanger.ensureAccessKey())
        assertEquals(2, gateway.pollCalls)
        assertEquals(1, sleeps.size)
        assertEquals("hd-ak", store.accessKey)
    }

    @Test fun confirmFailurePreservesWebSessionAndHonorsCooldownUnlessForced() = runBlocking {
        var nowMs = 1_700_000_000_000L
        var retryAt = 0L
        val store = MemoryWebStore()
        val gateway = FakeWebToAppGateway().apply {
            confirmResponse = JSONObject("""{"code":-412,"message":"risk"}""")
        }
        val exchanger = WebToAppTokenExchanger(
            store = store,
            gateway = gateway,
            clockMs = { nowMs },
            sleepMs = {},
            readRetryAtMs = { retryAt },
            writeRetryAtMs = { retryAt = it },
        )

        assertFalse(exchanger.ensureAccessKey())
        assertEquals("", store.accessKey)
        assertEquals("web-sess", store.cookies["SESSDATA"])
        assertEquals(nowMs + WEB_TOKEN_EXCHANGE_COOLDOWN_MS, retryAt)
        assertEquals(0, gateway.pollCalls)

        // Within cooldown: skipped
        nowMs += 60_000L
        assertFalse(exchanger.ensureAccessKey())
        assertEquals(1, gateway.authCodeCalls)

        // Forced attempt bypasses cooldown
        gateway.confirmResponse = JSONObject("""{"code":0}""")
        assertTrue(exchanger.ensureAccessKey(force = true))
        assertEquals(2, gateway.authCodeCalls)
        assertEquals("hd-ak", store.accessKey)
        assertEquals(0L, retryAt)
    }

    @Test fun rejectsMismatchedMidPayloadAndPreservesOldSession() = runBlocking {
        var retryAt = 0L
        val store = MemoryWebStore(mid = 10086L)
        val gateway = FakeWebToAppGateway().apply {
            pollResponses = ArrayDeque(listOf(validPollResponse(mid = 99999L)))
        }
        val exchanger = WebToAppTokenExchanger(
            store = store,
            gateway = gateway,
            clockMs = { 1_700_000_000_000L },
            sleepMs = {},
            readRetryAtMs = { retryAt },
            writeRetryAtMs = { retryAt = it },
        )

        assertFalse(exchanger.ensureAccessKey())
        assertEquals("", store.accessKey)
        assertEquals(0, store.committedCount)
        assertTrue(retryAt > 0L)
    }

    @Test fun cancellationPropagatesWithoutRecordingCooldown() = runBlocking {
        var retryAt = 0L
        val store = MemoryWebStore()
        val gateway = FakeWebToAppGateway().apply {
            onAuthCode = { throw CancellationException("cancelled") }
        }
        val exchanger = WebToAppTokenExchanger(
            store = store,
            gateway = gateway,
            readRetryAtMs = { retryAt },
            writeRetryAtMs = { retryAt = it },
        )

        try {
            exchanger.ensureAccessKey()
            fail("expected CancellationException")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
        assertEquals(0L, retryAt)
    }

    @Test fun abortsCommitAndCooldownWhenLoggedOutDuringExchange() = runBlocking {
        var gen = 1L
        var activeMid = 10086L
        var hasSession = true
        var retryAt = 0L
        var committed = 0
        val store = object : WebToAppTokenStore {
            override val mid: Long get() = activeMid
            override val sessionGeneration: Long get() = gen
            override val hasWebSession: Boolean get() = hasSession
            override val csrf: String get() = if (hasSession) "web-csrf" else ""
            override val accessKey: String get() = ""
            override fun applyExchangedSession(
                accessKey: String, refreshToken: String, expiresAtSec: Long, cookies: Map<String, String>,
            ) { committed++ }
        }
        val gateway = FakeWebToAppGateway().apply {
            onAuthCode = {
                // 模拟换票途中用户退出登录，mid 变为 0 且代际递增
                gen = 2L
                activeMid = 0L
                hasSession = false
            }
        }
        val exchanger = WebToAppTokenExchanger(
            store = store,
            gateway = gateway,
            readRetryAtMs = { retryAt },
            writeRetryAtMs = { retryAt = it },
        )
        assertFalse(exchanger.ensureAccessKey())
        assertEquals(0, committed)
        assertEquals(0L, retryAt)
    }

    private fun validPollResponse(mid: Long = 10086L) = JSONObject(
        """
        {
          "code": 0,
          "data": {
            "mid": $mid,
            "access_token": "hd-ak",
            "refresh_token": "hd-rt",
            "expires_in": 15552000,
            "cookie_info": {
              "cookies": [
                {"name": "SESSDATA", "value": "hd-sess"},
                {"name": "bili_jct", "value": "hd-csrf"},
                {"name": "DedeUserID", "value": "$mid"},
                {"name": "sid", "value": "hd-sid"},
                {"name": "refresh_token", "value": "must-not-be-copied"}
              ]
            }
          }
        }
        """.trimIndent(),
    )
}
