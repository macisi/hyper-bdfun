package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.MineLayoutPreferences
import com.aritxonly.bdfun.core.model.settings.MineLayout
import com.aritxonly.bdfun.core.model.settings.MineSection
import org.junit.Assert.assertEquals
import org.junit.Test

class MineLayoutStateHolderTest {
    private class Store : MineLayoutPreferences {
        var saved = MineLayout()
        override fun read() = saved
        override fun write(layout: MineLayout) { saved = layout }
    }

    @Test
    fun sectionOrderSurvivesHidingAndRecreation() {
        val store = Store()
        val holder = MineLayoutStateHolder(store)
        holder.setRecentLikes(false)
        holder.setSubscriptions(false)
        holder.setFollowing(false)
        holder.setHistory(true)
        holder.move(MineSection.History, -1)
        holder.move(MineSection.History, -1)
        holder.move(MineSection.Sent, 1)
        holder.setHistory(false)
        assertEquals(listOf(MineSection.Shortcuts), holder.state.value.visibleSections(false))
        val restored = MineLayoutStateHolder(store)
        restored.setHistory(true)
        assertEquals(
            listOf(MineSection.History, MineSection.Shortcuts, MineSection.Sent),
            restored.state.value.visibleSections(true),
        )
    }

    @Test
    fun savedKeysIgnoreUnknownAndDuplicateEntriesAndAppendMissingSections() {
        assertEquals(MineSection.entries, MineSection.restoreOrder(null))
        assertEquals(
            listOf(
                MineSection.Sent,
                MineSection.Shortcuts,
                MineSection.History,
                MineSection.Favorites,
                MineSection.WatchLater,
                MineSection.Likes,
                MineSection.Subscriptions,
                MineSection.Following,
            ),
            MineSection.restoreOrder("sent_history_entry,old,sent_history_entry"),
        )
    }

    @Test
    fun independentChoicesSurviveControllerRecreation() {
        val store = Store()
        val holder = MineLayoutStateHolder(store)
        assertEquals(
            MineLayout(false, false, false, recentLikes = true, subscriptions = true, following = true),
            holder.state.value,
        )
        holder.setHistory(true)
        holder.setFavorites(true)
        holder.setWatchLater(true)
        holder.setRecentLikes(false)
        holder.setSubscriptions(false)
        holder.setFollowing(false)
        holder.setFavorites(false)
        assertEquals(
            MineLayout(true, false, true, recentLikes = false, subscriptions = false, following = false),
            MineLayoutStateHolder(store).state.value,
        )
        assertEquals(store.saved, holder.state.value)
    }
}
