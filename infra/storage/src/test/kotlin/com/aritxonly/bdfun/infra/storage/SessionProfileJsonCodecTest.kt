package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.core.model.user.UserProfileDecoration
import com.aritxonly.bdfun.core.model.user.UserProfileExperience
import com.aritxonly.bdfun.core.model.user.UserProfileStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionProfileJsonCodecTest {

    @Test fun roundTripPreservesAllUserProfileFields() {
        val expected = UserProfile(
            mid = 123456L,
            name = "测试用户",
            face = "https://example.com/face.jpg",
            sign = "简介签名",
            level = 6,
            coins = 42.5,
            vip = true,
            vipLabel = "年度大会员",
            stats = UserProfileStats(follower = 999L, following = 12L, likes = 8888L),
            decoration = UserProfileDecoration(
                banner = "https://example.com/banner.jpg",
                bannerFallbacks = listOf("https://example.com/fallback1.jpg", "https://example.com/fallback2.jpg"),
                officialTitle = "认证",
                officialDesc = "说明",
                officialType = 1,
                fansMedalName = "勋章",
                fansMedalLevel = 21,
                fansMedalColor = 0xFB7299,
                chargingCount = 77L,
            ),
            experience = UserProfileExperience(levelExp = 12000L, nextLevelExp = 28800L),
        )

        val encoded = encodeSessionProfile(expected)
        val decoded = decodeSessionProfile(encoded)
        assertEquals(expected, decoded)
    }

    @Test fun invalidBlankOrNonPositiveMidReturnsNull() {
        assertNull(decodeSessionProfile(null))
        assertNull(decodeSessionProfile(""))
        assertNull(decodeSessionProfile("{invalid-json"))
        assertNull(decodeSessionProfile("""{"mid":0,"name":"nobody"}"""))
        assertNull(decodeSessionProfile("""{"mid":-5,"name":"bad"}"""))
    }
}
