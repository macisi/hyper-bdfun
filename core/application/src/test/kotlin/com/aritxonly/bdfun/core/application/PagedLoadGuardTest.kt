package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagedLoadGuardTest {
    @Test fun deliversSuccessAndFinishes() = runBlocking {
        val guard = PagedLoadGuard<String>()
        var loading = false
        var value = ""
        guard.run(
            key = "k",
            isOwnerValid = { true },
            onStart = { loading = true },
            fetch = { Outcome.Success("ok") },
            onSuccess = { value = it },
            onFailure = { error("unexpected") },
            onFinish = { loading = false },
        )
        assertEquals("ok", value)
        assertFalse(loading)
    }

    @Test fun deliversFailureAndFinishes() = runBlocking {
        val guard = PagedLoadGuard<String>()
        var loading = false
        var error: AppError? = null
        guard.run<String>(
            key = "k",
            isOwnerValid = { true },
            onStart = { loading = true },
            fetch = { Outcome.Failure(AppError.Network("boom")) },
            onSuccess = { error("unexpected") },
            onFailure = { error = it },
            onFinish = { loading = false },
        )
        assertEquals(AppError.Network("boom"), error)
        assertFalse(loading)
    }

    @Test fun cancellationStillRunsOnFinish() = runBlocking {
        val guard = PagedLoadGuard<String>()
        var loading = false
        var threw = false
        try {
            guard.run<String>(
                key = "k",
                isOwnerValid = { true },
                onStart = { loading = true },
                fetch = { throw CancellationException("cancelled") },
                onSuccess = {},
                onFailure = {},
                onFinish = { loading = false },
            )
        } catch (_: CancellationException) {
            threw = true
        }
        assertTrue(threw)
        assertFalse(loading)
    }

    @Test fun newerRequestSupersedesOlderRequestWithoutResettingLoadingEarly() = runBlocking {
        val guard = PagedLoadGuard<String>()
        val firstGate = CompletableDeferred<Outcome<String>>()
        val secondGate = CompletableDeferred<Outcome<String>>()
        val results = mutableListOf<String>()
        var finishes = 0
        var loading = false

        val job1 = launch(start = CoroutineStart.UNDISPATCHED) {
            guard.run("k", { true }, { loading = true }, { firstGate.await() },
                { results += it }, {}, { finishes++; loading = false })
        }
        val job2 = launch(start = CoroutineStart.UNDISPATCHED) {
            guard.run("k", { true }, { loading = true }, { secondGate.await() },
                { results += it }, {}, { finishes++; loading = false })
        }

        firstGate.complete(Outcome.Success("stale"))
        job1.join()
        assertEquals(emptyList<String>(), results)
        assertEquals(0, finishes)
        assertTrue(loading)

        secondGate.complete(Outcome.Success("fresh"))
        job2.join()
        assertEquals(listOf("fresh"), results)
        assertEquals(1, finishes)
        assertFalse(loading)
    }

    @Test fun dropsResultWhenOwnerBecomesInvalid() = runBlocking {
        val guard = PagedLoadGuard<String>()
        var valid = true
        var received = false
        var loading = false
        guard.run(
            key = "k",
            isOwnerValid = { valid },
            onStart = { loading = true },
            fetch = {
                valid = false
                Outcome.Success("stale")
            },
            onSuccess = { received = true },
            onFailure = { received = true },
            onFinish = { loading = false },
        )
        assertFalse(received)
        assertFalse(loading)
    }
}
