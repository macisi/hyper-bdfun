package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.core.model.comment.CommentItem

@Composable
internal fun CommentThreadParentCard(
    comment: CommentItem, threadRoot: CommentItem, runtime: CommentPageRuntime,
    callbacks: ThreadSheetCallbacks,
) {
    val page = LocalVideoPageState.current
    val likes = page.dependencies.comments.likes
    // 与主评论区结构一致：直接平铺一行评论，不再套圆角矩形背景。
    // 定位失败时也会退化为闪这一张根评论卡片。
    Box(Modifier.fillMaxWidth().commentFlash(comment.rpid)) {
    CommentRow(
        item = comment.copy(
            replyCount = 0,
            extras = comment.extras.copy(previewReplies = emptyList()),
            liked = likes.isLiked(comment),
            like = likes.likeCount(comment),
        ),
        disliked = likes.dislikedMap[comment.rpid] == true,
        actions = CommentRowActions(
            onLike = { callbacks.onLike(comment) },
            onDislike = { runtime.toggleDislike(comment) },
            onReply = { replyToThread(runtime, threadRoot.rpid, comment) },
            onLongPress = { bounds, state ->
                runtime.menu.open(comment, state, Offset(bounds.left, bounds.top))
            },
            onMore = { _, state ->
                runtime.menu.open(comment, state, null)
            },
            onOpenReplies = {},
            onReplyToReply = { reply -> replyToThread(runtime, threadRoot.rpid, reply) },
            onLongPressReply = { reply, bounds, state ->
                runtime.menu.open(reply, state, Offset(bounds.left, bounds.top))
            },
            onPreviewLike = { callbacks.onLike(it) },
            onSeek = if (runtime.bindHostComposer) page.seekAction?.let { action ->
                { seconds: Int -> action(seconds * 1000L) }
            } else null,
        ),
    )
    }
}

/** 楼中楼的回复统一回到主评论区那个输入框：根固定为楼中楼根评论，父为被回复者。 */
internal fun replyToThread(runtime: CommentPageRuntime, rootRpid: Long, target: CommentItem) {
    if (!runtime.guardHostReplyComposer()) return
    runtime.page.replyTarget.set(target.uname, target.mid, rootRpid, target.rpid, target.message)
    runtime.page.requestReplyFocus++
}
