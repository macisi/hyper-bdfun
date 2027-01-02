package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.application.CommentLikeStore
import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.CommentAiBlockConfig
import com.aritxonly.bdfun.core.domain.CommentContentRepository
import com.aritxonly.bdfun.core.domain.CommentImageRepository
import com.aritxonly.bdfun.core.domain.CommentPost
import com.aritxonly.bdfun.core.domain.CommentQuery
import com.aritxonly.bdfun.core.model.comment.CommentExtras
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.comment.CommentPage
import com.aritxonly.bdfun.core.model.user.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.yield

internal class FakeCommentContentRepository : CommentContentRepository {
    val pageRequests = mutableListOf<Pair<CommentQuery, Int>>()
    val sentPosts = mutableListOf<CommentPost>()
    val likedCalls = mutableListOf<Triple<CommentQuery, Long, Boolean>>()
    val reportedRpids = mutableListOf<Long>()
    val deletedRpids = mutableListOf<Long>()
    val blockedMids = mutableListOf<Long>()

    var pageHandler: suspend (CommentQuery, Int) -> Outcome<CommentPage> = { _, page ->
        Outcome.Success(CommentPage(emptyList(), page, isEnd = true, total = 0))
    }
    var postHandler: suspend (CommentPost) -> Outcome<Long?> = { Outcome.Success(55L) }
    var likeHandler: suspend (CommentQuery, Long, Boolean) -> Outcome<Unit> = { _, _, _ -> Outcome.Success(Unit) }
    var reportHandler: suspend (CommentQuery, Long) -> Outcome<Unit> = { _, _ -> Outcome.Success(Unit) }
    var deleteHandler: suspend (CommentQuery, Long) -> Outcome<Unit> = { _, _ -> Outcome.Success(Unit) }
    var blockHandler: suspend (Long) -> Outcome<Unit> = { Outcome.Success(Unit) }

    override suspend fun page(query: CommentQuery, page: Int): Outcome<CommentPage> {
        pageRequests += query to page
        return pageHandler(query, page)
    }

    override suspend fun post(post: CommentPost): Outcome<Long?> {
        sentPosts += post
        return postHandler(post)
    }

    override suspend fun like(query: CommentQuery, rpid: Long, liked: Boolean): Outcome<Unit> {
        likedCalls += Triple(query, rpid, liked)
        return likeHandler(query, rpid, liked)
    }

    override suspend fun report(query: CommentQuery, rpid: Long): Outcome<Unit> {
        reportedRpids += rpid
        return reportHandler(query, rpid)
    }

    override suspend fun delete(query: CommentQuery, rpid: Long): Outcome<Unit> {
        deletedRpids += rpid
        return deleteHandler(query, rpid)
    }

    override suspend fun block(mid: Long): Outcome<Unit> {
        blockedMids += mid
        return blockHandler(mid)
    }
}

internal class FakeCommentImageRepository : CommentImageRepository {
    var pictureUrlsHandler: (String?) -> List<String> = { emptyList() }
    override suspend fun upload(reference: String): Outcome<String> =
        Outcome.Failure(AppError.Unknown("unused"))
    override fun pictureUrls(payload: String?): List<String> = pictureUrlsHandler(payload)
}

internal class CommentSessionTestEnv(
    var currentTimeMs: Long = 9_000L,
    var currentProfile: UserProfile? = UserProfile(
        mid = 100L,
        name = "我",
        face = "avatar",
        sign = "",
        level = 6,
        coins = 0.0,
        vip = false,
        vipLabel = "",
    ),
    var blockConfig: CommentAiBlockConfig = CommentAiBlockConfig(),
) {
    val repo = FakeCommentContentRepository()
    val images = FakeCommentImageRepository()
    val likes = CommentLikeStore()
    val recordedHistory = mutableListOf<String>()
    val factory = CommentStateFactory(
        content = repo,
        images = images,
        likes = likes,
        blockConfig = { blockConfig },
    )

    fun createSession(
        scope: CoroutineScope,
        request: CommentSessionRequest = CommentSessionRequest(
            aid = 1000L,
            upMid = 9L,
            title = "测试视频",
            bvid = "BV1test",
            commentOid = "1000",
            commentType = 1,
        ),
    ): CommentSession = factory.session(
        request = request,
        dependencies = CommentSessionDependencies(
            profile = { currentProfile },
            recordSentHistory = { text, _, _ -> recordedHistory += text },
            clock = { currentTimeMs },
        ),
        parentScope = scope,
    )
}

internal fun testCommentItem(
    rpid: Long,
    root: Long = 0L,
    parent: Long = 0L,
    uname: String = "用户$rpid",
    mid: Long = rpid + 1000L,
    like: Int = 0,
    replyCount: Int = 0,
    previewReplies: List<CommentItem> = emptyList(),
): CommentItem = CommentItem(
    rpid = rpid,
    uname = uname,
    avatar = "",
    message = "消息$rpid",
    like = like,
    ctime = 1L,
    level = 3,
    replyCount = replyCount,
    isUp = false,
    isTop = false,
    extras = CommentExtras(
        mid = mid,
        oid = 1000L,
        root = root,
        parent = parent,
        previewReplies = previewReplies,
    ),
)

internal suspend fun drainCoroutines(turns: Int = 6) {
    repeat(turns) { yield() }
}
