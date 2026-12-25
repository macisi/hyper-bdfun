package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal const val OAUTH_REFRESH_THRESHOLD_SEC = 5L * 86_400L
internal const val OAUTH_FAILURE_COOLDOWN_MS = 6L * 3_600_000L

internal interface OAuthTokenStore {
    val mid: Long
    val accessKey: String
    val refreshToken: String
    val expiresAtSec: Long
    fun saveExpiresAtSec(expiresAtSec: Long)
    fun applyRefreshedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
    )
}

internal interface OAuthTokenGateway {
    suspend fun oauthInfo(accessKey: String): JSONObject
    suspend fun refreshToken(accessKey: String, refreshToken: String): JSONObject
    suspend fun confirmRefresh(accessKey: String, refreshToken: String, mid: Long, session: String): JSONObject
}

private val OauthCookieAllowlist = setOf(
    "SESSDATA",
    "bili_jct",
    "DedeUserID",
    "DedeUserID__ckMd5",
    "sid",
)

internal class OAuthTokenRefresher(
    private val store: OAuthTokenStore,
    private val gateway: OAuthTokenGateway,
    private val mutex: Mutex = Mutex(),
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val onCommitted: () -> Unit = {},
    private val onLog: (String) -> Unit = {},
) {
    @Volatile
    private var retryAtMs: Long = 0L

    suspend fun refreshIfNeeded(): Boolean {
        val nowMs = clockMs()
        if (!canAttempt(nowMs)) return false
        return mutex.withLock {
            val currentMs = clockMs()
            if (!canAttempt(currentMs)) return@withLock false
            try {
                executeRefresh(currentMs)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                retryAtMs = currentMs + OAUTH_FAILURE_COOLDOWN_MS
                onLog("oauth-refresh-error: ${e.message}")
                false
            }
        }
    }

    private fun canAttempt(nowMs: Long): Boolean {
        if (store.accessKey.isBlank() || store.refreshToken.isBlank()) return false
        return nowMs >= retryAtMs
    }

    private suspend fun executeRefresh(nowMs: Long): Boolean {
        val nowSec = nowMs / 1000L
        var expiresAt = store.expiresAtSec
        if (expiresAt <= 0L) {
            val infoRoot = gateway.oauthInfo(store.accessKey)
            val expiresIn = parseOAuthInfoExpiresIn(infoRoot) ?: run {
                retryAtMs = nowMs + OAUTH_FAILURE_COOLDOWN_MS
                return false
            }
            expiresAt = nowSec + expiresIn
            store.saveExpiresAtSec(expiresAt)
        }
        if ((expiresAt - nowSec) >= OAUTH_REFRESH_THRESHOLD_SEC) return false

        val oldAccessKey = store.accessKey
        val oldRefreshToken = store.refreshToken
        val refreshRoot = gateway.refreshToken(oldAccessKey, oldRefreshToken)
        val parsed = parseOAuthRefreshPayload(refreshRoot) ?: run {
            retryAtMs = nowMs + OAUTH_FAILURE_COOLDOWN_MS
            return false
        }
        val confirmRoot = gateway.confirmRefresh(
            accessKey = oldAccessKey,
            refreshToken = oldRefreshToken,
            mid = store.mid,
            session = parsed.sessdata,
        )
        if (confirmRoot.optInt("code", -1) != 0) {
            retryAtMs = nowMs + OAUTH_FAILURE_COOLDOWN_MS
            return false
        }
        store.applyRefreshedSession(
            accessKey = parsed.accessToken,
            refreshToken = parsed.refreshToken,
            expiresAtSec = nowSec + parsed.expiresInSec,
            cookies = parsed.cookies,
        )
        onCommitted()
        onLog("oauth-refresh-committed mid=${store.mid}")
        return true
    }
}

internal data class ParsedOAuthRefreshPayload(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long,
    val sessdata: String,
    val cookies: Map<String, String>,
)

internal fun parseOAuthInfoExpiresIn(root: JSONObject): Long? {
    if (root.optInt("code", -1) != 0) return null
    val expiresIn = root.optJSONObject("data")?.optLong("expires_in", 0L) ?: 0L
    return expiresIn.takeIf { it > 0L }
}

