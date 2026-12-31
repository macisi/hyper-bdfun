package com.aritxonly.bdfun.core.application

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 首页资源槽会被账号切换替换；开屏观察这个稳定投影，不能绑定到任一次槽实例。
 * 收集任务归属首页作用域，代数守卫同时拒绝换槽后旧来源的迟到结果。
 */
class HomeFirstScreenReadiness {
    private val generation = AtomicLong()
    private val mutable = MutableStateFlow(false)
    val state: StateFlow<Boolean> = mutable.asStateFlow()

    fun bind(source: StateFlow<Boolean>, scope: CoroutineScope): Job {
        val bound = generation.incrementAndGet()
        return scope.launch {
            source.collect { ready ->
                if (generation.get() == bound) mutable.value = ready
            }
        }
    }

    fun clear() {
        generation.incrementAndGet()
        mutable.value = false
    }
}
