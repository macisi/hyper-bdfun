package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.model.video.VideoStartPosition

/** 本机发送记录进入视频页时唯一的目标快照，兼容弹幕时间点与评论定位。 */
fun sentRecordVideoItem(record: SentRecord): VideoItem? =
    if (record.bvid.isBlank()) null else VideoItem(
        bvid = record.bvid,
        aid = 0,
        title = record.title,
        cover = "",
        ownerName = "",
        ownerFace = "",
        ownerMid = 0,
        play = 0,
        danmaku = 0,
        duration = 0,
        pubdate = 0,
        extras = VideoItemExtras(
            startPosition = VideoStartPosition(
                ms = record.videoTimeMs,
                commentRootRpid = record.commentRootRpid,
                commentTargetRpid = record.commentTargetRpid,
            ),
        ),
    )
