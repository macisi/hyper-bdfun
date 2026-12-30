package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.testing.MemorySharedPreferences
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliSessionCoordinatorTest {
    private class RecordingOAuthGateway : OAuthTokenGateway {
        var infoCalls = 0
        var refreshCalls = 0
        var confirmCalls = 0
        var infoResponse = JSONObject("""{"code":0,"data":{"expires_in":172800}}""")
        var refreshResponse = JSONObject(
            """
            {
              "code": 0,
              "data": {
                "status": 0,
                "token_info": {
                  "access_token": "refreshed-ak",
                  "refresh_token": "refreshed-rt",
                  "expires_in": 2592000
                },
                "cookie_info": {
                  "cookies": [
                    {"name": "SESSDATA", "value": "refreshed-sess"},
                    {"name": "bili_jct", "value": "refreshed-csrf"},
                    {"name": "DedeUserID", "value": "10086"},
                    {"name": "sid", "value": "refreshed-sid"}
                  ]
                }
              }
            }
            """.trimIndent(),
        )
        var confirmResponse = JSONObject("""{"code":0}""")
        var onConfirm: (() -> Unit)? = null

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
            onConfirm?.invoke()
            return confirmResponse
        }
    }

    private class RecordingWebExchangeGateway : WebToAppTokenGateway {
        var authCodeCalls = 0
        var confirmCalls = 0
        var pollCalls = 0
        var authCodeResponse = JSONObject("""{"code":0,"data":{"auth_code":"auth-code-1"}}""")
        var confirmResponse = JSONObject("""{"code":0}""")
        var pollResponse = JSONObject(
            """
            {
              "code": 0,
              "data": {
                "mid": 10086,
                "access_token": "exchanged-ak",
                "refresh_token": "exchanged-rt",
                "expires_in": 15552000,
                "cookie_info": {
                  "cookies": [
                    {"name": "SESSDATA", "value": "exchanged-sess"},
                    {"name": "bili_jct", "value": "exchanged-csrf"},
                    {"name": "DedeUserID", "value": "10086"},
                    {"name": "sid", "value": "exchanged-sid"}
                  ]
                }
              }
            }
            """.trimIndent(),
        )
        var onAuthCode: (() -> Unit)? = null

        override suspend fun requestAuthCode(): JSONObject {
            authCodeCalls++
            onAuthCode?.invoke()
            return authCodeResponse
        }

        override suspend fun confirmAuthCode(authCode: String, csrf: String): JSONObject {
            confirmCalls++
            return confirmResponse
        }

        override suspend fun pollAuthCode(authCode: String): JSONObject {
            pollCalls++
            return pollResponse
        }
    }

    @Test fun tvLoginPersistsCredentialsAndResetsAccountStateWithoutClearingBuvidCooldown() {
        val jar = BiliCookieJar(MemorySharedPreferences())
        val fullResets = mutableListOf<Boolean>()
        var tokenCommits = 0
        val coordinator = BiliSessionCoordinator(
            cookieJar = jar,
            oauthGateway = RecordingOAuthGateway(),
            webExchangeGateway = RecordingWebExchangeGateway(),
            onFullAccountReset = { fullResets += it },
            onTokenCommitted = { tokenCommits++ },
            clockMs = { 1_700_000_000_000L },
            sleepMs = {},
        )

        coordinator.commitTvLogin(
            JSONObject(
                """
                {
                  "token_info": {
                    "access_token": "tv-ak",
                    "refresh_token": "tv-rt",
                    "expires_in": 86400
                  },
                  "cookie_info": {
                    "cookies": [
                      {"name": "SESSDATA", "value": "tv-sess"},
                      {"name": "bili_jct", "value": "tv-csrf"},
                      {"name": "DedeUserID", "value": "10086"}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )

        assertEquals(listOf(false), fullResets)
        assertEquals(0, tokenCommits)
        assertEquals("tv-sess", jar.value("SESSDATA"))
        assertEquals("tv-ak", jar.value("access_key"))
        assertEquals("tv-rt", jar.oauthRefreshToken())
        assertEquals(1_700_000_000L + 86_400L, jar.oauthExpiresAtSec())
    }

    @Test fun webLoginResetsAccountStateAndForcesExchangeCleanup() = runBlocking {
        val jar = BiliCookieJar(MemorySharedPreferences())
        val fullResets = mutableListOf<Boolean>()
        var tokenCommits = 0
        val webGateway = RecordingWebExchangeGateway()
        val coordinator = BiliSessionCoordinator(
            cookieJar = jar,
            oauthGateway = RecordingOAuthGateway(),
            webExchangeGateway = webGateway,
            onFullAccountReset = { fullResets += it },
            onTokenCommitted = { tokenCommits++ },
            clockMs = { 1_700_000_000_000L },
            sleepMs = {},
        )

        val exchanged = coordinator.commitWebLogin(
            cookies = mapOf("SESSDATA" to "web-sess", "bili_jct" to "web-csrf"),
            verifiedMid = 10086L,
        )

        assertTrue(exchanged)
        assertEquals(listOf(false), fullResets)
        assertEquals(1, tokenCommits)
        assertEquals(1, webGateway.authCodeCalls)
        assertEquals("exchanged-ak", jar.value("access_key"))
        assertEquals("exchanged-rt", jar.oauthRefreshToken())
    }

    @Test fun refreshAndExchangeSharePostCommitCleanupAndLogoutClearsCooldowns() = runBlocking {
        var nowMs = 1_700_000_000_000L
        val jar = BiliCookieJar(MemorySharedPreferences())
        val fullResets = mutableListOf<Boolean>()
        var tokenCommits = 0
        val oauthGateway = RecordingOAuthGateway()
        val webGateway = RecordingWebExchangeGateway()
        val coordinator = BiliSessionCoordinator(
            cookieJar = jar,
            oauthGateway = oauthGateway,
            webExchangeGateway = webGateway,
            onFullAccountReset = { fullResets += it },
            onTokenCommitted = { tokenCommits++ },
            clockMs = { nowMs },
            sleepMs = {},
        )

        // Failed web exchange enters cooldown
        jar.replaceWebSession(mapOf("SESSDATA" to "web-sess", "bili_jct" to "web-csrf"), verifiedMid = 10086L)
        webGateway.confirmResponse = JSONObject("""{"code":-412}""")
        assertFalse(coordinator.ensureAppAccessKeyFromWebSession())
        assertEquals(0, tokenCommits)
        assertFalse(coordinator.ensureAppAccessKeyFromWebSession())
        assertEquals(1, webGateway.authCodeCalls)

        // Logout clears session, notifies full reset(true), and clears cooldowns for next session
        coordinator.logout()
        assertEquals(listOf(true), fullResets)
        assertEquals("", jar.value("SESSDATA"))

        // Re-login and succeed exchange -> tokenCommits == 1
        webGateway.confirmResponse = JSONObject("""{"code":0}""")
        assertTrue(
            coordinator.commitWebLogin(
                mapOf("SESSDATA" to "web-sess-2", "bili_jct" to "web-csrf-2"),
                verifiedMid = 10086L,
            ),
        )
        assertEquals(2, webGateway.authCodeCalls)
        assertEquals(1, tokenCommits)

        // Force near-expiry and verify OAuth refresh fires the exact same onTokenCommitted callback
        jar.saveOAuthExpiresAtSec((nowMs / 1000L) + 2L * 86_400L)
        assertTrue(coordinator.refreshOAuthTokenIfNeeded())
        assertEquals(1, oauthGateway.refreshCalls)
        assertEquals(2, tokenCommits)
        assertEquals("refreshed-ak", jar.value("access_key"))
    }

    @Test fun staleInFlightRefreshAndExchangeWhenLoggedOutDoNotTriggerPostCommitCleanup() = runBlocking {
        val nowMs = 1_700_000_000_000L
        val jar = BiliCookieJar(MemorySharedPreferences())
        val fullResets = mutableListOf<Boolean>()
        var tokenCommits = 0
        val oauthGateway = RecordingOAuthGateway()
        val webGateway = RecordingWebExchangeGateway()
        val coordinator = BiliSessionCoordinator(
            cookieJar = jar,
            oauthGateway = oauthGateway,
            webExchangeGateway = webGateway,
            onFullAccountReset = { fullResets += it },
            onTokenCommitted = { tokenCommits++ },
            clockMs = { nowMs },
            sleepMs = {},
        )

        // In-flight OAuth refresh invalidated by logout
        jar.replaceTvSession(
            tvCookies = mapOf("SESSDATA" to "tv-sess", "bili_jct" to "tv-csrf", "DedeUserID" to "10086"),
            accessKey = "tv-ak",
            refreshToken = "tv-rt",
            expiresAtSec = (nowMs / 1000L) + 2L * 86_400L,
        )
        oauthGateway.onConfirm = { coordinator.logout() }
        assertFalse(coordinator.refreshOAuthTokenIfNeeded())
        assertEquals(0, tokenCommits)
        assertEquals("", jar.value("access_key"))

        // In-flight web exchange invalidated by logout
        jar.replaceWebSession(mapOf("SESSDATA" to "web-sess", "bili_jct" to "web-csrf"), verifiedMid = 10086L)
        webGateway.onAuthCode = { coordinator.logout() }
        assertFalse(coordinator.ensureAppAccessKeyFromWebSession())
        assertEquals(0, tokenCommits)
        assertEquals("", jar.value("access_key"))
        assertEquals(listOf(true, true), fullResets)
    }

    @Test fun contextResetTokenScopedRuntimeStateClearsBothWbiAndFeedCursor() {
        val jar = BiliCookieJar(MemorySharedPreferences())
        val client = okhttp3.OkHttpClient()
        val ctx = BiliApiContext(
            cookieJar = jar,
            client = client,
            webSocketClient = client,
            initialWbiKeys = "img" to "sub",
        )
        ctx.appFeedCursor.record(
            minIdx = 10L,
            maxIdx = 42L,
            isRefresh = true,
            isInitial = true,
            currentMid = 10086L,
        )
        assertTrue(ctx.wbiSigner.hasKeys)
        assertEquals(42L, ctx.appFeedCursor.nextIdx(requestIndex = 1, isRefresh = true, currentMid = 10086L))

        ctx.resetTokenScopedRuntimeState()

        assertFalse(ctx.wbiSigner.hasKeys)
        assertEquals(0L, ctx.appFeedCursor.nextIdx(requestIndex = 1, isRefresh = true, currentMid = 10086L))
    }
}
