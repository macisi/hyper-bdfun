package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.domain.CommentQuery
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.user.UserProfile

/** 评论会话请求参数。 */
internal data class CommentSessionRequest(
    val aid: Long,
    val upMid: Long,
    val title: String,
    val bvid: String = "",
    val commentOid: String = aid.toString(),
    val commentType: Int = 1,
) {
    val oidLong: Long get() = commentOid.toLongOrNull() ?: 0L

    fun query(root: Long = 0L, sortHot: Boolean = true): CommentQuery =
        CommentQuery(commentOid, commentType, upMid, root, sortHot)
}

/** 评论会话跨边界依赖。 */
internal class CommentSessionDependencies(
    val profile: () -> UserProfile?,
    val recordSentHistory: (text: String, rpid: Long, root: Long) -> Unit,
    val clock: () -> Long = System::currentTimeMillis,
)

/** 评论输入框提交参数。 */
internal data class CommentSubmitRequest(
    val text: String,
    val pictures: String? = null,
    val syncToDynamic: Boolean = false,
    val selectedMentions: Map<String, Long> = emptyMap(),
    val targetName: String? = null,
    val targetMid: Long = 0L,
    val targetRoot: Long = 0L,
    val targetParent: Long = 0L,
)

/** 楼中楼展开层只读会话快照（已完成本地追加、删除过滤与排序合并）。 */
internal data class CommentThreadSessionState(
    val visible: Boolean = false,
    val target: CommentItem? = null,
    val focusRpid: Long = 0L,
    val replies: List<CommentItem> = emptyList(),
    val localCount: Int = 0,
    val loading: Boolean = false,
    val end: Boolean = false,
    val error: AppError? = null,
    val sortHot: Boolean = false,
    val page: Int = 0,
    val latestLocalRpid: Long = 0L,
    val localRevision: Long = 0L,
)

/** 评论页统一只读会话快照。 */
internal data class CommentSessionState(
    val main: CommentListState,
    val thread: CommentThreadSessionState = CommentThreadSessionState(),
    val action: CommentActionState = CommentActionState(),
    val repliesCollapsed: Boolean = false,
)

/** 评论会话向 UI 宿主发出的一次性副作用事件。 */
internal sealed interface CommentSessionEffect {
    data class ShowToast(val message: String) : CommentSessionEffect
    data class BurstParticle(val rpid: Long) : CommentSessionEffect
    data class ScrollMainToHeaderAndFlash(val rpid: Long) : CommentSessionEffect
    data class ScrollMainToIndexAndFlash(val index: Int, val rpid: Long) : CommentSessionEffect
    data class FlashMain(val rpid: Long) : CommentSessionEffect
    data object DismissMenu : CommentSessionEffect
}
