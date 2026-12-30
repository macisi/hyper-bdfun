package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.objects
import com.aritxonly.bdfun.infra.bili.mapper.s
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import org.json.JSONObject

internal object BiliSessionCookieNames {
    val oauthSession = setOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")
    val webLogin = oauthSession + setOf("buvid3", "buvid4", "b_nut")
}

internal class BiliSessionCoordinator(
    private val cookieJar: BiliCookieJar,
    oauthGateway: OAuthTokenGateway,
    webExchangeGateway: WebToAppTokenGateway,
    private val onFullAccountReset: (clearBuvidCooldown: Boolean) -> Unit,
    private val onTokenCommitted: () -> Unit,
    private val clockMs: () -> Long = System::currentTimeMillis,
    sleepMs: suspend (Long) -> Unit = ::delay,
    onLog: (String) -> Unit = {},
) {
    private val tokenRefreshMutex = Mutex()
    @Volatile
    private var tokenRefreshRetryAtMs = 0L

    private val webTokenExchangeMutex = Mutex()
    @Volatile
    private var webTokenExchangeRetryAtMs = 0L

    private val tokenStore = BiliCookieSessionTokenStore(cookieJar)

    private val oauthRefresher = OAuthTokenRefresher(
        store = tokenStore,
        gateway = oauthGateway,
        mutex = tokenRefreshMutex,
        clockMs = clockMs,
        readRetryAtMs = { tokenRefreshRetryAtMs },
        writeRetryAtMs = { tokenRefreshRetryAtMs = it },
        onCommitted = onTokenCommitted,
        onLog = onLog,
    )

    private val webToAppExchanger = WebToAppTokenExchanger(
        store = tokenStore,
        gateway = webExchangeGateway,
        mutex = webTokenExchangeMutex,
        clockMs = clockMs,
        sleepMs = sleepMs,
        readRetryAtMs = { webTokenExchangeRetryAtMs },
        writeRetryAtMs = { webTokenExchangeRetryAtMs = it },
        onCommitted = onTokenCommitted,
        onLog = onLog,
    )

    fun commitTvLogin(data: JSONObject) {
        val tvCookies = linkedMapOf<String, String>()
        data.optJSONObject("cookie_info")
            ?.optJSONArray("cookies")
            .objects()
            .forEach { cookie ->
                val name = cookie.s("name")
                val value = cookie.s("value")
                if (name.isNotBlank() && value.isNotBlank()) tvCookies[name] = value
            }
        val tokenInfo = data.optJSONObject("token_info")
        // access_key 也存进同一个 cookie 容器，App 签名和退出登录都走它。
        val accessKey = data.s("access_token")
            .ifBlank { tokenInfo?.s("access_token").orEmpty() }
        val refreshToken = data.s("refresh_token")
            .ifBlank { tokenInfo?.s("refresh_token").orEmpty() }
        val expiresInSec = data.optLong("expires_in", 0L).takeIf { it > 0L }
            ?: tokenInfo?.optLong("expires_in", 0L)?.takeIf { it > 0L }
            ?: 0L
        val expiresAtSec = if (refreshToken.isNotBlank() && expiresInSec > 0L) {
            (clockMs() / 1000L) + expiresInSec
        } else {
            0L
        }
        cookieJar.replaceTvSession(tvCookies, accessKey, refreshToken, expiresAtSec)
        resetCooldowns()
        onFullAccountReset(false)
    }

    suspend fun commitWebLogin(cookies: Map<String, String>, verifiedMid: Long): Boolean {
        cookieJar.replaceWebSession(cookies, verifiedMid)
        resetCooldowns()
        onFullAccountReset(false)
        return ensureAppAccessKeyFromWebSession(force = true)
    }

    fun logout() {
        cookieJar.clear()
        resetCooldowns()
        onFullAccountReset(true)
    }

    suspend fun refreshOAuthTokenIfNeeded(): Boolean {
        if (cookieJar.hasSession && cookieJar.value("access_key").isBlank()) {
            if (ensureAppAccessKeyFromWebSession()) return true
        }
        return oauthRefresher.refreshIfNeeded()
    }

    suspend fun ensureAppAccessKeyFromWebSession(force: Boolean = false): Boolean =
        webToAppExchanger.ensureAccessKey(force = force)

    private fun resetCooldowns() {
        tokenRefreshRetryAtMs = 0L
        webTokenExchangeRetryAtMs = 0L
    }
}

private class BiliCookieSessionTokenStore(
    private val cookieJar: BiliCookieJar,
) : OAuthTokenStore, WebToAppTokenStore {
    override val mid: Long get() = cookieJar.mid
    override val sessionGeneration: Long get() = cookieJar.sessionGeneration
    override val hasWebSession: Boolean get() = cookieJar.hasSession
    override val csrf: String get() = cookieJar.csrf
    override val accessKey: String get() = cookieJar.value("access_key")
    override val refreshToken: String get() = cookieJar.oauthRefreshToken()
    override val expiresAtSec: Long get() = cookieJar.oauthExpiresAtSec()

    override fun saveExpiresAtSec(expiresAtSec: Long) {
        cookieJar.saveOAuthExpiresAtSec(expiresAtSec)
    }

    override fun applyRefreshedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
    ) {
        cookieJar.applyRefreshedOAuthSession(accessKey, refreshToken, expiresAtSec, cookies)
    }

    override fun applyRefreshedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
        expectedGeneration: Long,
    ): Boolean = cookieJar.applyRefreshedOAuthSession(
        accessKey, refreshToken, expiresAtSec, cookies, expectedGeneration,
    )

    override fun applyExchangedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
    ) {
        applyExchangedSession(accessKey, refreshToken, expiresAtSec, cookies, cookieJar.sessionGeneration)
    }

    override fun applyExchangedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
        expectedGeneration: Long,
    ): Boolean = cookieJar.applyExchangedOAuthSession(
        accessKey, refreshToken, expiresAtSec, cookies, expectedGeneration,
    )
}
