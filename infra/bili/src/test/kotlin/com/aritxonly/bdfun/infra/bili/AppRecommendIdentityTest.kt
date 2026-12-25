package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.mapAppRecommendations
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRecommendIdentityTest {
    @Test fun auroraEidEncodesMidAndReturnsEmptyForAnonymous() {
        assertEquals("", encodeAuroraEid(0L))
        assertEquals("", encodeAuroraEid(-5L))
        assertEquals("UFYCQlQC", encodeAuroraEid(123456L))
    }

    @Test fun fingerprintDerivesDeterministicHexFromBuvidOrUsesFallback() {
        val fallback = "a".repeat(64)
        assertEquals(fallback, deriveAppRecommendFingerprint("", fallback))
        assertEquals(fallback, deriveAppRecommendFingerprint("   ", fallback))

        val fp1 = deriveAppRecommendFingerprint("BUVID3-ABC-123", fallback)
        val fp2 = deriveAppRecommendFingerprint("BUVID3-ABC-123", fallback)
        val fpOther = deriveAppRecommendFingerprint("BUVID3-XYZ-999", fallback)
        assertEquals(64, fp1.length)
        assertTrue(fp1.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fpOther)
        assertNotEquals("1".repeat(64), fp1)
    }

    @Test fun traceIdFollowsBilibiliFormatAndEmbedsTimestamp() {
        val traceId = generateBiliTraceId(
            nowMs = 0x123456L * 1000L,
            randomBytes = { size -> ByteArray(size) { 0xAB.toByte() } },
        )
        val parts = traceId.split(':')
        assertEquals(4, parts.size)
        assertEquals(32, parts[0].length)
        assertEquals(16, parts[1].length)
        assertEquals("0", parts[2])
        assertEquals("0", parts[3])
        assertTrue(parts[0].endsWith("123456"))
        assertEquals(parts[0].substring(16), parts[1])
    }

    @Test fun appFeedCursorTracksInitialLoadMoreRefreshAndAccountSwitch() {
        val tracker = AppFeedCursorTracker()

        // Initial load starts at 0 and records [1001, 1020]
        assertEquals(0L, tracker.nextIdx(requestIndex = 0, isRefresh = false, currentMid = 42L))
        tracker.record(minIdx = 1001L, maxIdx = 1020L, isRefresh = false, isInitial = true, currentMid = 42L)

        // Load more sends bottomIdx (1001), records older [980, 1000]
        assertEquals(1001L, tracker.nextIdx(requestIndex = 1, isRefresh = false, currentMid = 42L))
        tracker.record(minIdx = 980L, maxIdx = 1000L, isRefresh = false, isInitial = false, currentMid = 42L)
        assertEquals(980L, tracker.nextIdx(requestIndex = 2, isRefresh = false, currentMid = 42L))

        // Pull-to-refresh sends topIdx (1020), records newer [1021, 1040], keeps bottomIdx=980
        assertEquals(1020L, tracker.nextIdx(requestIndex = 1, isRefresh = true, currentMid = 42L))
        tracker.record(minIdx = 1021L, maxIdx = 1040L, isRefresh = true, isInitial = false, currentMid = 42L)
        assertEquals(1040L, tracker.nextIdx(requestIndex = 2, isRefresh = true, currentMid = 42L))
        assertEquals(980L, tracker.nextIdx(requestIndex = 3, isRefresh = false, currentMid = 42L))

        // Switching account resets cursor to 0
        assertEquals(0L, tracker.nextIdx(requestIndex = 1, isRefresh = false, currentMid = 99L))
        assertEquals(0L, tracker.nextIdx(requestIndex = 1, isRefresh = true, currentMid = 99L))

        // Reset clears tracked state
        tracker.record(minIdx = 500L, maxIdx = 520L, isRefresh = false, isInitial = true, currentMid = 99L)
        tracker.reset()
        assertEquals(0L, tracker.nextIdx(requestIndex = 1, isRefresh = false, currentMid = 99L))
    }

    @Test fun buildAppRecommendParamsAlignsWithHdClientIdentity() {
        val params = buildAppRecommendParams(idx = 1700001234L, isRefresh = false)
        assertEquals(HdClientIdentity.mobiApp, params["mobi_app"])
        assertEquals(HdClientIdentity.build.toString(), params["build"])
        assertEquals(HdClientIdentity.device, params["device"])
        assertEquals(HdClientIdentity.statistics, params["statistics"])
        assertEquals("1700001234", params["idx"])
        assertEquals("false", params["pull"])

        val refreshParams = buildAppRecommendParams(idx = 1700001234L, isRefresh = true)
        assertEquals("true", refreshParams["pull"])
    }

    @Test fun resolveEffectiveRecommendWebModeProtectsLoggedInUsersWithoutAccessKey() = runBlocking {
        // Explicit web stays web without exchange
        var exchangeCalls = 0
        assertTrue(
            resolveEffectiveRecommendWebMode(
                requestedWeb = true,
                isLoggedIn = true,
                hasAccessKey = { false },
                tryExchangeAccessKey = { exchangeCalls++; true },
            ),
        )
        assertEquals(0, exchangeCalls)

        // Guest requesting App stays App
        assertFalse(
            resolveEffectiveRecommendWebMode(
                requestedWeb = false,
                isLoggedIn = false,
                hasAccessKey = { false },
                tryExchangeAccessKey = { exchangeCalls++; false },
            ),
        )
        assertEquals(0, exchangeCalls)

        // Logged-in missing access_key: exchange succeeds -> stays App
        var keyPresent = false
        assertFalse(
            resolveEffectiveRecommendWebMode(
                requestedWeb = false,
                isLoggedIn = true,
                hasAccessKey = { keyPresent },
                tryExchangeAccessKey = {
                    exchangeCalls++
                    keyPresent = true
                    true
                },
            ),
        )
        assertEquals(1, exchangeCalls)

        // Logged-in missing access_key: exchange fails -> falls back to authenticated Web
        assertTrue(
            resolveEffectiveRecommendWebMode(
                requestedWeb = false,
                isLoggedIn = true,
                hasAccessKey = { false },
                tryExchangeAccessKey = {
                    exchangeCalls++
                    false
                },
            ),
        )
        assertEquals(2, exchangeCalls)
    }

    @Test fun mapAppRecommendationsExtractsMinAndMaxIdxIncludingFilteredCards() {
        val video1 = JSONObject("""{"card_goto":"av","param":"1","bvid":"BV1orW46aEba","idx":1700000100}""")
        val adCard = JSONObject("""{"card_goto":"ad_av","param":"2","idx":1700000050}""")
        val video2 = JSONObject("""{"card_goto":"av","param":"3","bvid":"BV1orW46aEba","idx":1700000150}""")
        val mapped = mapAppRecommendations(
            JSONObject().put("items", JSONArray().put(video1).put(adCard).put(video2)),
        ) { it }
        assertEquals(3, mapped.rawCount)
        assertEquals(2, mapped.items.size)
        assertEquals(1700000050L, mapped.minIdx)
        assertEquals(1700000150L, mapped.maxIdx)

        val noIdx = mapAppRecommendations(
            JSONObject().put("items", JSONArray().put(JSONObject("""{"card_goto":"av","param":"1","bvid":"BV1orW46aEba"}"""))),
        ) { it }
        assertNull(noIdx.minIdx)
        assertNull(noIdx.maxIdx)
    }
}
