package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.DanmakuPost
import com.aritxonly.bdfun.core.domain.DanmakuReport
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import kotlinx.coroutines.launch

/** 预加载当前视频所属的收藏夹列表。 */
fun VideoDetailSession.ensureFavoritesLoaded() {
    if (!ensureLogin()) return
    sessionScope.launch { interactionHolder.loadFavorites() }
}

/** 将当前视频加入稍后再看。 */
fun VideoDetailSession.addWatchLater() = performInteraction { interactionHolder.watchLater() }

/** 弹幕快捷键触发关注（已关注时幂等跳过）。 */
fun VideoDetailSession.followFromDanmaku() {
    if (!interactionHolder.state.value.followed) toggleFollow()
}

/** 切换 UP 主关注状态。 */
fun VideoDetailSession.toggleFollow() {
    val mid = detailHolder.state.value.detail?.ownerMid ?: launchRequest.video.ownerMid
    if (mid > 0L) performInteraction { interactionHolder.toggleFollow(mid) }
}

/** 切换联合投稿成员或 UP 主关注状态。 */
fun VideoDetailSession.toggleMemberFollow(mid: Long) {
    val ownerMid = detailHolder.state.value.detail?.ownerMid ?: launchRequest.video.ownerMid
    if (mid == ownerMid) toggleFollow()
    else if (mid > 0L) performInteraction { interactionHolder.toggleStaffFollow(mid) }
}

/** 切换合集订阅收藏。 */
fun VideoDetailSession.toggleSeasonFavorite() = performInteraction { interactionHolder.toggleSeasonFavorite() }

/** 点赞当前视频。 */
fun VideoDetailSession.toggleLike() = performInteraction { interactionHolder.toggleLike() }

/** 点踩当前视频。 */
fun VideoDetailSession.toggleDislike() = performInteraction { interactionHolder.toggleDislike() }

/** 请求打开投币面板（未登录或详情未就绪时拦截并提示）。 */
fun VideoDetailSession.requestCoin() {
    if (detailHolder.state.value.detail != null && ensureLogin()) {
        emitEffect(VideoDetailSessionEffect.OpenCoinSheet)
    }
}

/** 提交投币操作。 */
fun VideoDetailSession.coin(count: Int, alsoLike: Boolean = false) =
    performInteraction { interactionHolder.coin(count, alsoLike) }

/** 点按收藏按钮：未收藏时通知宿主展开面板，已收藏时直接移出收藏夹。 */
fun VideoDetailSession.toggleFavorite() {
    if (detailHolder.state.value.detail == null || !ensureLogin()) return
    if (!interactionHolder.state.value.favorited) {
        emitEffect(VideoDetailSessionEffect.OpenFavSheet)
    } else {
        performInteraction { interactionHolder.removeFavorites() }
    }
}

/** 一键三连。 */
fun VideoDetailSession.tripleAction() = performInteraction { interactionHolder.tripleAction() }

/** 全屏收藏面板内即时切换单个收藏夹归属。 */
fun VideoDetailSession.toggleFolder(folderId: Long) = performInteraction { interactionHolder.toggleFolder(folderId) }

/** 详情收藏面板点「完成」批量提交收藏夹变化；全部成功才发送收起事件。 */
fun VideoDetailSession.applyFolders(folderIds: Set<Long>) {
    if (!ensureLogin() || detailHolder.state.value.detail == null) return
    if (interactionHolder.state.value.folderIds == folderIds) {
        emitEffect(VideoDetailSessionEffect.CloseFavSheet)
        return
    }
    sessionScope.launch {
        val message = interactionHolder.applyFolders(folderIds)
        if (message != null) emitToast(message)
        if (message == null || interactionHolder.state.value.folderIds == folderIds) {
            emitEffect(VideoDetailSessionEffect.CloseFavSheet)
        }
    }
}

/** 新建收藏夹并提示结果。 */
fun VideoDetailSession.createFolder(title: String, isPublic: Boolean) {
    if (!ensureLogin()) return
    sessionScope.launch {
        when (val result = interactionHolder.createFolder(title, isPublic)) {
            is Outcome.Success -> emitToast("已创建「${result.value.title}」")
            is Outcome.Failure -> emitToast(result.error.messageOr("新建收藏夹失败"))
        }
    }
}

