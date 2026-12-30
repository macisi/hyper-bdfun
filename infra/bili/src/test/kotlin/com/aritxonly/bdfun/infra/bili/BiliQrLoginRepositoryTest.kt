package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.QrLoginResult
import com.aritxonly.bdfun.core.model.user.QrLogin
import com.aritxonly.bdfun.core.model.user.QrPoll
import com.aritxonly.bdfun.core.model.user.QrState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class BiliQrLoginRepositoryTest {
    @Test fun generatesQrAndPollsKeyThroughPassportEndpoints() = runBlocking {
        val (bili, _) = biliDataForTest { request ->
            when (request.url.encodedPath) {
                "/x/passport-tv-login/qrcode/auth_code" -> jsonResponse(
                    request,
                    """{"code":0,"data":{"url":"https://passport.bilibili.com/h5-app/passport/login/scan?key=k1","auth_code":"key1"}}""",
                )
                "/x/passport-tv-login/qrcode/poll" -> jsonResponse(
                    request,
                    """{"code":86090,"message":"scanned"}""",
                )
                else -> error("unexpected ${request.url}")
            }
        }
        assertEquals(
            QrLoginResult.Success(QrLogin("https://passport.bilibili.com/h5-app/passport/login/scan?key=k1", "key1")),
            bili.qrLogin.generate(),
        )
        assertEquals(
            QrLoginResult.Success(QrPoll(QrState.Scanned, "已扫码，请在手机上确认")),
            bili.qrLogin.poll("key1"),
        )
    }

    @Test fun mapsTransportAndServerErrorsToFailureAndPropagatesCancellation() = runBlocking {
        val (failing, _) = biliDataForTest { throw IOException("offline") }
        val genFailure = failing.qrLogin.generate()
        val pollFailure = failing.qrLogin.poll("key")
        assertTrue(genFailure is QrLoginResult.Failure && !genFailure.message.isNullOrBlank())
        assertTrue(pollFailure is QrLoginResult.Failure && !pollFailure.message.isNullOrBlank())

        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val (blocking, _) = biliDataForTest { request ->
            entered.countDown()
            release.await(2, TimeUnit.SECONDS)
            jsonResponse(request, """{"code":0,"data":{}}""")
        }
        var genCancelled = false
        var pollCancelled = false
        val genJob = launch(Dispatchers.Default) {
            try {
                blocking.qrLogin.generate()
                fail("cancelled generate")
            } catch (e: CancellationException) {
                genCancelled = true
                throw e
            }
        }
        val pollJob = launch(Dispatchers.Default) {
            try {
                blocking.qrLogin.poll("key")
                fail("cancelled poll")
            } catch (e: CancellationException) {
                pollCancelled = true
                throw e
            }
        }
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        genJob.cancelAndJoin()
        pollJob.cancelAndJoin()
        release.countDown()
        assertTrue(genCancelled)
        assertTrue(pollCancelled)
    }
}
