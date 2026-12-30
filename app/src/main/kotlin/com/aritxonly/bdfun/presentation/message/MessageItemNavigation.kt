package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.message.MessageItem
import com.aritxonly.bdfun.feature.message.application.MessageFeedKind
import com.aritxonly.bdfun.feature.message.application.ResolvedMessageTarget
import com.aritxonly.bdfun.navigateToFeed
import com.aritxonly.bdfun.navigateToVideoAtComment
import kotlinx.coroutines.launch

internal fun openMessageItem(
    item: MessageItem, kind: MessageFeedKind,
    resolve: suspend (MessageItem) -> ResolvedMessageTarget,
    scope: kotlinx.coroutines.CoroutineScope, context: android.content.Context,
) {
    com.aritxonly.bdfun.data.LogCollector.record(
        "MSGOPEN",
        "id=${item.id} business=${item.businessId} aid=${item.aid} bvid=${item.bvid} " +
            "root=${item.rootRpid} target=${item.targetRpid} source=${item.sourceRpid} " +
            "uri=${item.nativeUri} kind=$kind",
    )
    scope.launch {
        when (val target = resolve(item)) {
            is ResolvedMessageTarget.Feed ->
                navigateToFeed(context, target.item, commentRoot = target.rootRpid, commentTarget = target.targetRpid)
            is ResolvedMessageTarget.Video -> navigateToVideoAtComment(
                context = context,
                aid = target.aid,
                bvid = target.bvid,
                title = target.title,
                rootRpid = target.rootRpid,
                targetRpid = target.targetRpid,
                seekMs = target.seekMs,
            )
            is ResolvedMessageTarget.Unavailable -> context.showToast(target.message)
        }
    }
}