/** 全屏快速建夹并顺手将当前视频加入新收藏夹。 */
fun VideoDetailSession.createAndFavorite(title: String, isPublic: Boolean) {
    if (!ensureLogin()) return
    sessionScope.launch {
        when (val result = interactionHolder.createFolder(title, isPublic)) {
            is Outcome.Failure -> emitToast(result.error.messageOr("新建收藏夹失败"))
            is Outcome.Success -> {
                val folder = result.value
                if (folder.id in interactionHolder.state.value.folderIds) {
                    emitToast("已创建「${folder.title}」")
                    return@launch
                }
                val message = interactionHolder.toggleFolder(folder.id)
                val favorited = folder.id in interactionHolder.state.value.folderIds
                emitToast(
                    when {
                        message == null -> "已创建「${folder.title}」"
                        favorited -> "已创建「${folder.title}」并收藏"
                        else -> "已创建「${folder.title}」，但收藏失败"
                    },
                )
            }
        }
    }
}

/** 构造分享文本并记录分享次数。 */
fun VideoDetailSession.shareVideo() {
    val d = detailHolder.state.value.detail
    val fallbackVideo = launchRequest.video
    val url = if (d?.isPgc == true) {
        "https://www.bilibili.com/bangumi/play/ep${d.epId}"
    } else {
        "https://www.bilibili.com/video/${d?.bvid ?: fallbackVideo.bvid}"
    }
    emitEffect(
        VideoDetailSessionEffect.Share(
            text = "${d?.title ?: fallbackVideo.title} $url",
            aid = d?.aid ?: fallbackVideo.aid,
            epId = if (d?.isPgc == true) d.epId else 0L,
        ),
    )
    interactionHolder.recordShare()
}

/** 切换或关闭官方字幕轨。 */
fun VideoDetailSession.selectSubtitle(track: SubtitleTrack?) {
    sessionScope.launch { metadataHolder.selectSubtitle(track) }
}

/** 加载当前分 P 的 AI 视频总结。 */
fun VideoDetailSession.loadAiSummary(bvid: String, cid: Long, upMid: Long, force: Boolean = false) {
    sessionScope.launch { metadataHolder.loadAiSummary(bvid = bvid, cid = cid, upMid = upMid, force = force) }
}

/** 导出当前视频最优先字幕文本与语言名称。 */
suspend fun VideoDetailSession.loadExportSubtitles(): VideoExportSubtitles {
    val (cues, language) = metadataHolder.loadPreferredSubtitleCuesForExport()
    return VideoExportSubtitles(cues, language)
}

/** 发送弹幕；发送返回时校验分 P 未切换后再写入记录与局部弹幕层。 */
suspend fun VideoDetailSession.sendDanmaku(request: VideoDanmakuSendRequest): Boolean {
    val d = detailHolder.state.value.detail ?: return false
    val id = metadataHolder.sendDanmaku(
        DanmakuPost(
            cid = request.cid,
            bvid = d.bvid,
            text = request.text,
            progressMs = request.progressMs,
            mode = request.mode,
            fontSize = request.fontSize,
            color = request.color,
            aid = d.aid,
            appearance = request.appearance,
        ),
    ) ?: return false
    if (currentCid == request.cid) {
        deps.sentHistory().record(
            kind = "danmaku",
            text = request.text,
            bvid = d.bvid,
            title = d.title,
            videoTimeMs = request.progressMs,
        )
        detailHolder.appendDanmaku(
            DanmakuItem(
                timeMs = request.progressMs,
                mode = request.mode,
                color = request.color,
                size = request.fontSize / 25f,
                text = request.text,
                self = true,
                id = id,
                vipColor = request.appearance.vipColor,
                upIdentity = request.appearance.upIdentity,
            ),
        )
    }
    return true
}

/** 批量拉取弹幕点赞数。 */
suspend fun VideoDetailSession.loadDanmakuVotes(cid: Long, ids: List<Long>) =
    metadataHolder.loadDanmakuVotes(cid, ids)

/** 点赞或取消点赞单条弹幕。 */
suspend fun VideoDetailSession.likeDanmaku(cid: Long, dmid: Long) =
    metadataHolder.likeDanmaku(cid, dmid)

/** 举报单条弹幕。 */
suspend fun VideoDetailSession.reportDanmaku(request: VideoDanmakuReportRequest) =
    metadataHolder.reportDanmaku(DanmakuReport(request.cid, request.dmid, request.reason, request.content))

private fun VideoDetailSession.performInteraction(action: suspend () -> String?) {
    if (!ensureLogin()) return
    sessionScope.launch { action()?.let(::emitToast) }
}
