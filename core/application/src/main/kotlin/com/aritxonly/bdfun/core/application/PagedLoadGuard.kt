package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome

/**
 * 异步分页/列表加载守卫：按 key 维护代际令牌，保证取消、并发覆盖或账号切换时状态不锁死、不串写。
 */
class PagedLoadGuard<K> {
    private val tokens = mutableMapOf<K, Int>()

    suspend fun <T> run(
        key: K,
        isOwnerValid: () -> Boolean,
        onStart: () -> Unit,
        fetch: suspend () -> Outcome<T>,
        onSuccess: (T) -> Unit,
        onFailure: (AppError) -> Unit,
        onFinish: () -> Unit,
    ) {
        if (!isOwnerValid()) return
        val token = (tokens[key] ?: 0) + 1
        tokens[key] = token
        onStart()
        try {
            val result = fetch()
            if (!isOwnerValid() || tokens[key] != token) return
            when (result) {
                is Outcome.Success -> onSuccess(result.value)
                is Outcome.Failure -> onFailure(result.error)
            }
        } finally {
            // 取消或异常退出时仅当仍是当前代际才释放 loading，避免覆盖后发请求的进行中状态。
            if (tokens[key] == token) onFinish()
        }
    }
}
