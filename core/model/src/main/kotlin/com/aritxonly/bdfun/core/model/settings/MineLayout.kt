package com.aritxonly.bdfun.core.model.settings

data class MineLayout(
    val history: Boolean = false,
    val favorites: Boolean = false,
    val watchLater: Boolean = false,
    val order: List<MineSection> = MineSection.entries,
    val recentLikes: Boolean = true,
    val subscriptions: Boolean = true,
    val following: Boolean = true,
) {
    fun visibleSections(showSentHistory: Boolean) = order.filter {
        when (it) {
            MineSection.Shortcuts -> true
            MineSection.History -> history
            MineSection.Favorites -> favorites
            MineSection.WatchLater -> watchLater
            MineSection.Sent -> showSentHistory
            MineSection.Likes -> recentLikes
            MineSection.Subscriptions -> subscriptions
            MineSection.Following -> following
        }
    }
}

enum class MineSection(val key: String) {
    Shortcuts("shortcuts"),
    History("history"),
    Favorites("favorites"),
    WatchLater("watch_later"),
    Sent("sent_history_entry"),
    Likes("recent_likes"),
    Subscriptions("subscriptions"),
    Following("following"),
    ;

    companion object {
        fun restoreOrder(value: String?): List<MineSection> {
            val saved = value.orEmpty().split(',').mapNotNull { key -> entries.find { it.key == key } }
            return (saved + entries).distinct()
        }
    }
}
