package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.Outcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.*
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CacheTransferRetryTest {
    @get:Rule val temp = TemporaryFolder()
    private val url = "https://example.test/video"

    private fun stalled(): ResponseBody {
        val source = object : ForwardingSource(Buffer().writeUtf8("abc")) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                val count = super.read(sink, byteCount)
                if (count < 0) throw SocketTimeoutException("timeout")
                return count
            }
        }
        return source.buffer().asResponseBody(contentLength = 6L)
    }

    private fun response(request: Request, body: ResponseBody, range: String? = null) =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
            .code(if (range == null) 200 else 206).header("ETag", "\"version1\"")
            .apply { if (range != null) header("Content-Range", range) }.body(body).build()

    @Test fun resumesTimedOutBodyWithoutDuplicatingBytes() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            if (++calls == 1) response(request, stalled()) else {
                assertEquals("bytes=3-", request.header("Range"))
                assertEquals("\"version1\"", request.header("If-Range"))
                response(request, "def".toResponseBody(), "bytes 3-5/6")
            }
        }.build()
        val target = temp.newFile()
        val progress = mutableListOf<Long>()
        val result = BiliVideoCacheTransfer(client).download(url, target.path) { progress += it }
        assertEquals(Outcome.Success(6L), result)
        assertEquals("abcdef", target.readText())
        assertEquals(listOf(3L, 6L), progress)
        assertEquals(2, calls)
    }

    @Test fun fullResponseToRangeReplacesPartialFile() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (++calls == 1) response(chain.request(), stalled())
            else response(chain.request(), "new file".toResponseBody())
        }.build()
        val target = temp.newFile()
        val result = BiliVideoCacheTransfer(client).download(url, target.path) {}
        assertEquals(Outcome.Success(8L), result)
        assertEquals("new file", target.readText())
    }

    @Test fun wrongRangeNeverGetsAppended() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (++calls == 1) response(chain.request(), stalled())
            else response(chain.request(), "cdef".toResponseBody(), "bytes 2-5/6")
        }.build()
        val target = temp.newFile()
        assertTrue(BiliVideoCacheTransfer(client).download(url, target.path) {} is Outcome.Failure)
        assertEquals("abc", target.readText())
    }

    @Test fun persistentTimeoutStopsAfterTwoRetries() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor {
            calls++
            throw SocketTimeoutException("timeout")
        }.build()
        val result = BiliVideoCacheTransfer(client).download(url, temp.newFile().path) {}
        assertTrue(result is Outcome.Failure)
        assertEquals(3, calls)
    }

    @Test fun cancellationInterruptsBlockedCallWithoutRetry() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val cancelled = CountDownLatch(1)
        var calls = 0
        val client = OkHttpClient.Builder().eventListener(object : EventListener() {
            override fun canceled(call: Call) = cancelled.countDown()
        }).addInterceptor {
            calls++
            started.complete(Unit)
            cancelled.await(5, TimeUnit.SECONDS)
            throw SocketTimeoutException("timeout")
        }.build()
        val job = launch { BiliVideoCacheTransfer(client).download(url, temp.newFile().path) {} }
        withTimeout(3000) {
            started.await()
            job.cancelAndJoin()
        }
        assertEquals(0L, cancelled.count)
        assertEquals(1, calls)
    }

    @Test fun withoutStrongValidatorStartsOverWithoutRange() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertNull(request.header("Range"))
            if (++calls == 1) response(request, stalled()).newBuilder().removeHeader("ETag").build()
            else response(request, "abcdef".toResponseBody())
        }.build()
        val target = temp.newFile()
        assertEquals(Outcome.Success(6L), BiliVideoCacheTransfer(client).download(url, target.path) {})
        assertEquals("abcdef", target.readText())
    }
}
