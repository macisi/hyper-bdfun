package com.aritxonly.bdfun.infra.storage

import android.content.Context
import com.aritxonly.bdfun.core.domain.SessionProfileCache
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.core.model.user.UserProfileDecoration
import com.aritxonly.bdfun.core.model.user.UserProfileExperience
import com.aritxonly.bdfun.core.model.user.UserProfileStats
import org.json.JSONArray
import org.json.JSONObject

class AndroidSessionProfileCache(context: Context) : SessionProfileCache {
    private val prefs = context.applicationContext.getSharedPreferences("session_profile_cache", Context.MODE_PRIVATE)

    override fun read(): UserProfile? = decodeSessionProfile(prefs.getString(KEY_PROFILE, null))

    override fun write(profile: UserProfile?) {
        if (profile == null) {
            prefs.edit().remove(KEY_PROFILE).apply()
        } else {
            prefs.edit().putString(KEY_PROFILE, encodeSessionProfile(profile)).apply()
        }
    }

    private companion object {
        const val KEY_PROFILE = "profile_json"
    }
}

internal fun encodeSessionProfile(profile: UserProfile): String = JSONObject().apply {
    put("mid", profile.mid)
    put("name", profile.name)
    put("face", profile.face)
    put("sign", profile.sign)
    put("level", profile.level)
    put("coins", profile.coins)
    put("vip", profile.vip)
    put("vipLabel", profile.vipLabel)
    put("stats", encodeStats(profile.stats))
    put("decoration", encodeDecoration(profile.decoration))
    put("experience", encodeExperience(profile.experience))
}.toString()

internal fun decodeSessionProfile(raw: String?): UserProfile? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val obj = JSONObject(raw)
        val mid = obj.optLong("mid", 0L)
        if (mid <= 0L) return null
        UserProfile(
            mid = mid,
            name = obj.optString("name", ""),
            face = obj.optString("face", ""),
            sign = obj.optString("sign", ""),
            level = obj.optInt("level", 0),
            coins = obj.optDouble("coins", 0.0),
            vip = obj.optBoolean("vip", false),
            vipLabel = obj.optString("vipLabel", ""),
            stats = decodeStats(obj.optJSONObject("stats")),
            decoration = decodeDecoration(obj.optJSONObject("decoration")),
            experience = decodeExperience(obj.optJSONObject("experience")),
        )
    }.getOrNull()
}

private fun encodeStats(stats: UserProfileStats): JSONObject = JSONObject().apply {
    put("follower", stats.follower)
    put("following", stats.following)
    put("likes", stats.likes)
}

private fun decodeStats(obj: JSONObject?): UserProfileStats = if (obj == null) {
    UserProfileStats()
} else {
    UserProfileStats(
        follower = obj.optLong("follower", 0L),
        following = obj.optLong("following", 0L),
        likes = obj.optLong("likes", 0L),
    )
}

private fun encodeDecoration(decoration: UserProfileDecoration): JSONObject = JSONObject().apply {
    put("banner", decoration.banner)
    put("bannerFallbacks", JSONArray(decoration.bannerFallbacks))
    put("officialTitle", decoration.officialTitle)
    put("officialDesc", decoration.officialDesc)
    put("officialType", decoration.officialType)
    put("fansMedalName", decoration.fansMedalName)
    put("fansMedalLevel", decoration.fansMedalLevel)
    put("fansMedalColor", decoration.fansMedalColor)
    put("chargingCount", decoration.chargingCount)
}

private fun decodeDecoration(obj: JSONObject?): UserProfileDecoration {
    if (obj == null) return UserProfileDecoration()
    val fallbacks = obj.optJSONArray("bannerFallbacks")?.let { arr ->
        List(arr.length()) { index -> arr.optString(index, "") }.filter { it.isNotEmpty() }
    }.orEmpty()
    return UserProfileDecoration(
        banner = obj.optString("banner", ""),
        bannerFallbacks = fallbacks,
        officialTitle = obj.optString("officialTitle", ""),
        officialDesc = obj.optString("officialDesc", ""),
        officialType = obj.optInt("officialType", 0),
        fansMedalName = obj.optString("fansMedalName", ""),
        fansMedalLevel = obj.optInt("fansMedalLevel", 0),
        fansMedalColor = obj.optInt("fansMedalColor", 0),
        chargingCount = obj.optLong("chargingCount", 0L),
    )
}

private fun encodeExperience(experience: UserProfileExperience): JSONObject = JSONObject().apply {
    put("levelExp", experience.levelExp)
    put("nextLevelExp", experience.nextLevelExp)
}

private fun decodeExperience(obj: JSONObject?): UserProfileExperience = if (obj == null) {
    UserProfileExperience()
} else {
    UserProfileExperience(
        levelExp = obj.optLong("levelExp", 0L),
        nextLevelExp = obj.optLong("nextLevelExp", 0L),
    )
}
