package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.objects
import com.aritxonly.bdfun.infra.bili.mapper.s
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject

internal const val WEB_TOKEN_EXCHANGE_COOLDOWN_MS = 30L * 60_000L
private const val WEB_CONFIRM_BUILD = "7082000"
private const val WEB_EXCHANGE_POLL_ATTEMPTS = 2
private const val WEB_EXCHANGE_POLL_DELAY_MS = 250L

private val WebExchangeCookieAllowlist = setOf(
    "SESSDATA",
    "bili_jct",
    "DedeUserID",
    "DedeUserID__ckMd5",
    "sid",
)

private val RetryablePollCodes = setOf(86039, 86090)

internal interface WebToAppTokenStore {
    val mid: Long
    val sessionGeneration: Long get() = 0L
    val hasWebSession: Boolean
    val csrf: String
    val accessKey: String
    fun applyExchangedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
    )
    fun applyExchangedSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        cookies: Map<String, String>,
        expectedGeneration: Long,
    ): Boolean {
        if (sessionGeneration != expectedGeneration) return false
        applyExchangedSession(accessKey, refreshToken, expiresAtSec, cookies)
        return true
    }
}

internal interface WebToAppTokenGateway {
    suspend fun requestAuthCode(): JSONObject
    suspend fun confirmAuthCode(authCode: String, csrf: String): JSONObject
    suspend fun pollAuthCode(authCode: String): JSONObject
}

internal data class ParsedWebToAppToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long,
    val cookies: Map<String, String>,
)

internal fun parseWebToAppAuthCode(root: JSONObject): String? {
    if (root.optInt("code", -1) != 0) return null
    return root.optJSONObject("data")?.s("auth_code")?.takeIf { it.isNotBlank() }
}

internal fun parseWebToAppPollPayload(root: JSONObject, expectedMid: Long = 0L): ParsedWebToAppToken? {
    if (root.optInt("code", -1) != 0) return null
    val data = root.optJSONObject("data") ?: return null
    val tokenInfo = data.optJSONObject("token_info")
    val responseMid = data.optLong("mid", 0L).takeIf { it > 0L }
        ?: tokenInfo?.optLong("mid", 0L)?.takeIf { it > 0L }
        ?: 0L
    if (expectedMid > 0L && responseMid > 0L && responseMid != expectedMid) return null

    val accessToken = data.s("access_token")
        .ifBlank { tokenInfo?.s("access_token").orEmpty() }
    if (accessToken.isBlank()) return null

    val refreshToken = data.s("refresh_token")
        .ifBlank { tokenInfo?.s("refresh_token").orEmpty() }
    val expiresInSec = data.optLong("expires_in", 0L).takeIf { it > 0L }
        ?: tokenInfo?.optLong("expires_in", 0L)?.takeIf { it > 0L }
        ?: 0L

    val cookies = linkedMapOf<String, String>()
    data.optJSONObject("cookie_info")?.optJSONArray("cookies").objects().forEach { item ->
        val name = item.s("name")
        val value = item.s("value")
        if (name in WebExchangeCookieAllowlist && value.isNotBlank()) {
            cookies[name] = value
        }
    }
    return ParsedWebToAppToken(accessToken, refreshToken, expiresInSec, cookies)
}

/**
 * 利用已验证的 Web 会话（SESSDATA + bili_jct）通过 HD 端二维码协议静默换取 App OAuth access_key。
 * 失败时保持原有 Web 会话完整并进入冷却期，避免阻塞登录或频繁重试。
 */
