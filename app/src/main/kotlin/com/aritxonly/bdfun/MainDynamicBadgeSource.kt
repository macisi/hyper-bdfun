package com.aritxonly.bdfun

import android.content.Context
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.infra.storage.AndroidDynamicBadgeBaseline

/** 主壳只消费动态角标来源，存储和 API 在应用组装层连接。 */
internal class MainDynamicBadgeSource(context: Context) {
    private val store = AndroidDynamicBadgeBaseline(context)
    fun read(mid: Long) = store.read(mid)
    fun write(mid: Long, value: String) = store.write(mid, value)
    suspend fun baseline(): String = AppGraph.dynamicBadgeRepository.updateBaseline().orThrow()
    suspend fun redCount(): Int = AppGraph.dynamicBadgeRepository.redCount().orThrow()
    suspend fun updateCount(baseline: String): Int = AppGraph.dynamicBadgeRepository.updateCount(baseline).orThrow()
}

private fun <T> Outcome<T>.orThrow(): T = when (this) {
    is Outcome.Success -> value
    is Outcome.Failure -> error(error.toString())
}
