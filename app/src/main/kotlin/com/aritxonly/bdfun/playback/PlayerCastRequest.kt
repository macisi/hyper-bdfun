package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.cast.CastRequestState
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import kotlinx.coroutines.launch

/** 换稿、分 P 或清晰度时取消旧投屏请求，避免把前一条视频投给电视；仅负责投屏地址解析。 */
@Composable
internal fun rememberCastRequest(media: VideoMediaInput, cid: Long): () -> Unit =
    key(media.bvid, cid, media.info, media.quality) {
        val context = LocalContext.current
        val preloader = LocalVideoPageState.current.dependencies.portrait.preloader
        val scope = rememberCoroutineScope()
        val resolver = remember(media.detail) {
            OnDemandStream(media.info?.fallbackUrl) {
                val detail = media.detail
                if (detail == null || cid <= 0L || media.info?.qualities.isNullOrEmpty()) null
                else preloader.fallback(VideoStreamRequest(detail, media.quality?.id ?: 80, cid))
            }
        }
        val cast: () -> Unit = {
            scope.launch {
                val url = resolver.resolve()
                if (url == null) context.showToast("未获取到可投屏的音视频地址")
                else CastRequestState.request(url)
            }
        }
        cast
    }
