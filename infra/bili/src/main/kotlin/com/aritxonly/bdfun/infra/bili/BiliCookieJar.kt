package com.aritxonly.bdfun.infra.bili

import android.content.Context
import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

class BiliCookieJar(context: Context) : CookieJar {
    private val prefs: SharedPreferences = context.getSharedPreferences("bili_session", Context.MODE_PRIVATE)
    private val cookies = ConcurrentHashMap<String, Cookie>()
    @Volatile
    private var cachedRefreshToken: String = prefs.getString(KEY_OAUTH_REFRESH, null).orEmpty()
    @Volatile
    private var cachedExpiresAtSec: Long = prefs.getLong(KEY_OAUTH_EXPIRES_AT, 0L)

    init {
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
                    cookies[cookie.name] = cookie
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!url.host.endsWith("bilibili.com")) return emptyList()
        val now = System.currentTimeMillis()
        return cookies.values.filter { cookie ->
            (cookie.expiresAt == Long.MAX_VALUE || cookie.expiresAt > now) && cookie.matches(url)
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        var changed = false
        cookies.forEach {
            if (it.name.isNotBlank()) {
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

    fun put(name: String, value: String, domain: String = "bilibili.com") {
        if (name.isBlank()) return
        if (value.isNotBlank() && cookies[name]?.value == value) return
        cookies[name] = Cookie.Builder()
            .name(name)
            .value(value)
            .domain(domain)
            .path("/")
            .build()
        persist()
    }

    internal fun replaceWebSession(values: Map<String, String>, verifiedMid: Long) {
        val sameAccount = mid == verifiedMid
        val replacement = (values + ("DedeUserID" to verifiedMid.toString())).mapValues { (name, value) ->
            Cookie.Builder().name(name).value(value).domain("bilibili.com").path("/").build()
        }
        val appAccess = cookies["access_key"]?.takeIf { sameAccount }
        cookies.clear()
        cookies.putAll(replacement)
        if (appAccess != null) cookies[appAccess.name] = appAccess
        if (!sameAccount) {
            cachedRefreshToken = ""
            cachedExpiresAtSec = 0L
        }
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

    internal fun oauthRefreshToken(): String = cachedRefreshToken

    internal fun oauthExpiresAtSec(): Long = cachedExpiresAtSec

    internal fun saveOAuthTokenMetadata(refreshToken: String, expiresAtSec: Long) {
        cachedRefreshToken = refreshToken
        cachedExpiresAtSec = expiresAtSec
        prefs.edit()
            .putString(KEY_OAUTH_REFRESH, refreshToken)
            .putLong(KEY_OAUTH_EXPIRES_AT, expiresAtSec)
            .apply()
    }

    internal fun saveOAuthExpiresAtSec(expiresAtSec: Long) {
        cachedExpiresAtSec = expiresAtSec
        prefs.edit().putLong(KEY_OAUTH_EXPIRES_AT, expiresAtSec).apply()
    }

    internal fun applyRefreshedOAuthSession(
        accessKey: String,
        refreshToken: String,
        expiresAtSec: Long,
        refreshedCookies: Map<String, String>,
    ) {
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
    }

    fun value(name: String): String = cookies[name]?.value.orEmpty()

    /** 拼成 Cookie 请求头；播放器直接拉流时也要带，否则部分 CDN 会 403。 */
    fun header(): String = cookies.values.joinToString("; ") { "${it.name}=${it.value}" }

    val csrf: String get() = value("bili_jct")

    val hasSession: Boolean get() = value("SESSDATA").isNotBlank()

    val mid: Long get() = value("DedeUserID").toLongOrNull() ?: 0L

    fun clear() {
        cookies.clear()
        cachedRefreshToken = ""
        cachedExpiresAtSec = 0L
        prefs.edit()
            .remove(KEY_COOKIES)
            .remove(KEY_OAUTH_REFRESH)
            .remove(KEY_OAUTH_EXPIRES_AT)
            .apply()
    }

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
