package com.aritxonly.bdfun.feature.library.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 收藏夹/关注分组多选编辑的纯状态；不依赖 Compose、网络或回调。 */
internal data class CollectionSelectionState(
    val active: Boolean = false,
    val eligible: Set<Long> = emptySet(),
    val checked: Set<Long> = emptySet(),
    val busy: Boolean = false,
    val confirming: Boolean = false,
    val error: String? = null,
)

/**
 * 长按进入选择、点击切换、全选、返回关闭与确认删除等交互的唯一状态来源。
 * 删除用 compareAndSet 抢占，重复点击或并发调用只会有一次真正执行。
 */
internal class CollectionSelection {
    private val mutable = MutableStateFlow(CollectionSelectionState())
    val state = mutable.asStateFlow()

    fun bind(ids: Set<Long>) {
        mutable.update { current ->
            if (current.busy) current
            else current.copy(
                eligible = ids,
                checked = if (current.active) current.checked.intersect(ids) else current.checked,
            )
        }
    }

    fun begin(id: Long?) {
        mutable.update { current ->
            if (current.active || current.eligible.isEmpty()) current
            else current.copy(
                active = true,
                checked = setOfNotNull(id).intersect(current.eligible),
                confirming = false,
                error = null,
            )
        }
    }

    fun toggle(id: Long) {
        mutable.update { current ->
            if (current.busy || id !in current.eligible) current
            else current.copy(checked = if (id in current.checked) current.checked - id else current.checked + id)
        }
    }

    fun toggleAll() {
        mutable.update { current ->
            if (current.busy) current
            else current.copy(checked = if (current.checked == current.eligible) emptySet() else current.eligible)
        }
    }

    fun close() {
        mutable.update { current ->
            if (current.busy) current
            else current.copy(active = false, checked = emptySet(), confirming = false, error = null)
        }
    }

    fun askDelete() {
        mutable.update { current ->
            if (current.busy || !current.active || current.checked.isEmpty()) current
            else current.copy(confirming = true, error = null)
        }
    }

    fun dismissConfirmation() {
        mutable.update { current -> current.copy(confirming = false) }
    }

    /** 抢占删除权并返回一次待删除快照；已忙或没有勾选时返回 null。 */
    fun beginRemove(): List<Long>? {
        val snapshot = mutable.value
        if (snapshot.busy || snapshot.checked.isEmpty()) return null
        val claimed = snapshot.copy(busy = true, confirming = false, error = null)
        if (!mutable.compareAndSet(snapshot, claimed)) return null
        return snapshot.checked.toList()
    }

    fun removeSucceeded(id: Long) {
        mutable.update { current ->
            val checked = current.checked - id
            current.copy(
                eligible = current.eligible - id,
                checked = checked,
                active = checked.isNotEmpty(),
            )
        }
    }

    fun removeFailed(message: String) {
        mutable.update { it.copy(error = message) }
    }

    fun finishRemove() {
        mutable.update { it.copy(busy = false, confirming = it.active) }
    }
}