internal fun parseOAuthRefreshPayload(root: JSONObject): ParsedOAuthRefreshPayload? {
    if (root.optInt("code", -1) != 0) return null
    val data = root.optJSONObject("data") ?: return null
    if (data.optInt("status", -1) != 0) return null
    val tokenInfo = data.optJSONObject("token_info") ?: return null
    val accessToken = tokenInfo.s("access_token")
    val refreshToken = tokenInfo.s("refresh_token")
    val expiresInSec = tokenInfo.optLong("expires_in", 0L)
    if (accessToken.isBlank() || refreshToken.isBlank() || expiresInSec <= 0L) return null

    val cookies = linkedMapOf<String, String>()
    data.optJSONObject("cookie_info")?.optJSONArray("cookies").objects().forEach { item ->
        val name = item.s("name")
        val value = item.s("value")
        if (name in OauthCookieAllowlist && value.isNotBlank()) cookies[name] = value
    }
    val sessdata = cookies["SESSDATA"].orEmpty()
    if (sessdata.isBlank()) return null
    return ParsedOAuthRefreshPayload(accessToken, refreshToken, expiresInSec, sessdata, cookies)
}

internal suspend fun BiliApiContext.refreshOAuthTokenIfNeeded(): Boolean = withContext(Dispatchers.IO) {
    if (isLoggedIn && cookieJar.value("access_key").isBlank()) {
        if (ensureAppAccessKeyFromWebSession()) return@withContext true
    }
    val nowMs = System.currentTimeMillis()
    if (nowMs < tokenRefreshRetryAtMs) return@withContext false
    val store = BiliCookieOAuthTokenStore(cookieJar)
    val refresher = OAuthTokenRefresher(
        store = store,
        gateway = BiliOAuthTokenGateway(this@refreshOAuthTokenIfNeeded),
        mutex = tokenRefreshMutex,
        onCommitted = { wbiSigner.clear() },
        onLog = { msg -> if (debug) log("AUTH", msg) },
    )
    val refreshed = refresher.refreshIfNeeded()
    if (!refreshed && store.accessKey.isNotBlank() && store.refreshToken.isNotBlank()) {
        val expiresAt = store.expiresAtSec
        if (expiresAt <= 0L || (expiresAt - nowMs / 1000L) < OAUTH_REFRESH_THRESHOLD_SEC) {
            tokenRefreshRetryAtMs = nowMs + OAUTH_FAILURE_COOLDOWN_MS
        }
    }
    refreshed
}

private class BiliCookieOAuthTokenStore(private val cookieJar: BiliCookieJar) : OAuthTokenStore {
    override val mid: Long get() = cookieJar.mid
    override val accessKey: String get() = cookieJar.value("access_key")
    override val refreshToken: String get() = cookieJar.oauthRefreshToken()
    override val expiresAtSec: Long get() = cookieJar.oauthExpiresAtSec()
    override fun saveExpiresAtSec(expiresAtSec: Long) = cookieJar.saveOAuthExpiresAtSec(expiresAtSec)
    override fun applyRefreshedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
    ) = cookieJar.applyRefreshedOAuthSession(accessKey, refreshToken, expiresAtSec, cookies)
}

private class BiliOAuthTokenGateway(private val ctx: BiliApiContext) : OAuthTokenGateway {
    private val headers = mapOf("app-key" to HdClientIdentity.mobiApp)

    override suspend fun oauthInfo(accessKey: String): JSONObject {
        val params = linkedMapOf<String, String>()
        ctx.appSigner.sign(params, BILI_APP_KEY, BILI_APP_SEC, accessKey)
        return ctx.rawRequest(
            path = "/x/passport-login/oauth2/info",
            params = params,
            base = BILI_PASSPORT,
            userAgent = HdClientIdentity.userAgent,
            headers = headers,
        )
    }

    override suspend fun refreshToken(accessKey: String, refreshToken: String): JSONObject {
        val params = linkedMapOf("refresh_token" to refreshToken)
        ctx.appSigner.sign(params, BILI_APP_KEY, BILI_APP_SEC, accessKey)
        return ctx.rawRequest(
            path = "/x/passport-login/oauth2/refresh_token",
            params = params,
            base = BILI_PASSPORT,
            method = "POST",
            userAgent = HdClientIdentity.userAgent,
            headers = headers,
        )
    }

    override suspend fun confirmRefresh(
        accessKey: String,
        refreshToken: String,
        mid: Long,
        session: String,
    ): JSONObject {
        val params = linkedMapOf(
            "refresh_token" to refreshToken,
            "mid" to mid.toString(),
            "session" to session,
        )
        ctx.appSigner.sign(params, BILI_APP_KEY, BILI_APP_SEC, accessKey)
        return ctx.rawRequest(
            path = "/x/passport-login/confirm/refresh",
            params = params,
            base = BILI_PASSPORT,
            method = "POST",
            userAgent = HdClientIdentity.userAgent,
            headers = headers,
        )
    }
}
