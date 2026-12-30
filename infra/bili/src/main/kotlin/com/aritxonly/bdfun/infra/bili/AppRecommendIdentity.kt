package com.aritxonly.bdfun.infra.bili

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

private const val AURORA_EID_KEY = "ad1va46a7lza"
private const val HEX_DIGITS = "0123456789abcdef"

/**
 * 按 B 站 App 规则生成 x-bili-aurora-eid：mid 字符串逐字节与固定 key 异或后做无填充 Base64。
 * 未登录（mid <= 0）返回空串。
 */
internal fun encodeAuroraEid(mid: Long): String {
    if (mid <= 0L) return ""
    val input = mid.toString().toByteArray(Charsets.UTF_8)
    val key = AURORA_EID_KEY.toByteArray(Charsets.UTF_8)
    val out = ByteArray(input.size) { index ->
        (input[index].toInt() xor key[index % key.size].toInt()).toByte()
    }
    return Base64.getEncoder().withoutPadding().encodeToString(out)
}

/**
 * 为 App 推荐生成稳定的 64 位十六进制指纹：有 buvid3 时由其 SHA-256 派生，否则使用会话随机值。
 */
internal fun deriveAppRecommendFingerprint(buvid: String, fallbackHex: String): String {
    val clean = buvid.trim()
    if (clean.isEmpty()) return fallbackHex
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("hyperbdfun:fp:$clean".toByteArray(Charsets.UTF_8))
    return bytesToHex(digest)
}

/**
 * 生成 B 站标准 x-bili-trace-id：`<32-hex>:<16-hex>:0:0`，尾部嵌入秒级时间戳低 24 位。
 */
internal fun generateBiliTraceId(
    nowMs: Long = System.currentTimeMillis(),
    randomBytes: (Int) -> ByteArray = ::secureRandomBytes,
): String {
    val base = bytesToHex(randomBytes(13)) // 26 hex chars
    val tsLow24 = ((nowMs / 1000L) and 0xFFFFFFL).toString(16).padStart(6, '0')
    val full32 = base + tsLow24
    val tail16 = full32.substring(16)
    return "$full32:$tail16:0:0"
}

internal class AppRecommendSessionIdentity(
    private val randomBytes: (Int) -> ByteArray = ::secureRandomBytes,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var currentSessionId: String = bytesToHex(randomBytes(4))
    @Volatile
    private var fallbackFingerprint: String = bytesToHex(randomBytes(32))

    val sessionId: String get() = currentSessionId

    fun reset() {
        currentSessionId = bytesToHex(randomBytes(4))
        fallbackFingerprint = bytesToHex(randomBytes(32))
    }

    fun fingerprint(buvid: String): String = deriveAppRecommendFingerprint(buvid, fallbackFingerprint)

    fun traceId(): String = generateBiliTraceId(clockMs(), randomBytes)
}

/**
 * 追踪 /x/v2/feed/index 服务端返回的真实 idx 游标：
 * - 首屏加载（!isRefresh && requestIndex == 0）：重置游标并发送 idx=0
 * - 下拉刷新（isRefresh）：发送已知最大 idx（topIdx）拉取更新内容
 * - 上拉翻页（!isRefresh && requestIndex > 0）：发送已知最小 idx（bottomIdx）向后翻页
 * - 切换账号或退出登录：自动清空游标避免跨账号串联
 */
internal class AppFeedCursorTracker {
    private var trackedMid: Long = -1L
    private var topIdx: Long = 0L
    private var bottomIdx: Long = 0L

    @Synchronized
    fun nextIdx(requestIndex: Int, isRefresh: Boolean, currentMid: Long): Long {
        if (currentMid != trackedMid) {
            trackedMid = currentMid
            topIdx = 0L
            bottomIdx = 0L
        }
        if (!isRefresh && requestIndex == 0) {
            topIdx = 0L
            bottomIdx = 0L
            return 0L
        }
        return if (isRefresh) topIdx else bottomIdx
    }

    @Synchronized
    fun record(
        minIdx: Long?,
        maxIdx: Long?,
        isRefresh: Boolean,
        isInitial: Boolean,
        currentMid: Long,
    ) {
        if (minIdx == null || maxIdx == null || minIdx <= 0L || maxIdx <= 0L) return
        val effectiveMin = minOf(minIdx, maxIdx)
        val effectiveMax = maxOf(minIdx, maxIdx)
        if (currentMid != trackedMid || isInitial) {
            trackedMid = currentMid
            topIdx = effectiveMax
            bottomIdx = effectiveMin
            return
        }
        if (isRefresh) {
            topIdx = maxOf(topIdx, effectiveMax)
            if (bottomIdx <= 0L) bottomIdx = effectiveMin
        } else {
            bottomIdx = if (bottomIdx > 0L) minOf(bottomIdx, effectiveMin) else effectiveMin
            topIdx = maxOf(topIdx, effectiveMax)
        }
    }

    @Synchronized
    fun reset() {
        trackedMid = -1L
        topIdx = 0L
        bottomIdx = 0L
    }
}

private val SharedSecureRandom = SecureRandom()

private fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also(SharedSecureRandom::nextBytes)

private fun bytesToHex(bytes: ByteArray): String {
    val chars = CharArray(bytes.size * 2)
    for (i in bytes.indices) {
        val value = bytes[i].toInt() and 0xFF
        chars[i * 2] = HEX_DIGITS[value ushr 4]
        chars[i * 2 + 1] = HEX_DIGITS[value and 0x0F]
    }
    return String(chars)
}
