package com.aritxonly.bdfun.feature.relations.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withTimeout

/** 关注菜单的应用层端口；页面不接触网络事件流，领域接口不接收 UI 回调。 */
internal interface FollowActions {
    suspend fun ensureFollowed(mid: Long, request: suspend () -> Unit): Outcome<Unit>
}

/**
 * 同一个 mid 的并发确认共享一次请求与结果；不同 mid 互不阻塞。
 * 主动取消向上传播，超时则转成可展示的失败，避免页面永远停在处理中。
 */
internal class FollowMenuCoordinator(
    private val results: SharedFlow<Pair<Long, Boolean>>,
    private val timeoutMs: Long = 12_000L,
) : FollowActions {
    private val lock = Any()
    private val inFlight = mutableMapOf<Long, CompletableDeferred<Outcome<Unit>>>()

    override suspend fun ensureFollowed(mid: Long, request: suspend () -> Unit): Outcome<Unit> {
        val (deferred, leader) = synchronized(lock) {
            val existing = inFlight[mid]
            if (existing != null) {
                existing to false
            } else {
                CompletableDeferred<Outcome<Unit>>().let { created ->
                    inFlight[mid] = created
                    created to true
                }
            }
        }
        if (!leader) return deferred.await()
        return try {
            waitForResult(mid, request).also { deferred.complete(it) }
        } catch (cancel: CancellationException) {
            deferred.completeExceptionally(cancel)
            throw cancel
        } finally {
            synchronized(lock) {
                if (inFlight[mid] === deferred) inFlight.remove(mid)
            }
        }
    }

    private suspend fun waitForResult(mid: Long, request: suspend () -> Unit): Outcome<Unit> {
        return try {
            val confirmed = withTimeout(timeoutMs) {
                results.onSubscription { request() }.first { it.first == mid }.second
            }
            if (confirmed) Outcome.Success(Unit)
            else Outcome.Failure(AppError.Unknown("关注失败，请重试"))
        } catch (timeout: TimeoutCancellationException) {
            Outcome.Failure(AppError.Unknown("未确认关注结果，请刷新后重试"))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Outcome.Failure(AppError.Unknown(failure.message ?: "关注失败"))
        }
    }
}
