package com.aritxonly.bdfun.infra.bili

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenRefreshTest {
    private class MemoryTokenStore(
        override val mid: Long = 10086L,
        override var accessKey: String = "old-ak",
        override var refreshToken: String = "old-rt",
        override var expiresAtSec: Long = 0L,
    ) : OAuthTokenStore {
        val cookies = linkedMapOf(
            "SESSDATA" to "old-sess",
            "bili_jct" to "old-csrf",
            "DedeUserID" to "10086",
        )
        var committedCount = 0

        override fun saveExpiresAtSec(expiresAtSec: Long) {
            this.expiresAtSec = expiresAtSec
        }

        override fun applyRefreshedSession(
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

    private class FakeGateway : OAuthTokenGateway {
        var infoCalls = 0
        var refreshCalls = 0
        var confirmCalls = 0
        var infoResponse = JSONObject("""{"code":0,"data":{"expires_in":604800}}""")
        var refreshResponse = JSONObject(
            """
            {
              "code": 0,
              "data": {
                "status": 0,
                "token_info": {
                  "access_token": "new-ak",
                  "refresh_token": "new-rt",
                  "expires_in": 2592000
                },
                "cookie_info": {
                  "cookies": [
                    {"name": "SESSDATA", "value": "new-sess"},
                    {"name": "bili_jct", "value": "new-csrf"},
                    {"name": "DedeUserID", "value": "10086"},
                    {"name": "DedeUserID__ckMd5", "value": "ckmd5"},
                    {"name": "sid", "value": "new-sid"},
                    {"name": "refresh_token", "value": "should-never-enter-cookie-jar"}
                  ]
                }
              }
            }
            """.trimIndent(),
        )
        var confirmResponse = JSONObject("""{"code":0}""")

        override suspend fun oauthInfo(accessKey: String): JSONObject {
            infoCalls++
            return infoResponse
        }

        override suspend fun refreshToken(accessKey: String, refreshToken: String): JSONObject {
            refreshCalls++
            return refreshResponse
        }

        override suspend fun confirmRefresh(
            accessKey: String,
            refreshToken: String,
            mid: Long,
            session: String,
        ): JSONObject {
            confirmCalls++
            assertEquals("old-ak", accessKey)
            assertEquals("old-rt", refreshToken)
            assertEquals(10086L, mid)
            assertEquals("new-sess", session)
            return confirmResponse
        }
    }

    @Test fun missingRefreshTokenSkipsWithoutNetworkCalls() = runBlocking {
        val store = MemoryTokenStore(refreshToken = "")
        val gateway = FakeGateway()
        val refresher = OAuthTokenRefresher(store, gateway, clockMs = { 1_000_000L })

        assertFalse(refresher.refreshIfNeeded())
        assertEquals(0, gateway.infoCalls)
        assertEquals(0, gateway.refreshCalls)
        assertEquals(0, gateway.confirmCalls)
    }

    @Test fun missingExpiryQueriesInfoAndSkipsWhenAtLeastFiveDaysRemain() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val store = MemoryTokenStore(expiresAtSec = 0L)
        val gateway = FakeGateway() // 604800s = 7 days >= 5 days
        val refresher = OAuthTokenRefresher(store, gateway, clockMs = { nowMs })

        assertFalse(refresher.refreshIfNeeded())
        assertEquals(1, gateway.infoCalls)
        assertEquals(1_700_000_000L + 604_800L, store.expiresAtSec)
        assertEquals(0, gateway.refreshCalls)
        assertEquals(0, store.committedCount)
    }

    @Test fun underFiveDaysRunsThreeStepRefreshAndExcludesRefreshTokenFromCookies() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val store = MemoryTokenStore(expiresAtSec = 1_700_000_000L + 4L * 86_400L)
        val gateway = FakeGateway()
        var wbiCleared = 0
        val refresher = OAuthTokenRefresher(
            store = store,
            gateway = gateway,
            clockMs = { nowMs },
            onCommitted = { wbiCleared++ },
        )

        assertTrue(refresher.refreshIfNeeded())
        assertEquals(0, gateway.infoCalls)
        assertEquals(1, gateway.refreshCalls)
        assertEquals(1, gateway.confirmCalls)
        assertEquals(1, store.committedCount)
        assertEquals(1, wbiCleared)
        assertEquals("new-ak", store.accessKey)
        assertEquals("new-rt", store.refreshToken)
        assertEquals("new-sess", store.cookies["SESSDATA"])
        assertEquals("new-sid", store.cookies["sid"])
        assertFalse(store.cookies.containsKey("refresh_token"))
    }

    @Test fun failedConfirmPreservesOldCredentialsAndEntersCooldown() = runBlocking {
        var nowMs = 1_700_000_000_000L
        val store = MemoryTokenStore(expiresAtSec = 1_700_000_000L + 2L * 86_400L)
        val gateway = FakeGateway().apply {
            confirmResponse = JSONObject("""{"code":-101,"message":"fail"}""")
        }
        val refresher = OAuthTokenRefresher(store, gateway, clockMs = { nowMs })

        assertFalse(refresher.refreshIfNeeded())
        assertEquals("old-ak", store.accessKey)
        assertEquals("old-rt", store.refreshToken)
        assertEquals("old-sess", store.cookies["SESSDATA"])
        assertEquals(0, store.committedCount)

        // Within 6h cooldown: suppressed
        nowMs += 3_600_000L
        assertFalse(refresher.refreshIfNeeded())
        assertEquals(1, gateway.refreshCalls)

        // Past 6h cooldown: allowed again
        gateway.confirmResponse = JSONObject("""{"code":0}""")
        nowMs += 6L * 3_600_000L
        assertTrue(refresher.refreshIfNeeded())
        assertEquals(2, gateway.refreshCalls)
        assertEquals(1, store.committedCount)
    }

    @Test fun abortsCommitAndCooldownWhenSessionChangesInFlight() = runBlocking {
        var nowMs = 1_700_000_000_000L
        var gen = 1L
        var activeMid = 10086L
        var retryAt = 0L
        val store = object : OAuthTokenStore {
            override val mid: Long get() = activeMid
            override val sessionGeneration: Long get() = gen
            override var accessKey: String = "old-ak"
            override var refreshToken: String = "old-rt"
            override var expiresAtSec: Long = 1_700_000_000L + 2L * 86_400L
            var committed = 0
            override fun saveExpiresAtSec(expiresAtSec: Long) { this.expiresAtSec = expiresAtSec }
            override fun applyRefreshedSession(
                accessKey: String, refreshToken: String, expiresAtSec: Long, cookies: Map<String, String>,
            ) { committed++ }
        }
        val gateway = object : OAuthTokenGateway {
            override suspend fun oauthInfo(accessKey: String) = JSONObject("""{"code":0,"data":{"expires_in":1000}}""")
            override suspend fun refreshToken(accessKey: String, refreshToken: String) = FakeGateway().refreshResponse
            override suspend fun confirmRefresh(accessKey: String, refreshToken: String, mid: Long, session: String): JSONObject {
                // 模拟刷新过程中用户切换至账号 B
                gen = 2L
                activeMid = 20099L
                return JSONObject("""{"code":0}""")
            }
        }
        val refresher = OAuthTokenRefresher(
            store = store,
            gateway = gateway,
            clockMs = { nowMs },
            readRetryAtMs = { retryAt },
            writeRetryAtMs = { retryAt = it },
        )
        assertFalse(refresher.refreshIfNeeded())
        assertEquals(0, store.committed)
        assertEquals(0L, retryAt)
    }
}
