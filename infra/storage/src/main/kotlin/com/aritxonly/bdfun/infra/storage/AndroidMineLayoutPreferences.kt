package com.aritxonly.bdfun.infra.storage

import android.content.Context
import com.aritxonly.bdfun.core.domain.MineLayoutPreferences
import com.aritxonly.bdfun.core.model.settings.MineLayout
import com.aritxonly.bdfun.core.model.settings.MineSection

class AndroidMineLayoutPreferences(context: Context) : MineLayoutPreferences {
    private val prefs = context.applicationContext.getSharedPreferences("mine_layout", Context.MODE_PRIVATE)
    override fun read() = MineLayout(
        history = prefs.getBoolean("history", MineLayout().history),
        favorites = prefs.getBoolean("favorites", MineLayout().favorites),
        watchLater = prefs.getBoolean("watch_later", MineLayout().watchLater),
        order = MineSection.restoreOrder(prefs.getString("section_order", null)),
        recentLikes = prefs.getBoolean("recent_likes", MineLayout().recentLikes),
        subscriptions = prefs.getBoolean("subscriptions", MineLayout().subscriptions),
        following = prefs.getBoolean("following", MineLayout().following),
    )

    override fun write(layout: MineLayout) {
        prefs.edit()
            .putBoolean("history", layout.history)
            .putBoolean("favorites", layout.favorites)
            .putBoolean("watch_later", layout.watchLater)
            .putBoolean("recent_likes", layout.recentLikes)
            .putBoolean("subscriptions", layout.subscriptions)
            .putBoolean("following", layout.following)
            .putString("section_order", layout.order.joinToString(",") { it.key })
            .apply()
    }
}
