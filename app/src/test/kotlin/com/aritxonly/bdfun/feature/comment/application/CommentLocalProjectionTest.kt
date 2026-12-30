package com.aritxonly.bdfun.feature.comment.application

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentLocalProjectionTest {
    @Test fun localCommentKeepsUploadedPictures() {
        val payload = """[{"img_src":"https://i0.hdslb.com/bfs/new_dyn/a.jpg","img_width":100,"img_height":80}]"""
        val item = localCommentItem(
            rpid = 42L, text = "带图", profile = null, oid = 1L,
            root = 0L, parent = 0L, nowMs = 1_000L, picturesPayload = payload,
        )
        assertEquals(listOf("https://i0.hdslb.com/bfs/new_dyn/a.jpg"), item.pictures)
    }

    @Test fun picturePayloadParsingToleratesEscapesAndGarbage() {
        assertEquals(
            listOf("https://example.com/a.jpg?x=1&y=2"),
            localCommentPictures("""[{"url":"https:\/\/example.com\/a.jpg?x=1\u0026y=2"}]"""),
        )
        assertEquals(emptyList<String>(), localCommentPictures(null))
        assertEquals(emptyList<String>(), localCommentPictures("not json"))
        assertEquals(emptyList<String>(), localCommentPictures("""[{"img_src":""}]"""))
    }
}
