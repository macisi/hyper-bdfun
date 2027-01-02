package com.aritxonly.bdfun.feature.relations.application

import com.aritxonly.bdfun.core.common.Outcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class FollowMenuCoordinatorTest {
    @Test fun failureEventBecomesFailure() = runBlocking {
        val events = MutableSharedFlow<Pair<Long, Boolean>>()
        val coordinator = FollowMenuCoordinator(events, 1_000)
        var requests = 0
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(7) { requests++ }
        }
        events.subscriptionCount.first { it == 1 }
        events.emit(7L to false)
        val outcome = job.await()
        assertTrue(outcome is Outcome.Failure)
        assertEquals(1, requests)
    }

    @Test fun cancellationPropagatesAndClearsInFlight() = runBlocking {
        val events = MutableSharedFlow<Pair<Long, Boolean>>()
        val coordinator = FollowMenuCoordinator(events, 10_000)
        val started = CompletableDeferred<Unit>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(7) { started.complete(Unit) }
        }
        started.await()
        assertEquals(1, events.subscriptionCount.value)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)

        val retry = async(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(7) { }
        }
        events.subscriptionCount.first { it == 1 }
        events.emit(7L to true)
        assertEquals(Outcome.Success(Unit), retry.await())
    }

    @Test fun timeoutBecomesFailure() = runBlocking {
        val events = MutableSharedFlow<Pair<Long, Boolean>>()
        val coordinator = FollowMenuCoordinator(events, 20)
        val outcome = coordinator.ensureFollowed(7) { }
        assertTrue(outcome is Outcome.Failure)
    }

    @Test fun concurrentWaitersForSameUserShareOneRequestAndResult() = runBlocking {
        val events = MutableSharedFlow<Pair<Long, Boolean>>()
        val coordinator = FollowMenuCoordinator(events, 1_000)
        val requests = AtomicInteger()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(7) {
                requests.incrementAndGet()
                started.complete(Unit)
                release.await()
            }
        }
        started.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(7) { requests.incrementAndGet() }
        }
        release.complete(Unit)
        withTimeout(1_000) { events.subscriptionCount.first { it == 1 } }
        events.emit(7L to true)
        assertEquals(Outcome.Success(Unit), first.await())
        assertEquals(Outcome.Success(Unit), second.await())
        assertEquals(1, requests.get())
    }

    @Test fun concurrentUsersOnlyReceiveTheirOwnResult() = runBlocking {
        val events = MutableSharedFlow<Pair<Long, Boolean>>()
        val coordinator = FollowMenuCoordinator(events, 1_000)
        val requests = AtomicInteger()
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(1) { requests.incrementAndGet() }
        }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            coordinator.ensureFollowed(2) { requests.incrementAndGet() }
        }
        withTimeout(1_000) { events.subscriptionCount.first { it == 2 } }
        events.emit(99L to false)
        events.emit(1L to true)
        events.emit(2L to false)
        assertEquals(Outcome.Success(Unit), first.await())
        assertTrue(second.await() is Outcome.Failure)
        assertEquals(2, requests.get())
    }
}
