package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class BiliCommentImageRepositoryTest {
    private class FakeBiliHost(
        private val read: (String) -> EncodedImage?,
    ) : BiliHost {
        override fun readImage(reference: String): EncodedImage? = read(reference)
        override fun deviceInfo(): String = "device=test"
        override fun networkSummary(): String = "net=test"
    }

    @Test fun uploadReadsHostImageAndFormatsPicturesPayload() = runBlocking {
        var received = ""
        val host = FakeBiliHost { reference ->
            received = reference
            EncodedImage(byteArrayOf(1, 2, 3, 4), "image/png", "png", 640, 480)
        }
        val (bili, _) = biliDataForTest(host = host) { request ->
            assertEquals("/x/dynamic/feed/draw/upload_bfs", request.url.encodedPath)
            jsonResponse(
                request,
                """{"code":0,"data":{"image_url":"https://i0.hdslb.com/bfs/new_dyn/ok.png","image_width":640,"image_height":480,"img_size":1.5}}""",
            )
        }
        val result = bili.commentImage.upload("content://picker/图片%20a")
        assertEquals("content://picker/图片%20a", received)
        assertTrue(result is Outcome.Success)
        val json = JSONArray((result as Outcome.Success).value).getJSONObject(0)
        assertEquals("https://i0.hdslb.com/bfs/new_dyn/ok.png", json.getString("img_src"))
        assertEquals(640, json.getInt("img_width"))
        assertEquals(480, json.getInt("img_height"))
    }

    @Test fun missingImageAndUploadFailuresReturnNullOutcomeAndCancellationPropagates() = runBlocking {
        val (missingHost, _) = biliDataForTest(host = FakeBiliHost { null }) { error("should not hit network") }
        assertEquals(Outcome.Success(null), missingHost.commentImage.upload("one"))

        val (failingNet, _) = biliDataForTest(
            host = FakeBiliHost { EncodedImage(byteArrayOf(1), "image/jpeg", "jpg", 10, 10) },
        ) { throw IOException("offline") }
        assertEquals(Outcome.Success(null), failingNet.commentImage.upload("one"))

        val (cancelled, _) = biliDataForTest(
            host = FakeBiliHost { throw CancellationException("leave") },
        ) { error("should not hit network") }
        try {
            cancelled.commentImage.upload("one")
            fail("取消必须传播")
        } catch (cancel: CancellationException) {
            assertEquals("leave", cancel.message)
        }
    }

    @Test fun picturePayloadParsingToleratesEscapesAndGarbage() {
        val (bili, _) = biliDataForTest(host = FakeBiliHost { null }) { error("should not hit network") }
        assertEquals(
            listOf("https://example.com/a.jpg?x=1&y=2"),
            bili.commentImage.pictureUrls("""[{"url":"https:\/\/example.com\/a.jpg?x=1\u0026y=2"}]"""),
        )
        assertEquals(emptyList<String>(), bili.commentImage.pictureUrls(null))
        assertEquals(emptyList<String>(), bili.commentImage.pictureUrls("not json"))
        assertEquals(emptyList<String>(), bili.commentImage.pictureUrls("""[{"img_src":""}]"""))
    }

    @Test fun ignoresNestedLinksAndKeepsPictureOrder() {
        val (bili, _) = biliDataForTest(host = FakeBiliHost { null }) { error("should not hit network") }
        val payload = """[{"img_src":"https://example.com/a.jpg","url":"other","meta":{"url":"nested"}},
            {"img_src":"","url":"https://example.com/b.jpg"},42]"""
        assertEquals(
            listOf("https://example.com/a.jpg", "https://example.com/b.jpg"),
            bili.commentImage.pictureUrls(payload),
        )
    }
}
