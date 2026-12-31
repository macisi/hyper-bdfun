package com.aritxonly.bdfun.di

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 强校验 AppContainer 中每个持有状态的字段都已明确归类：
 * 账号隔离、显式声明的账号无关进程资源，或待第 2 步清零的已知泄漏棘轮。
 */
class AppContainerSessionScopeTest {
    private val sessionIsolated = setOf(
        "sessionController",
        "session",
        "videoReadCache",
        "liveDanmakuCache",
        "playbackQueue",
        "emoteStore",
        "commentLikesStore",
        "homeSlot",
        "homeFirstScreenReadiness",
        "dynamicFeedSlots",
        "messageStore",
        "mineProfileStore",
        "livePageState",
        "bangumiPageState",
        "cinemaPageState",
        "playbackProgress",
        "bufferHistory",
        "danmakuSegmentFeed",
        "sentHistory",
    )

    private val processAccountIndependent = setOf(
        "settings",
        "videoCache",
        "mainTabRequests",
        "playbackSession",
        "localVideoCollection",
        "popularPageState",
        "bangumiRankState",
        "cinemaRankState",
    )

    private val ratchetSessionLeakDebt = emptySet<String>()

    private val stateNameSuffixes = listOf(
        "State",
        "StateHolder",
        "Store",
        "Cache",
        "Slot",
        "Slots",
        "Queue",
        "Drafts",
        "Feed",
        "History",
        "Progress",
        "Readiness",
    )
    private val stateTypeKeywords = listOf(
        "StateHolder",
        "Store",
        "Cache",
        "SessionResourceSlot",
        "MutableMap",
        "MutableStateFlow",
    )

    @Test fun everyAppContainerStateFieldIsExplicitlyClassified() {
        assertTrue(
            "sessionIsolated 与 processAccountIndependent 不应重叠",
            (sessionIsolated intersect processAccountIndependent).isEmpty(),
        )
        assertTrue(
            "sessionIsolated 与 ratchetSessionLeakDebt 不应重叠",
            (sessionIsolated intersect ratchetSessionLeakDebt).isEmpty(),
        )
        assertTrue(
            "processAccountIndependent 与 ratchetSessionLeakDebt 不应重叠",
            (processAccountIndependent intersect ratchetSessionLeakDebt).isEmpty(),
        )

        val discovered = AppContainer::class.java.declaredFields
            .filterNot { it.isSynthetic }
            .map { field -> field.name.removeSuffix("\$delegate") to field.type.simpleName }
            .filter { (name, typeName) ->
                name != "sessionResets" && (
                    stateNameSuffixes.any { name.endsWith(it) } ||
                        stateTypeKeywords.any { typeName.contains(it) }
                    )
            }
            .map { it.first }
            .toSet()

        val allClassified = sessionIsolated + processAccountIndependent + ratchetSessionLeakDebt
        val unclassified = discovered - allClassified
        val stale = allClassified - discovered

        assertEquals(
            "发现未登记账号作用域的 AppContainer 状态字段：$unclassified",
            emptySet<String>(),
            unclassified,
        )
        assertEquals(
            "AppContainer 作用域登记表存在已删除的陈旧字段：$stale",
            emptySet<String>(),
            stale,
        )
    }
}
