package com.aritxonly.bdfun.di

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.aritxonly.bdfun.infra.bili.HttpClients
import okio.Path.Companion.toOkioPath
import java.io.File

/** 只由可见表情的 AsyncImage 发起请求；独立缓存避免被首页退后台的清理影响。 */
internal fun createEmoteImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(OkHttpNetworkFetcherFactory(callFactory = { HttpClients.base }))
    }
    .memoryCache { MemoryCache.Builder().maxSizeBytes(8 * 1024 * 1024).build() }
    .diskCache {
        DiskCache.Builder()
            .directory(File(context.filesDir, "emote_images").toOkioPath())
            .maxSizeBytes(128L * 1024 * 1024)
            .build()
    }
    .build()
