package com.aritxonly.bdfun.handoff

import android.app.Activity
import android.app.HandoffActivityData
import android.app.HandoffActivityParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.domain.VideoHandoffKeys
import com.aritxonly.bdfun.core.domain.VideoHandoffPayload
import com.aritxonly.bdfun.core.domain.extractVideoHandoffPayload
import com.aritxonly.bdfun.core.navigation.Route

private const val ANDROID_HANDOFF_SDK_INT = 37
private const val SYSTEM_HANDOFF_EXTRAS_KEY = "android.app.extra.HANDOFF_EXTRAS"

internal fun enableVideoActivityHandoff(activity: Activity) {
    if (Build.VERSION.SDK_INT < ANDROID_HANDOFF_SDK_INT) return
    runCatching { Api37VideoHandoff.enable(activity) }
}

internal fun buildVideoHandoffActivityData(
    context: Context,
    payload: VideoHandoffPayload,
): HandoffActivityData? {
    if (Build.VERSION.SDK_INT < ANDROID_HANDOFF_SDK_INT || !payload.isValid()) return null
    return runCatching { Api37VideoHandoff.buildData(context, payload) }.getOrNull()
}

internal fun readVideoHandoffRoute(intent: Intent?): VideoHandoffPayload? {
    if (intent == null) return null
    val bundle = readHandoffPersistableBundle(intent)
    val bvid = bundle?.getString(VideoHandoffKeys.EXTRA_BVID)
        ?: intent.getStringExtra(VideoHandoffKeys.EXTRA_BVID)
    val aid = readLongExtra(bundle, intent, VideoHandoffKeys.EXTRA_AID)
    val cid = readLongExtra(bundle, intent, VideoHandoffKeys.EXTRA_CID)
    val positionMs = readLongExtra(bundle, intent, VideoHandoffKeys.EXTRA_POSITION_MS)
        .takeIf { it > 0L }
        ?: readLongExtra(bundle, intent, "seekMs")
    val title = bundle?.getString(VideoHandoffKeys.EXTRA_TITLE)
        ?: intent.getStringExtra(VideoHandoffKeys.EXTRA_TITLE)
    return extractVideoHandoffPayload(
        bvid = bvid,
        aid = aid,
        cid = cid,
        positionMs = positionMs,
        title = title,
    )
}

internal fun resolveVideoHandoffRoute(
    intent: Intent?,
    existingRoute: Route.Video?,
): Route.Video? {
    if (existingRoute != null) return existingRoute
    val payload = readVideoHandoffRoute(intent) ?: return null
    return Route.Video(
        bvid = payload.bvid,
        aid = payload.aid,
        seekMs = payload.positionMs,
    )
}

@Suppress("DEPRECATION")
private fun readHandoffPersistableBundle(intent: Intent): PersistableBundle? {
    val extras = intent.extras ?: return null
    return (extras.get(VideoHandoffKeys.EXTRA_HANDOFF_BUNDLE) as? PersistableBundle)
        ?: (extras.get(SYSTEM_HANDOFF_EXTRAS_KEY) as? PersistableBundle)
}

private fun readLongExtra(bundle: PersistableBundle?, intent: Intent, key: String): Long {
    if (bundle != null && bundle.containsKey(key)) {
        val fromLong = bundle.getLong(key, Long.MIN_VALUE)
        if (fromLong != Long.MIN_VALUE) return fromLong
        val fromInt = bundle.getInt(key, Int.MIN_VALUE)
        if (fromInt != Int.MIN_VALUE) return fromInt.toLong()
    }
    if (intent.hasExtra(key)) {
        val fromLong = intent.getLongExtra(key, Long.MIN_VALUE)
        if (fromLong != Long.MIN_VALUE) return fromLong
        val fromInt = intent.getIntExtra(key, Int.MIN_VALUE)
        if (fromInt != Int.MIN_VALUE) return fromInt.toLong()
    }
    return 0L
}

@RequiresApi(ANDROID_HANDOFF_SDK_INT)
private object Api37VideoHandoff {
    fun enable(activity: Activity) {
        val params = HandoffActivityParams.Builder()
            .setAllowHandoffWithoutPackageInstalled(true)
            .build()
        activity.setHandoffEnabled(true, params)
    }

    fun buildData(context: Context, payload: VideoHandoffPayload): HandoffActivityData {
        val extras = PersistableBundle().apply {
            putString(VideoHandoffKeys.EXTRA_BVID, payload.bvid.trim())
            putLong(VideoHandoffKeys.EXTRA_AID, payload.aid.coerceAtLeast(0L))
            putLong(VideoHandoffKeys.EXTRA_CID, payload.cid.coerceAtLeast(0L))
            putLong(VideoHandoffKeys.EXTRA_POSITION_MS, payload.positionMs.coerceAtLeast(0L))
            putString(VideoHandoffKeys.EXTRA_TITLE, payload.title.trim())
        }
        val component = (context as? Activity)?.componentName
            ?: ComponentName(context, VideoActivity::class.java)
        return HandoffActivityData.Builder(component)
            .setExtras(extras)
            .setFallbackUri(Uri.parse(payload.buildBiliHandoffFallbackUri()))
            .build()
    }
}
