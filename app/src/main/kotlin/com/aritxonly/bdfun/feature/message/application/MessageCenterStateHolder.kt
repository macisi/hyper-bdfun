package com.aritxonly.bdfun.feature.message.application

import com.aritxonly.bdfun.core.navigation.Route
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

internal sealed interface MessageDestination {
    data class Feed(val kind: MessageFeedKind, val tab: Int = 0) : MessageDestination
    data class Page(val route: Route) : MessageDestination
}

internal data class MessageCenterEntry(val id: Int, val destination: MessageDestination)

/** 布局变化只改变展示位置，不创建第二套导航栈。 */
internal class MessageCenterStateHolder(restored: List<MessageDestination> = emptyList()) {
    private var nextId = restored.size
    private val mutable = MutableStateFlow(restored.mapIndexed { i, page -> MessageCenterEntry(i, page) })
    val entries = mutable.asStateFlow()
    private val mutableInboxReturns = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val inboxReturns: SharedFlow<Int> = mutableInboxReturns.asSharedFlow()

    fun open(destination: MessageDestination, fromMaster: Boolean = false) {
        val current = mutable.value
        if (current.lastOrNull()?.destination == destination) return
        if (fromMaster && current.isNotEmpty()) emitInboxReturns(current)
        mutable.value = (if (fromMaster) emptyList() else current) + MessageCenterEntry(nextId++, destination)
    }

    fun back(): Boolean {
        val current = mutable.value
        if (current.isEmpty()) return false
        val removed = current.last()
        mutable.value = current.dropLast(1)
        emitInboxReturns(listOf(removed))
        return true
    }

    private fun emitInboxReturns(removed: List<MessageCenterEntry>) {
        removed.forEach { entry ->
            val route = (entry.destination as? MessageDestination.Page)?.route as? Route.MessageInbox
            if (route != null) mutableInboxReturns.tryEmit(route.pageType)
        }
    }
}

internal fun usesMessageSplitPane(widthDp: Float): Boolean = widthDp >= 840f
