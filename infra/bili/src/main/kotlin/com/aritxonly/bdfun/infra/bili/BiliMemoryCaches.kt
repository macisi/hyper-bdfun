package com.aritxonly.bdfun.infra.bili

import android.content.ComponentCallbacks2
import java.lang.ref.WeakReference

internal object BiliMemoryCaches {
    private val contexts = mutableListOf<WeakReference<BiliApiContext>>()

    fun register(context: BiliApiContext) {
        synchronized(contexts) {
            contexts.removeAll { it.get() == null || it.get() === context }
            contexts += WeakReference(context)
        }
    }

    @Suppress("DEPRECATION")
    fun trim(level: Int) {
        val active = synchronized(contexts) {
            contexts.removeAll { it.get() == null }
            contexts.mapNotNull { it.get() }
        }
        val critical = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val moderate = level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE
        val hiddenOrBackground = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        val lowRunning = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
            level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN

        when {
            critical -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 0, maxMetaEntries = 16, clearFailures = true) }
                HttpClients.cachingDns.trimToSize(32)
                HttpClients.evictIdleConnections()
            }
            moderate -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 2, maxMetaEntries = 32, clearFailures = true) }
                HttpClients.evictIdleConnections()
            }
            hiddenOrBackground -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 4, maxMetaEntries = 64, clearFailures = false) }
            }
            lowRunning -> {
                active.forEach { it.trimCaches(maxDanmakuSegments = 6, maxMetaEntries = 128, clearFailures = false) }
            }
        }
    }

    internal fun clearForTest() {
        synchronized(contexts) { contexts.clear() }
    }
}

/** 供 app 进程级 `onTrimMemory` 修剪分段弹幕缓存、元数据缓存及空闲连接池。 */
fun trimBiliMemoryCaches(level: Int) {
    BiliMemoryCaches.trim(level)
}
