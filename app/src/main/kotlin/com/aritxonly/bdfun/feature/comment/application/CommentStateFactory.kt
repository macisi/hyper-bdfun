package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.application.CommentLikeStore
import com.aritxonly.bdfun.core.domain.CommentAiBlockConfig
import com.aritxonly.bdfun.core.domain.CommentContentRepository
import com.aritxonly.bdfun.core.domain.CommentImageRepository
import kotlinx.coroutines.CoroutineScope

/** 评论页与独立草稿栏共用同一个工厂，统一创建评论会话并共享账号内点赞快照。 */
internal class CommentStateFactory(
    private val content: CommentContentRepository,
    private val images: CommentImageRepository,
    private val likes: CommentLikeStore,
    /** 每次拉取时读取当前屏蔽设置，改设置后下一次翻页/刷新即生效，不做组合期快照。 */
    private val blockConfig: () -> CommentAiBlockConfig = { CommentAiBlockConfig() },
) {
    fun session(
        request: CommentSessionRequest,
        dependencies: CommentSessionDependencies,
        parentScope: CoroutineScope,
    ): CommentSession {
        val initialQuery = request.query()
        return CommentSession(
            request = request,
            deps = dependencies,
            listHolder = CommentListStateHolder(content, initialQuery, blockConfig),
            repliesHolder = CommentListStateHolder(content, initialQuery, blockConfig),
            actionsHolder = CommentActionsStateHolder(content, initialQuery, likes),
            parentScope = parentScope,
            pictureUrls = images::pictureUrls,
        )
    }

    fun composer() = CommentComposerStateHolder(images)
}
