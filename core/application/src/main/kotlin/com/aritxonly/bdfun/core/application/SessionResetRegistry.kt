package com.aritxonly.bdfun.core.application

/**
 * 统一登记账号切换时需清理的状态资源；懒加载资源未初始化时不会因换号被提前创建。
 */
class SessionResetRegistry {
    private val actions = mutableListOf<() -> Unit>()

    @Synchronized
    fun register(onReset: () -> Unit) {
        actions += onReset
    }

    fun <T> register(value: T, onReset: (T) -> Unit): T {
        register { onReset(value) }
        return value
    }

    fun <T> lazy(initializer: () -> T, onReset: (T) -> Unit): Lazy<T> {
        val delegate = kotlin.lazy(initializer)
        register { if (delegate.isInitialized()) onReset(delegate.value) }
        return delegate
    }

    @Synchronized
    fun resetAll() {
        actions.toList().forEach { it() }
    }
}