internal class WebToAppTokenExchanger(
    private val store: WebToAppTokenStore,
    private val gateway: WebToAppTokenGateway,
    private val mutex: Mutex = Mutex(),
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val sleepMs: suspend (Long) -> Unit = ::delay,
    private val readRetryAtMs: () -> Long = { 0L },
    private val writeRetryAtMs: (Long) -> Unit = {},
    private val onCommitted: () -> Unit = {},
    private val onLog: (String) -> Unit = {},
) {
    private fun updateRetryAtMs(expectedGen: Long, value: Long) {
        if (store.sessionGeneration == expectedGen) writeRetryAtMs(value)
    }

    suspend fun ensureAccessKey(force: Boolean = false): Boolean {
        val nowMs = clockMs()
        if (!canAttempt(nowMs, force)) return false
        return mutex.withLock {
            val currentMs = clockMs()
            if (!canAttempt(currentMs, force)) return@withLock false
            val expectedGen = store.sessionGeneration
            try {
                executeExchange(currentMs, expectedGen)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                updateRetryAtMs(expectedGen, currentMs + WEB_TOKEN_EXCHANGE_COOLDOWN_MS)
                onLog("web-to-app-exchange-error: ${e.message}")
                false
            }
        }
    }

    private fun canAttempt(nowMs: Long, force: Boolean): Boolean {
        if (!store.hasWebSession || store.mid <= 0L || store.csrf.isBlank()) return false
        if (store.accessKey.isNotBlank()) return false
        return force || nowMs >= readRetryAtMs()
    }

    private suspend fun executeExchange(nowMs: Long, expectedGen: Long): Boolean {
        val expectedMid = store.mid
        if (expectedMid <= 0L) return false
        val authCode = parseWebToAppAuthCode(gateway.requestAuthCode()) ?: run {
            updateRetryAtMs(expectedGen, nowMs + WEB_TOKEN_EXCHANGE_COOLDOWN_MS)
            onLog("web-to-app-exchange-failed: auth_code")
            return false
        }
        val confirmRoot = gateway.confirmAuthCode(authCode, store.csrf)
        if (confirmRoot.optInt("code", -1) != 0) {
            updateRetryAtMs(expectedGen, nowMs + WEB_TOKEN_EXCHANGE_COOLDOWN_MS)
            onLog("web-to-app-exchange-failed: confirm code=${confirmRoot.optInt("code", -1)}")
            return false
        }
        val parsed = pollForToken(authCode, expectedMid) ?: run {
            updateRetryAtMs(expectedGen, nowMs + WEB_TOKEN_EXCHANGE_COOLDOWN_MS)
            onLog("web-to-app-exchange-failed: poll")
            return false
        }
        if (store.sessionGeneration != expectedGen || store.mid != expectedMid) return false
        val expiresAtSec = if (parsed.expiresInSec > 0L) (nowMs / 1000L) + parsed.expiresInSec else 0L
        val committed = store.applyExchangedSession(
            accessKey = parsed.accessToken,
            refreshToken = parsed.refreshToken,
            expiresAtSec = expiresAtSec,
            cookies = parsed.cookies,
            expectedGeneration = expectedGen,
        )
        if (!committed) return false
        updateRetryAtMs(expectedGen, 0L)
        onCommitted()
        onLog("web-to-app-exchange-committed mid=$expectedMid")
        return true
    }

    private suspend fun pollForToken(authCode: String, expectedMid: Long): ParsedWebToAppToken? {
        for (attempt in 0 until WEB_EXCHANGE_POLL_ATTEMPTS) {
            val pollRoot = gateway.pollAuthCode(authCode)
            val parsed = parseWebToAppPollPayload(pollRoot, expectedMid = expectedMid)
            if (parsed != null) return parsed
            val code = pollRoot.optInt("code", -1)
            if (code !in RetryablePollCodes || attempt >= WEB_EXCHANGE_POLL_ATTEMPTS - 1) return null
            sleepMs(WEB_EXCHANGE_POLL_DELAY_MS)
        }
        return null
    }
}

internal suspend fun BiliApiContext.ensureAppAccessKeyFromWebSession(
    force: Boolean = false,
): Boolean = withContext(Dispatchers.IO) {
    val exchanger = WebToAppTokenExchanger(
        store = BiliCookieWebToAppTokenStore(cookieJar),
        gateway = BiliWebToAppTokenGateway(this@ensureAppAccessKeyFromWebSession),
        mutex = webTokenExchangeMutex,
        readRetryAtMs = { webTokenExchangeRetryAtMs },
        writeRetryAtMs = { webTokenExchangeRetryAtMs = it },
        onCommitted = {
            wbiSigner.clear()
            appFeedCursor.reset()
        },
        onLog = { msg -> log("AUTH", msg) },
    )
    exchanger.ensureAccessKey(force = force)
}

internal fun BiliApiContext.resetWebTokenExchangeCooldown() {
    webTokenExchangeRetryAtMs = 0L
}

private class BiliCookieWebToAppTokenStore(private val cookieJar: BiliCookieJar) : WebToAppTokenStore {
    override val mid: Long get() = cookieJar.mid
    override val sessionGeneration: Long get() = cookieJar.sessionGeneration
    override val hasWebSession: Boolean get() = cookieJar.hasSession
    override val csrf: String get() = cookieJar.csrf
    override val accessKey: String get() = cookieJar.value("access_key")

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

private class BiliWebToAppTokenGateway(private val ctx: BiliApiContext) : WebToAppTokenGateway {
    private val hdHeaders = mapOf("app-key" to HdClientIdentity.mobiApp)

    override suspend fun requestAuthCode(): JSONObject {
        val params = HdClientIdentity.qrParams(ctx.appSigner)
        return ctx.rawRequest(
            path = "/x/passport-tv-login/qrcode/auth_code",
            params = params,
            base = BILI_PASSPORT,
            method = "POST",
            userAgent = HdClientIdentity.userAgent,
            headers = hdHeaders,
        )
    }

    override suspend fun confirmAuthCode(authCode: String, csrf: String): JSONObject {
        ctx.ensureBuvid()
        val form = FormBody.Builder()
            .add("auth_code", authCode)
            .add("build", WEB_CONFIRM_BUILD)
            .add("csrf", csrf)
            .build()
        val request = Request.Builder()
            .url("$BILI_PASSPORT/x/passport-tv-login/h5/qrcode/confirm")
            .header("User-Agent", BILI_UA)
            .header("Referer", "$BILI_PASSPORT/")
            .header("Origin", BILI_PASSPORT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .post(form)
            .build()
        return ctx.http.execute(request, "POST", tolerateEmptyBody = false)
    }

    override suspend fun pollAuthCode(authCode: String): JSONObject {
        val params = HdClientIdentity.qrParams(ctx.appSigner, authCode)
        return ctx.rawRequest(
            path = "/x/passport-tv-login/qrcode/poll",
            params = params,
            base = BILI_PASSPORT,
            method = "POST",
            userAgent = HdClientIdentity.userAgent,
            headers = hdHeaders,
        )
    }
}
