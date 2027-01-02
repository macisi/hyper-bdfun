package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.cache.CacheStatus
import com.aritxonly.bdfun.core.model.video.PlayInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CacheRetryTest {
    private val failed = cacheEntry(CacheStatus.Failed).copy(error = "timeout")
    private val source = PlayInfo(listOf(cacheQuality()), "audio", null, 12_000, listOf(80))

    @Test fun restoredFailureRefreshesOnceAndKeepsOriginalPartAndQuality() = runBlocking {
        val files = CacheFilesFake().apply { restored = listOf(failed) }
        val transfer = CacheTransferFake(files)
        val gate = CompletableDeferred<Unit>()
        var refreshes = 0
        val queue = cacheQueue(files, transfer, refresh = { entry ->
            refreshes++
            assertEquals(failed.video, entry.video)
            assertEquals(failed.qualityId, entry.qualityId)
            gate.await()
            source
        })
        queue.initialize()
        assertTrue(queue.retry(failed.id))
        assertFalse(queue.retry(failed.id))
        assertNull(queue.items.single().error)
        assertEquals(0L, queue.items.single().bytes)
        gate.complete(Unit)
        assertEquals(1, refreshes)
        assertEquals(CacheStatus.Completed, queue.items.single().status)
        assertEquals(listOf("GET:video", "GET:audio"), transfer.calls.filter { it.startsWith("GET:") })
        assertFalse(queue.retry(failed.id))
        queue.close()
    }

    @Test fun deletingWhileRefreshingDoesNotResurrectEntry() = runBlocking {
        val files = CacheFilesFake().apply { restored = listOf(failed) }
        val transfer = CacheTransferFake(files)
        val gate = CompletableDeferred<Unit>()
        val queue = cacheQueue(files, transfer, refresh = { gate.await(); source })
        queue.initialize()
        assertTrue(queue.retry(failed.id))
        queue.delete(failed.id)
        gate.complete(Unit)
        assertTrue(queue.items.isEmpty())
        assertTrue(transfer.calls.isEmpty())
        assertFalse(queue.retry(failed.id))
        queue.close()
    }

    @Test fun missingQualityOrAudioNeverDownloadsAnotherStream() = runBlocking {
        val files = CacheFilesFake().apply { restored = listOf(failed) }
        val transfer = CacheTransferFake(files)
        var info = source.copy(qualities = listOf(cacheQuality().copy(id = 64)))
        val queue = cacheQueue(files, transfer, refresh = { info })
        queue.initialize()
        assertTrue(queue.retry(failed.id))
        assertEquals(CacheStatus.Failed, queue.items.single().status)
        info = source.copy(audioUrl = null)
        assertTrue(queue.retry(failed.id))
        assertEquals(CacheStatus.Failed, queue.items.single().status)
        assertTrue(transfer.calls.isEmpty())
        info = source
        assertTrue(queue.retry(failed.id))
        assertEquals(CacheStatus.Completed, queue.items.single().status)
        queue.close()
    }
}
