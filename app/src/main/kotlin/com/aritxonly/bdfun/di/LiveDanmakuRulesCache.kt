package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.application.SessionIdentity
import com.aritxonly.bdfun.core.domain.VideoMetadataRepository
import com.aritxonly.bdfun.feature.video.application.DanmakuModerationStateHolder

/** 直播弹幕屏蔽规则按账号身份缓存，切换账号后旧规则不再复用。 */
internal class LiveDanmakuRulesCache(private val repository: VideoMetadataRepository) {
    private var owner: SessionIdentity? = null
    private var holder: DanmakuModerationStateHolder? = null

    fun current(identity: SessionIdentity): DanmakuModerationStateHolder {
        if (identity != owner) {
            owner = identity
            holder = null
        }
        return holder ?: DanmakuModerationStateHolder(repository).also { holder = it }
    }
}
