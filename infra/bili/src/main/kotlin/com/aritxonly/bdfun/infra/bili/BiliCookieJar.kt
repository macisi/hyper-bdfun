package com.aritxonly.bdfun.infra.bili

import android.content.Context
import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class BiliCookieJar internal constructor(private val prefs: SharedPreferences) : CookieJar {
    constructor(context: Context) : this(context.getSharedPreferences("bili_session", Context.MODE_PRIVATE))
    private val cookies = ConcurrentHashMap<String, Cookie>()
    private val sessionGenerationCounter = AtomicLong(0L)
    @Volatile
    private var cachedRefreshToken: String = prefs.getString(KEY_OAUTH_REFRESH, null).orEmpty()
    @Volatile
    private var cachedExpiresAtSec: Long = prefs.getLong(KEY_OAUTH_EXPIRES_AT, 0L)

    val sessionGeneration: Long get() = sessionGenerationCounter.get()

    init {
        val now = System.currentTimeMillis()
        prefs.getString(KEY_COOKIES, null)?.lineSequence()?.forEach { line ->
            val parts = line.split('\t')
            if (parts.size >= 5) {
                runCatching {
                    val builder = Cookie.Builder()
                        .name(parts[0])
                        .value(parts[1])
                        .domain(parts[2].removePrefix("."))
                        .path(parts[3])
                    if (parts[4].toLongOrNull()?.let { it > 0 } == true) {
                        builder.expiresAt(parts[4].toLong())
                    }
                    val cookie = builder.build()
                    if (!cookie.isExpired(now)) {
                        cookies[cookie.name] = cookie
                    }
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isBilibiliHost(url.host)) return emptyList()
        val now = System.currentTimeMillis()
        return cookies.values.filter { cookie ->
            !cookie.isExpired(now) && cookie.matches(url)
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty() || !isBilibiliHost(url.host)) return
        val now = System.currentTimeMillis()
        synchronized(this) {
            var changed = false
            cookies.forEach {
                if (it.name.isBlank()) return@forEach
                if (it.isExpired(now) || it.value.isEmpty()) {
                    if (this.cookies.remove(it.name) != null) changed = true
                } else {
                    // B 站几乎每个响应都下发 Cookie；值没变就别再整份序列化写盘。
                    val previous = this.cookies[it.name]
                    if (previous == null || previous.value != it.value || previous.expiresAt != it.expiresAt) {
                        this.cookies[it.name] = it
                        changed = true
                    }
                }
            }
            if (changed) persist()
        }
    }

    fun put(name: String, value: String, domain: String = "bilibili.com") {
        if (name.isBlank()) return
        synchronized(this) {
            if (value.isNotBlank() && cookies[name]?.value == value) return
            cookies[name] = Cookie.Builder()
                .name(name)
                .value(value)
                .domain(domain)
                .path("/")
                .build()
            persist()
        }
    }

    internal fun replaceWebSession(values: Map<String, String>, verifiedMid: Long) {
        synchronized(this) {
            val sameAccount = mid == verifiedMid
            val replacement = (values + ("DedeUserID" to verifiedMid.toString())).mapValues { (name, value) ->
                Cookie.Builder().name(name).value(value).domain("bilibili.com").path("/").build()
            }
            val appAccess = cookies["access_key"]?.takeIf { sameAccount && !it.isExpired(System.currentTimeMillis()) }
            cookies.clear()
            cookies.putAll(replacement)
            if (appAccess != null) cookies[appAccess.name] = appAccess
            if (!sameAccount) {
                cachedRefreshToken = ""
                cachedExpiresAtSec = 0L
            }
            sessionGenerationCounter.incrementAndGet()
            prefs.edit()
                .putString(KEY_COOKIES, encodeCookies())
                .apply {
                    if (!sameAccount) {
                        remove(KEY_OAUTH_REFRESH)
                        remove(KEY_OAUTH_EXPIRES_AT)
                    }
                }
                .apply()
        }
    }

    internal fun replaceTvSession(
        tvCookies: Map<String, String>,
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
    ) {
        synchronized(this) {
            cookies.clear()
            tvCookies.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) {
                    cookies[name] = buildCookie(name, value)
                }
            }
            if (accessKey.isNotBlank()) {
                cookies["access_key"] = buildCookie("access_key", accessKey)
            }
            cachedRefreshToken = refreshToken
            cachedExpiresAtSec = expiresAtSec
            sessionGenerationCounter.incrementAndGet()
            prefs.edit()
                .putString(KEY_COOKIES, encodeCookies())
                .apply {
                    if (refreshToken.isNotBlank()) {
                        putString(KEY_OAUTH_REFRESH, refreshToken)
                        putLong(KEY_OAUTH_EXPIRES_AT, expiresAtSec)
                    } else {
                        remove(KEY_OAUTH_REFRESH)
                        remove(KEY_OAUTH_EXPIRES_AT)
                    }
                }
                .apply()
        }
    }

    internal fun oauthRefreshToken(): String = cachedRefreshToken

    internal fun oauthExpiresAtSec(): Long = cachedExpiresAtSec

    internal fun saveOAuthTokenMetadata(refreshToken: String, expiresAtSec: Long) {
        synchronized(this) {
            cachedRefreshToken = refreshToken
            cachedExpiresAtSec = expiresAtSec
            prefs.edit()
                .putString(KEY_OAUTH_REFRESH, refreshToken)
                .putLong(KEY_OAUTH_EXPIRES_AT, expiresAtSec)
                .apply()
        }
    }

    internal fun saveOAuthExpiresAtSec(expiresAtSec: Long) {
        synchronized(this) {
            cachedExpiresAtSec = expiresAtSec
            prefs.edit().putLong(KEY_OAUTH_EXPIRES_AT, expiresAtSec).apply()
        }
    }

    internal fun applyRefreshedOAuthSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        refreshedCookies: Map<String, String>,
        expectedGeneration: Long = sessionGeneration,
    ): Boolean {
        synchronized(this) {
            // 刷新或换票跨网络请求期间若已退出或切换账号，原子拒收避免僵尸重登或跨账号覆盖。
            if (sessionGenerationCounter.get() != expectedGeneration) return false
            if (accessKey.isNotBlank()) {
                cookies["access_key"] = buildCookie("access_key", accessKey)
            }
            refreshedCookies.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) {
                    cookies[name] = buildCookie(name, value)
                }
            }
            cachedRefreshToken = refreshToken
            cachedExpiresAtSec = expiresAtSec
            prefs.edit()
                .putString(KEY_COOKIES, encodeCookies())
                .putString(KEY_OAUTH_REFRESH, refreshToken)
                .putLong(KEY_OAUTH_EXPIRES_AT, expiresAtSec)
                .apply()
            return true
        }
    }

    internal fun applyExchangedOAuthSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        exchangedCookies: Map<String, String>,
        expectedGeneration: Long,
    ): Boolean {
        synchronized(this) {
            if (sessionGenerationCounter.get() != expectedGeneration) return false
            if (refreshToken.isNotBlank()) {
                return applyRefreshedOAuthSession(
                    accessKey, refreshToken, expiresAtSec, exchangedCookies, expectedGeneration,
                )
            }
            if (accessKey.isNotBlank()) {
                cookies["access_key"] = buildCookie("access_key", accessKey)
            }
            exchangedCookies.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) {
                    cookies[name] = buildCookie(name, value)
                }
            }
            persist()
            return true
        }
    }

    fun value(name: String): String {
        val cookie = cookies[name] ?: return ""
        return if (cookie.isExpired(System.currentTimeMillis())) "" else cookie.value
    }

    /** 拼成 Cookie 请求头；播放器直接拉流时也要带，否则部分 CDN 会 403。 */
    fun header(): String {
        val now = System.currentTimeMillis()
        return cookies.values
            .filterNot { it.isExpired(now) }
            .joinToString("; ") { "${it.name}=${it.value}" }
    }

    val csrf: String get() = value("bili_jct")

    val hasSession: Boolean get() = value("SESSDATA").isNotBlank()

    val mid: Long get() = value("DedeUserID").toLongOrNull() ?: 0L

    fun clear() {
        synchronized(this) {
            cookies.clear()
            cachedRefreshToken = ""
            cachedExpiresAtSec = 0L
            sessionGenerationCounter.incrementAndGet()
            prefs.edit()
                .remove(KEY_COOKIES)
                .remove(KEY_OAUTH_REFRESH)
                .remove(KEY_OAUTH_EXPIRES_AT)
                .apply()
        }
    }

    private fun isBilibiliHost(host: String): Boolean {
        val lower = host.lowercase()
        return lower == "bilibili.com" || lower.endsWith(".bilibili.com")
    }

    private fun Cookie.isExpired(now: Long): Boolean =
        expiresAt != Long.MAX_VALUE && expiresAt <= now

    private fun buildCookie(name: String, value: String, domain: String = "bilibili.com"): Cookie =
        Cookie.Builder().name(name).value(value).domain(domain).path("/").build()

    private fun encodeCookies(): String = cookies.values.joinToString("\n") {
        listOf(
            it.name,
            it.value,
            it.domain,
            it.path,
            if (it.expiresAt == Long.MAX_VALUE) "0" else it.expiresAt.toString(),
        ).joinToString("\t")
    }

    private fun persist() {
        prefs.edit().putString(KEY_COOKIES, encodeCookies()).apply()
    }

    private companion object {
        const val KEY_COOKIES = "cookies_v1"
        const val KEY_OAUTH_REFRESH = "oauth_refresh_v1"
        const val KEY_OAUTH_EXPIRES_AT = "oauth_expires_at_v1"
    }
}
