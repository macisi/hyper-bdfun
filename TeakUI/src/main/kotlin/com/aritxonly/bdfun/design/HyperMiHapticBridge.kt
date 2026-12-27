package com.aritxonly.bdfun.design

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/** 传入 [HyperVibratorEngine] 的澎湃原生双通道描述。 */
data class HyperMiHapticSpec(
    val heJson: String? = null,
    val presetKey: String? = null,
    val fallbackPresetKey: String? = null,
)

/**
 * 澎湃 OS 4 原生线性马达双通道反射桥（零外部 JAR，直调系统 BOOTCLASSPATH 内置类）：
 * 1. MiHaptic / RichTap 2.0：`android.os.DynamicEffect` + `android.os.HapticPlayer`（HE 1.0 JSON）；
 * 2. 澎湃系统 HAL 预置波形：`miui.util.HapticFeedbackUtil`（`tap_light` / `gear_light` / `hold` 等）。
 */
internal object HyperMiHapticBridge {
    private const val MAX_EFFECT_CACHE = 32

    private val playerLock = Any()
    private val presetLock = Any()

    @Volatile private var heApiResolved = false
    @Volatile private var heAvailable = false
    @Volatile private var createEffectMethod: Method? = null
    @Volatile private var startEffectMethod: Method? = null
    @Volatile private var stopPlayerMethod: Method? = null
    @Volatile private var sharedPlayer: Any? = null

    private val parsedEffects = ConcurrentHashMap<String, Any>()

    @Volatile private var presetApiResolved = false
    @Volatile private var presetHandlerCtor: Constructor<*>? = null
    @Volatile private var presetFallbackCtor: Constructor<*>? = null
    @Volatile private var performByKeyMethod: Method? = null
    @Volatile private var sharedFeedbackUtil: Any? = null

    fun clearCache() {
        parsedEffects.clear()
        synchronized(playerLock) {
            sharedPlayer = null
            heApiResolved = false
            heAvailable = false
        }
        synchronized(presetLock) {
            sharedFeedbackUtil = null
            presetApiResolved = false
        }
    }

    fun stopDynamicIfActive() {
        val player = sharedPlayer ?: return
        val stop = stopPlayerMethod ?: return
        synchronized(playerLock) {
            runCatching { stop.invoke(player) }
        }
    }

    fun tryPlayHeJson(heJson: String, cancelExisting: Boolean): Boolean {
        if (heJson.isBlank()) return false
        ensureHeApiResolved()
        if (!heAvailable) return false
        val create = createEffectMethod ?: return false
        val start = startEffectMethod ?: return false
        val effect = getOrParseEffect(heJson, create) ?: return false
        synchronized(playerLock) {
            val player = sharedPlayer ?: return false
            if (cancelExisting) {
                runCatching { stopPlayerMethod?.invoke(player) }
            }
            return runCatching {
                start.invoke(player, effect)
                true
            }.getOrDefault(false)
        }
    }

    fun tryPlayPreset(context: Context, presetKey: String): Boolean {
        if (presetKey.isBlank()) return false
        val util = getOrCreateFeedbackUtil(context) ?: return false
        val perform = performByKeyMethod ?: return false
        return runCatching {
            (perform.invoke(util, presetKey, true) as? Boolean) == true
        }.getOrDefault(false)
    }

    private fun getOrParseEffect(heJson: String, create: Method): Any? {
        parsedEffects[heJson]?.let { return it }
        val created = runCatching { create.invoke(null, heJson) }.getOrNull() ?: return null
        if (parsedEffects.size >= MAX_EFFECT_CACHE) {
            parsedEffects.clear()
        }
        parsedEffects.putIfAbsent(heJson, created)
        return created
    }

    private fun ensureHeApiResolved() {
        if (heApiResolved) return
        synchronized(playerLock) {
            if (heApiResolved) return
            heApiResolved = true
            runCatching {
                val effectClass = Class.forName("android.os.DynamicEffect")
                val playerClass = Class.forName("android.os.HapticPlayer")
                val isAvail = playerClass.getMethod("isAvailable")
                if ((isAvail.invoke(null) as? Boolean) != true) return@runCatching
                val create = effectClass.getMethod("create", String::class.java)
                val start = playerClass.getMethod("start", effectClass)
                val stop = playerClass.getMethod("stop")
                val player = playerClass.getConstructor().newInstance()
                createEffectMethod = create
                startEffectMethod = start
                stopPlayerMethod = stop
                sharedPlayer = player
                heAvailable = true
            }
        }
    }

    private fun getOrCreateFeedbackUtil(context: Context): Any? {
        sharedFeedbackUtil?.let { return it }
        synchronized(presetLock) {
            sharedFeedbackUtil?.let { return it }
            if (!presetApiResolved) {
                presetApiResolved = true
                runCatching {
                    val utilClass = Class.forName("miui.util.HapticFeedbackUtil")
                    val supportLinear = utilClass.getMethod("isSupportLinearMotorVibrate")
                    if ((supportLinear.invoke(null) as? Boolean) != true) return@runCatching
                    presetHandlerCtor = runCatching {
                        utilClass.getConstructor(
                            Context::class.java,
                            Handler::class.java,
                            Boolean::class.javaPrimitiveType,
                        )
                    }.getOrNull()
                    presetFallbackCtor = runCatching {
                        utilClass.getConstructor(Context::class.java, Boolean::class.javaPrimitiveType)
                    }.getOrNull()
                    performByKeyMethod = utilClass.getMethod(
                        "performHapticFeedback",
                        String::class.java,
                        Boolean::class.javaPrimitiveType,
                    )
                }
            }
            val appCtx = context.applicationContext
            val instance = runCatching {
                presetHandlerCtor?.newInstance(appCtx, Handler(Looper.getMainLooper()), false)
                    ?: presetFallbackCtor?.newInstance(appCtx, false)
            }.getOrNull() ?: return null
            sharedFeedbackUtil = instance
            return instance
        }
    }
}

private val heIntensityRegex = Regex(""""Intensity"\s*:\s*(\d+)(?![.\d])""")

internal fun adjustPresetKeyForIntensity(presetKey: String, level: Int): String = when (level) {
    0 -> when (presetKey) {
        "popup_normal" -> "popup_light"
        "mesh_normal" -> "mesh_light"
        "mesh_heavy" -> "mesh_normal"
        "tap_normal" -> "tap_light"
        "hold" -> "tap_light"
        else -> presetKey
    }
    2 -> when (presetKey) {
        "tap_light" -> "tap_normal"
        "flick_light" -> "flick_normal"
        "gear_light" -> "gear_heavy"
        "mesh_normal" -> "mesh_heavy"
        "popup_normal" -> "popup_heavy"
        else -> presetKey
    }
    else -> presetKey
}

internal fun scaleHeJsonIntensity(heJson: String, scale: Float): String {
    if (kotlin.math.abs(scale - 1f) < 0.01f) return heJson
    return heIntensityRegex.replace(heJson) { match ->
        val raw = match.groupValues[1].toIntOrNull() ?: return@replace match.value
        // HE 曲线的起止点用整数 0 表示归零；把它当普通强度缩放并夹到 1，
        // 会让收尾不再为零，马达在主震动后继续拖出轻微余震。
        if (raw <= 0) return@replace match.value
        val scaled = kotlin.math.round(raw * scale).toInt().coerceIn(1, 100)
        "\"Intensity\":$scaled"
    }
}
