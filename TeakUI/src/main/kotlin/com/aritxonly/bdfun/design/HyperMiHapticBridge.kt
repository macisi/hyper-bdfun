package com.aritxonly.bdfun.design

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale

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
    @Volatile private var heActive = false
    @Volatile private var createEffectMethod: Method? = null
    @Volatile private var setDataSourceMethod: Method? = null
    @Volatile private var startPlayerMethod: Method? = null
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
            heActive = false
            setDataSourceMethod = null
            startPlayerMethod = null
        }
        synchronized(presetLock) {
            sharedFeedbackUtil = null
            presetApiResolved = false
        }
    }

    fun stopDynamicIfActive() {
        val stop = stopPlayerMethod ?: return
        val player = sharedPlayer ?: return
        synchronized(playerLock) {
            if (!heActive) return
            heActive = false
            runCatching { stop.invoke(player) }
        }
    }

    fun tryPlayHeJson(heJson: String, cancelExisting: Boolean): Boolean {
        if (heJson.isBlank()) return false
        ensureHeApiResolved()
        if (!heAvailable) return false
        val create = createEffectMethod ?: return false
        val setDataSource = setDataSourceMethod ?: return false
        val start = startPlayerMethod ?: return false
        val effect = getOrParseEffect(heJson, create) ?: return false
        synchronized(playerLock) {
            val player = sharedPlayer ?: return false
            if (cancelExisting) {
                heActive = false
                runCatching { stopPlayerMethod?.invoke(player) }
            }
            return runCatching {
                // 对齐官方用法 new HapticPlayer(effect).start()：
                // setDataSource 写入 mEffect，无参 start() 再异步读取它播放。
                setDataSource.invoke(player, effect)
                start.invoke(player)
                heActive = true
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
                val setDataSource = playerClass.getMethod("setDataSource", effectClass)
                val start = playerClass.getMethod("start")
                val stop = playerClass.getMethod("stop")
                val player = playerClass.getConstructor().newInstance()
                createEffectMethod = create
                setDataSourceMethod = setDataSource
                startPlayerMethod = start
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

private val heIntensityRegex = Regex(""""Intensity"\s*:\s*(\d+(?:\.\d+)?)""")

internal fun scaleHeJsonIntensity(heJson: String, scale: Float): String {
    if (kotlin.math.abs(scale - 1f) < 0.01f) return heJson
    return heIntensityRegex.replace(heJson) { match ->
        val raw = match.groupValues[1]
        val value = raw.toDoubleOrNull() ?: return@replace match.value
        // HE 曲线的起止点用整数 0 表示归零，必须原样保留。
        if (value <= 0.0) return@replace match.value
        val isCurvePoint = raw.contains('.')
        val scaled = if (isCurvePoint) {
            (value * scale).coerceIn(0.01, 1.0)
        } else {
            kotlin.math.round(value * scale).toInt().coerceIn(1, 100).toDouble()
        }
        val text = if (isCurvePoint) String.format(Locale.US, "%.2f", scaled) else scaled.toInt().toString()
        "\"Intensity\":$text"
    }
}
