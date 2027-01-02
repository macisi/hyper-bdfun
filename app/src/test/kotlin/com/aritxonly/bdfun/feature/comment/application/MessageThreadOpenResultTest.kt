package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.domain.CommentQuery
import com.aritxonly.bdfun.core.model.comment.CommentItem
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageThreadOpenResultTest {
    private val query = CommentQuery("123", 1, 0, root = 7, sortHot = false)
    private val root = CommentItem(7, "UP", "", "根评论", 0, 0, 1, 0, false, false)

    private fun state(
        query: CommentQuery = this.query,
        error: AppError? = null,
        threadRoot: CommentItem? = null,
    ) = CommentListState(query = query, loading = false, error = error, threadRoot = threadRoot)

    @Test fun visibleSheetAndInactiveAccountWinBeforeLoadingState() {
        assertEquals(
            MessageThreadOpenResult.AlreadyOpen,
            classifyMessageThreadOpen(query, state(error = AppError.Network("offline")), active = false, sheetVisible = true),
        )
        assertEquals(
            MessageThreadOpenResult.Inactive,
            classifyMessageThreadOpen(query, state(), active = false, sheetVisible = false),
        )
    }

    @Test fun queryChangeThenLoadFailureAreNotReportedAsMissingComment() {
        assertEquals(
            MessageThreadOpenResult.Superseded,
            classifyMessageThreadOpen(query, state(query = query.copy(root = 8)), active = true, sheetVisible = false),
        )
        assertEquals(
            MessageThreadOpenResult.Failed,
            classifyMessageThreadOpen(query, state(error = AppError.Network("timeout")), active = true, sheetVisible = false),
        )
    }

    @Test fun onlyEmptySuccessfulResponseIsNotFound() {
        assertEquals(
            MessageThreadOpenResult.Opened,
            classifyMessageThreadOpen(query, state(threadRoot = root), active = true, sheetVisible = false),
        )
        assertEquals(
            MessageThreadOpenResult.NotFound,
            classifyMessageThreadOpen(query, state(), active = true, sheetVisible = false),
        )
    }
}
