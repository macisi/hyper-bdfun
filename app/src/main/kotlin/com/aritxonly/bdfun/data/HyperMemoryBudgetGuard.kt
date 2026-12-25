package com.aritxonly.bdfun.data

import android.annotation.SuppressLint
import android.app.MemoryBudgetManager
import android.content.Context
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.util.concurrent.atomic.AtomicLong

/**
 * 判定 Android 17.2 `MemoryBudgetManager` 超预算回调是否应触发进程内存修剪。
 * 使用 [cooldownMs] 节流，防止持续超预算时高频重复触发 Trim 导致卡顿。
 */
internal fun shouldTriggerBudgetTrim(
    usageBytes: Long,
    budgetBytes: Long,
    nowMs: Long,
    lastTrimAtMs: Long,
    cooldownMs: Long = 10_000L,
): Boolean {
    if (usageBytes <= 0L) return false
    if (budgetBytes > 0L && usageBytes < budgetBytes) return false
    if (lastTrimAtMs >= 0L && nowMs - lastTrimAtMs < cooldownMs) return false
    return true
}

/**
 * 在 Android 17.2+（API 37.2 / CINNAMON_BUN_2）上注册进程级内存超预算监听器。
 * 在 37.0 及更低版本（含 Robolectric SDK 33 单测环境）安全空转，不触碰高版本符号。
 */
internal fun registerProcessMemoryBudgetGuard(
    context: Context,
    onOverBudget: () -> Unit,
) {
    if (Build.VERSION.SDK_INT < 37) return
    if (!MemoryBudgetSdkCheck.isAtLeast37_2()) return
    runCatching { MemoryBudgetApi37_2.register(context, onOverBudget) }
}

@RequiresApi(37)
private object MemoryBudgetSdkCheck {
    fun isAtLeast37_2(): Boolean =
        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2
}

@RequiresApi(37)
@SuppressLint("NewApi")
private object MemoryBudgetApi37_2 {
    fun register(context: Context, onOverBudget: () -> Unit) {
        val manager = context.getSystemService(Context.MEMORY_BUDGET_SERVICE) as? MemoryBudgetManager ?: return
        val lastTrimAtMs = AtomicLong(-1L)
        manager.registerProcessOverBudgetListener(Looper.getMainLooper()) { usageBytes ->
            val budgetBytes = runCatching { manager.processBudgetBytes }.getOrDefault(0L)
            val nowMs = SystemClock.elapsedRealtime()
            if (shouldTriggerBudgetTrim(usageBytes, budgetBytes, nowMs, lastTrimAtMs.get())) {
                lastTrimAtMs.set(nowMs)
                onOverBudget()
            }
        }
    }
}
