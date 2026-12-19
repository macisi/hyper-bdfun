package com.aritxonly.bdfun.di

import android.content.Context
import android.os.SystemClock
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.core.application.rollout.RemoteSettingsController
import com.aritxonly.bdfun.data.BiliApi
import com.aritxonly.bdfun.data.SettingsStore
import com.aritxonly.bdfun.infra.bili.rollout.RepositorySettingsSource
import com.aritxonly.bdfun.infra.storage.rollout.AndroidRemoteSettingsStore
import com.aritxonly.bdfun.infra.storage.rollout.JsonRemoteSettingsCodec

internal fun createAppContainer(context: Context): AppContainer {
    val app = context.applicationContext
    val remoteSettings = createRemoteSettings(app)
    return AppContainer(BiliApi(app), SettingsStore(app, remoteSettings.exposure), app, remoteSettings)
}

private fun createRemoteSettings(context: Context): RemoteSettingsController {
    val codec = JsonRemoteSettingsCodec()
    return RemoteSettingsController(
        RepositorySettingsSource(BuildConfig.REMOTE_SETTINGS_GITHUB_URL, BuildConfig.REMOTE_SETTINGS_GITEE_URL, codec),
        AndroidRemoteSettingsStore(context), codec, BuildConfig.VERSION_CODE,
        System::currentTimeMillis, SystemClock::elapsedRealtime,
    )
}
