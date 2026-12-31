package com.aritxonly.bdfun.feature.comment.application

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentLocalProjectionTest {
    @Test fun localCommentKeepsUploadedPictures() {
        val item = localCommentItem(
            rpid = 42L, text = "带图", profile = null, oid = 1L,
            root = 0L, parent = 0L, nowMs = 1_000L, pictures = listOf("https://i0.hdslb.com/bfs/new_dyn/a.jpg"),
        )
        assertEquals(listOf("https://i0.hdslb.com/bfs/new_dyn/a.jpg"), item.pictures)
    }
}
