package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.MineLayoutPreferences
import com.aritxonly.bdfun.core.model.settings.MineLayout
import org.junit.Assert.*
import org.junit.Test
import com.aritxonly.bdfun.core.model.settings.MineSection

class MineLayoutStateHolderTest {
    private class Store : MineLayoutPreferences {
        var saved = MineLayout()
        override fun read() = saved
        override fun write(layout: MineLayout) { saved = layout }
    }
    @Test fun sectionOrderSurvivesHidingAndRecreation() {
        val store = Store()
        val holder = MineLayoutStateHolder(store)
        holder.setPgcFollow(false)
        holder.setHistory(true)
        holder.move(MineSection.History, -1)
        holder.move(MineSection.History, -1)
        holder.move(MineSection.History, -1)
        holder.move(MineSection.Sent, 1)
        holder.setHistory(false)
        assertEquals(listOf(MineSection.Shortcuts), holder.state.value.visibleSections(false))
        val restored = MineLayoutStateHolder(store)
        restored.setHistory(true)
        assertEquals(listOf(MineSection.History, MineSection.Shortcuts, MineSection.Sent),
            restored.state.value.visibleSections(true))
    }

    @Test fun savedKeysIgnoreUnknownAndDuplicateEntriesAndAppendMissingSections() {
        assertEquals(MineSection.entries, MineSection.restoreOrder(null))
        assertEquals(listOf(MineSection.Sent, MineSection.Shortcuts, MineSection.PgcFollow, MineSection.History,
            MineSection.Favorites, MineSection.WatchLater),
            MineSection.restoreOrder("sent_history_entry,old,sent_history_entry"))
    }

    @Test fun independentChoicesSurviveControllerRecreation() {
        val store = Store()
        val holder = MineLayoutStateHolder(store)
        assertEquals(MineLayout(false, false, false, pgcFollow = true), holder.state.value)
        holder.setHistory(true); holder.setFavorites(true); holder.setWatchLater(true); holder.setPgcFollow(false)
        holder.setFavorites(false)
        assertEquals(MineLayout(true, false, true, pgcFollow = false), MineLayoutStateHolder(store).state.value)
        assertEquals(store.saved, holder.state.value)
    }
}
