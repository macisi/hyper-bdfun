package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.CommentImageRepository

internal class BiliCommentImageRepository(private val api: BiliApiContext) : CommentImageRepository {
    override suspend fun upload(reference: String) = biliOutcome { api.uploadCommentImage(reference) }
    override fun pictureUrls(payload: String?): List<String> {
        if (payload.isNullOrBlank()) return emptyList()
        return try {
            com.aritxonly.bdfun.infra.bili.mapper.commentPictures(org.json.JSONArray(payload))
        } catch (_: org.json.JSONException) {
            emptyList()
        }
    }
}
