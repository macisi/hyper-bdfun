package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.*

internal class BiliCommentContentRepository(private val api: BiliApiContext) : CommentContentRepository {
    override suspend fun page(query: CommentQuery, page: Int) = biliOutcome {
        if (query.root > 0) api.repliesByOid(query.oid, query.type, query.root, page, query.upMid, !query.sortHot)
        else api.commentsByOid(query.oid, query.type, page, query.upMid, if (query.sortHot) 2 else 0)
    }
    override suspend fun post(post: CommentPost) = biliOutcome {
        api.addCommentByOid(
            post.query.oid, post.query.type, post.text, post.root, post.parent,
            post.pictures, post.atNameToMid, post.syncToDynamic,
        )
    }
    override suspend fun like(query: CommentQuery, rpid: Long, liked: Boolean) = biliOutcome {
        api.likeCommentByOid(query.oid, query.type, rpid, liked); Unit
    }
    override suspend fun report(query: CommentQuery, rpid: Long) = biliOutcome {
        api.reportCommentByOid(query.oid, query.type, rpid); Unit
    }
    override suspend fun delete(query: CommentQuery, rpid: Long) = biliOutcome {
        api.deleteCommentByOid(query.oid, query.type, rpid); Unit
    }
    override suspend fun block(mid: Long) = biliOutcome { api.blockUser(mid); Unit }
}
