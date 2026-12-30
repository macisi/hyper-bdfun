package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.CommentImageRepository

internal class BiliCommentImageRepository(private val api: BiliApiContext) : CommentImageRepository {
    override suspend fun upload(reference: String) = biliOutcome { api.uploadCommentImage(reference) }
}
