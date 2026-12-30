package com.aritxonly.bdfun.infra.bili

import java.lang.ref.WeakReference

internal enum class BiliMemoryPressure { CRITICAL, MODERATE, HIDDEN, LOW_RUNNING }

internal object BiliMemoryCaches {
    private val contexts = mutableListOf<WeakReference<BiliApiContext>>()

    fun register(context: BiliApiContext) {
        synchronized(contexts) {
            contexts.removeAll { it.get() == null || it.get() === context }
            contexts += WeakReference(context)
        }
    }

    fun trim(pressure: BiliMemoryPressure) {
        val active = synchronized(contexts) {
            contexts.removeAll { it.get() == null }
            contexts.mapNotNull { it.get() }
        }
        when (pressure) {
            BiliMemoryPressure.CRITICAL -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 0, maxMetaEntries = 16, clearFailures = true) }
                HttpClients.cachingDns.trimToSize(32)
                HttpClients.evictIdleConnections()
            }
            BiliMemoryPressure.MODERATE -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 2, maxMetaEntries = 32, clearFailures = true) }
                HttpClients.evictIdleConnections()
            }
            BiliMemoryPressure.HIDDEN -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 4, maxMetaEntries = 64, clearFailures = false) }
            }
            BiliMemoryPressure.LOW_RUNNING -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 6, maxMetaEntries = 128, clearFailures = false) }
            }
        }
    }

    internal fun clearForTest() {
        synchronized(contexts) { contexts.clear() }
    }
}
