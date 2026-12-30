package com.aritxonly.bdfun.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoDanmakuReportRequest
import com.aritxonly.bdfun.feature.video.application.VideoDanmakuSendRequest
import com.aritxonly.bdfun.feature.video.application.VideoDetailSession
import com.aritxonly.bdfun.feature.video.application.likeDanmaku
import com.aritxonly.bdfun.feature.video.application.loadDanmakuVotes
import com.aritxonly.bdfun.feature.video.application.reportDanmaku
import com.aritxonly.bdfun.feature.video.application.sendDanmaku

@Composable
fun RegisterVideoDanmakuSender(
    detail: VideoDetail?,
    currentCid: Long,
    session: com.aritxonly.bdfun.feature.video.application.VideoDetailSession,
    ports: VideoDetailEffectPorts,
) {
    val videoPageBus = ports.danmaku
    // 本页发送器共享给采集层外的Activity覆盖层，仍随原aid/cid绑定和释放。
    DisposableEffect(currentCid, detail?.aid, session) {
        val d = detail
        if (d != null) {
            videoPageBus.danmakuModeration = session.danmakuModeration
            videoPageBus.danmakuReporter = { id, reason, content ->
                session.reportDanmaku(
                    com.aritxonly.bdfun.feature.video.application.VideoDanmakuReportRequest(
                        currentCid, id, reason, content,
                    ),
                )
            }
            videoPageBus.danmakuVotes = session.danmakuVotes
            videoPageBus.danmakuVoteLoader = { ids -> session.loadDanmakuVotes(currentCid, ids) }
            videoPageBus.danmakuLiker = { id -> session.likeDanmaku(currentCid, id) }
            videoPageBus.aid = d.aid
            videoPageBus.cid = currentCid
            videoPageBus.danmakuOwnerMid = d.ownerMid
            val send: StyledDanmakuSender = { text, mode, fontSize, color, appearance ->
                session.sendDanmaku(
                    com.aritxonly.bdfun.feature.video.application.VideoDanmakuSendRequest(
                        cid = currentCid,
                        text = text,
                        mode = mode,
                        fontSize = fontSize,
                        color = color,
                        appearance = appearance,
                        progressMs = videoPageBus.danmakuProgressMs,
                    ),
                )
            }
            videoPageBus.styledDanmakuSender = send
            videoPageBus.danmakuSender = { text, mode, size, color ->
                send(text, mode, size, color, com.aritxonly.bdfun.core.domain.DanmakuSendAppearance())
            }
        }
        onDispose {
            videoPageBus.danmakuOwnerMid = 0
            videoPageBus.styledDanmakuSender = null
            videoPageBus.danmakuModeration = null
            videoPageBus.danmakuSender = null
            videoPageBus.danmakuLiker = null
            videoPageBus.danmakuVotes = null
            videoPageBus.danmakuVoteLoader = null
            videoPageBus.danmakuReporter = null
        }
    }
}

@Composable
fun BindBackgroundVideoMetadata(video: VideoItem, detail: VideoDetail?, currentCid: Long, requestedQuality: Int, ports: VideoDetailEffectPorts) {
    // 底栏唱片用：当前播放的视频、标题、封面、集数。切 P / 切合集时一起更新。
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(
        lifecycle,
        video.bvid,
        detail?.bvid,
        detail?.title,
        detail?.cover,
        currentCid,
        requestedQuality,
    ) {
        val d = detail
        val item = video.copy(
            bvid = d?.bvid ?: video.bvid,
            aid = d?.aid ?: video.aid,
            title = d?.title ?: video.title,
            cover = d?.cover ?: video.cover,
            ownerName = d?.ownerName ?: video.ownerName,
            ownerFace = d?.ownerFace ?: video.ownerFace,
            ownerMid = d?.ownerMid ?: video.ownerMid,
            play = d?.play ?: video.play,
            danmaku = d?.danmaku ?: video.danmaku,
            duration = d?.duration ?: video.duration,
            pubdate = d?.pubdate ?: video.pubdate,
            extras = video.extras.copy(
                cid = currentCid,
            ),
        )
        // 后台播放中自动切 P / 切合集时 Activity 处于 STOPPED，仍持有前台会话时也必须即时同步元数据。
        if (ports.ownsBackgroundPlayback()) {
            ports.updateBackground(item, d, currentCid, requestedQuality)
        } else {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                ports.updateBackground(item, d, currentCid, requestedQuality)
            }
        }
    }
}
