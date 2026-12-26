package com.aritxonly.bdfun.di

import android.content.Context
import java.io.File

internal fun createHomeRecommendationCache(
    context: Context,
    account: Long,
    web: Boolean = false,
    prefetchDimensions: (List<com.aritxonly.bdfun.core.model.video.VideoItem>) -> Unit = {},
): com.aritxonly.bdfun.core.domain.HomeFeedCache {
    val delegate = com.aritxonly.bdfun.infra.storage.FileHomeFeedCache(
        File(context.cacheDir, "home_feed/${account}_${web}.json"),
    )
    return object : com.aritxonly.bdfun.core.domain.HomeFeedCache {
        override suspend fun read() = delegate.read().also { result ->
            (result as? com.aritxonly.bdfun.core.common.Outcome.Success)?.value?.let(prefetchDimensions)
        }
        override suspend fun write(items: List<com.aritxonly.bdfun.core.model.video.VideoItem>) = delegate.write(items)
    }
}
