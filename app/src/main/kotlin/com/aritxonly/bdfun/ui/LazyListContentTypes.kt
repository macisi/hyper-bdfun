package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.message.ChatMessage

internal fun feedItemContentType(item: FeedItem): String = when {
    item.video != null -> "feed_video"
    item.attachments.orig != null -> "feed_forward"
    item.attachments.liveRecommendation != null -> "feed_live"
    item.attachments.pgcSeasonId > 0L || item.attachments.pgcCover.isNotBlank() -> "feed_pgc"
    item.images.isNotEmpty() -> "feed_images"
    else -> "feed_text"
}

internal fun commentItemContentType(item: CommentItem): String = when {
    item.extras.pictures.isNotEmpty() && item.previewReplies.isNotEmpty() -> "comment_pic_replies"
    item.extras.pictures.isNotEmpty() -> "comment_pic"
    item.previewReplies.isNotEmpty() -> "comment_replies"
    else -> "comment_text"
}

internal fun chatMessageContentType(message: ChatMessage): String = when {
    message.withdrawn -> "chat_withdrawn"
    message.card != null -> "chat_card"
    message.sharedVideo != null -> "chat_video"
    message.imageUrl.isNotBlank() -> "chat_image"
    message.isMine -> "chat_text_mine"
    else -> "chat_text_other"
}
