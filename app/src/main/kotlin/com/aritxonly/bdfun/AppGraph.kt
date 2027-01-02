package com.aritxonly.bdfun

import android.content.Context
import com.aritxonly.bdfun.core.domain.resolvedAppIcon
import com.aritxonly.bdfun.data.SettingsStore
import com.aritxonly.bdfun.data.UserProfile
import com.aritxonly.bdfun.data.VideoItem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 进程级单例：多 Activity 共用同一套 api / settings / 登录态 / 待打开的视频。
 */
object AppGraph {
    private var container: com.aritxonly.bdfun.di.AppContainer? = null

    internal val themePalette get() = container?.themePalette

    internal val liveReads get() = checkNotNull(container) { "AppGraph 尚未初始化" }.liveReads
    internal fun liveDanmakuConnection(scope: kotlinx.coroutines.CoroutineScope) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.liveDanmakuConnection(scope)
    internal fun createLivePlayback(context: android.content.Context) = checkNotNull(container).createLivePlayback(context)
    internal fun liveRoomState(id: Long, scope: kotlinx.coroutines.CoroutineScope,
        connection: com.aritxonly.bdfun.core.domain.LiveDanmakuConnection, playback: com.aritxonly.bdfun.core.domain.LivePlayback) =
        checkNotNull(container).liveRoomState(id, scope, connection, playback)
    val settings: SettingsStore get() = checkNotNull(container) { "AppGraph 尚未初始化" }.settings
    internal fun cachedVideoDimension(bvid: String) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.cachedVideoDimension(bvid)
    internal suspend fun completeWebLogin(header: String) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.completeWebLogin(header)
    internal val dynamicBadgeRepository get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.dynamicBadgeRepository
    internal val liveDiscoverRepository get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.liveDiscoverRepository
    internal val libraryRepository get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.libraryRepository
    internal val spaceRepository get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.spaceRepository
    internal val relationRepository get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.relationRepository
    internal val collectionDependencies get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.collectionDependencies
    internal val searchRepository get() =
        checkNotNull(container) { "AppGraph 尚未初始化" }.searchRepository
    val sentHistory: com.aritxonly.bdfun.core.domain.SentHistoryRepository
        get() = checkNotNull(container?.sentHistory) { "AppGraph 尚未使用 Context 初始化" }

    val dynamicFeedState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.dynamicFeedState
    internal fun dynamicFeedStateFor(type: String) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.dynamicFeedStateFor(type)
    internal val bangumiRankState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.bangumiRankState
    internal fun bangumiRankBoardState(
        rankId: Long,
        oid: String,
        title: String,
        channel: com.aritxonly.bdfun.core.model.pgc.PgcRankChannel = com.aritxonly.bdfun.core.model.pgc.PgcRankChannel.None,
    ) = checkNotNull(container) { "AppGraph 尚未初始化" }.bangumiRankBoardState(rankId, oid, title, channel)
    internal fun onboardingStateHolder(scope: kotlinx.coroutines.CoroutineScope, step: Int) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.onboardingStateHolder(scope, step)
    internal fun inlineVideoStateHolder(bvid: String, quality: Int) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.inlineVideoStateHolder(bvid, quality)
    internal fun inlinePlayback(context: Context, bvid: String, muted: Boolean) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.createInlinePlayback(context, bvid, muted)
    internal fun dynamicDetailStateHolder(initial: com.aritxonly.bdfun.data.FeedItem) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.dynamicDetailStateHolder(initial)
    internal fun topicStateHolder(topicId: Long, initialName: String) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.topicStateHolder(topicId, initialName)
    internal fun friendShareSender() = checkNotNull(container).friendShareSender()
    internal fun privateChatStateHolder(session: com.aritxonly.bdfun.data.MessageSession) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.privateChatStateHolder(session)
    internal fun searchStateHolder() = checkNotNull(container) { "AppGraph 尚未初始化" }.searchStateHolder()
    internal fun messageSessionsStateHolder(pageType: Int = 1) = checkNotNull(container) { "AppGraph 尚未初始化" }.messageSessionsStateHolder(pageType)
    internal fun messageBadgeStateHolder(owner: Long?) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.messageBadgeStateHolder(owner)
    internal fun messageToolsStateHolder(tool: com.aritxonly.bdfun.feature.message.application.MessageTool) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.messageToolsStateHolder(tool)
    internal fun messageFeedStateHolder(kind: com.aritxonly.bdfun.feature.message.application.MessageFeedKind) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.messageFeedStateHolder(kind)
    internal fun settingsCdnStateHolder() = checkNotNull(container) { "AppGraph 尚未初始化" }.settingsCdnStateHolder()
    internal val mineLayout get() = checkNotNull(container) { "AppGraph 尚未初始化" }.mineLayout
    internal val mineDependencies get() = checkNotNull(container) { "AppGraph 尚未初始化" }.mineDependencies
    internal val libraryDependencies get() = checkNotNull(container) { "AppGraph 尚未初始化" }.libraryDependencies
    internal fun pgcFollowStateHolder(initialType: com.aritxonly.bdfun.core.model.pgc.PgcFollowType) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.pgcFollowStateHolder(initialType)
    internal fun spacePageResources(mid: Long) = checkNotNull(container) { "AppGraph 尚未初始化" }.spacePageResources(mid)
    internal val networkSource get() = checkNotNull(container) { "AppGraph 尚未初始化" }.networkBandwidthSource
    internal suspend fun refreshAutomaticCdn() = checkNotNull(container) { "AppGraph 尚未初始化" }.automaticCdn.refreshSelection()
    internal fun relationFeedStateHolder(mid: Long, fans: Boolean, frequent: Boolean) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.relationFeedStateHolder(mid, fans, frequent)
    internal val videoCache get() = checkNotNull(container?.videoCache) { "AppGraph 尚未使用 Context 初始化" }
    internal val loginStatus get() = checkNotNull(container) { "AppGraph 尚未初始化" }.loginStatus
    internal fun incomingVideoLinks() = com.aritxonly.bdfun.core.application.IncomingVideoLinkStateHolder(
        checkNotNull(container) { "AppGraph 尚未初始化" }.videoLinkResolver)
    internal fun createQrLogin() = checkNotNull(container) { "AppGraph 尚未初始化" }.createQrLogin()
    internal val richTextDependencies get() = checkNotNull(container) { "AppGraph 尚未初始化" }.richTextDependencies
    internal val mediaControls get() = checkNotNull(container) { "AppGraph 尚未初始化" }.mediaControls
    internal val playbackNotifications get() = checkNotNull(container) { "AppGraph 尚未初始化" }.playbackNotifications
    internal val videoRepository get() = checkNotNull(container) { "AppGraph 尚未初始化" }.videoRepository
    internal fun liveDanmakuRules() = checkNotNull(container) { "AppGraph 尚未初始化" }.liveDanmakuRules()
    internal val videoActions get() = checkNotNull(container) { "AppGraph 尚未初始化" }.videoActionsRepository
    internal val recommendationActions
        get() = checkNotNull(container) { "AppGraph 尚未初始化" }.recommendationActions
    internal suspend fun blockUser(mid: Long) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.commentContentRepository.block(mid)
    internal val discDependencies get() = checkNotNull(container) { "AppGraph 尚未初始化" }.discDependencies
    internal val backgroundPlayback get() = checkNotNull(container) { "AppGraph 尚未初始化" }.backgroundPlayback
    internal val listenMusic get() = checkNotNull(container) { "AppGraph 尚未初始化" }.listenMusic
    internal val pictureInPicturePages get() = checkNotNull(container) { "AppGraph 尚未初始化" }.pictureInPicturePages
    internal val playbackPauses get() = checkNotNull(container) { "AppGraph 尚未初始化" }.playbackPauses
    internal fun videoPageState(scope: kotlinx.coroutines.CoroutineScope) =
        checkNotNull(container) { "AppGraph 尚未初始化" }.let {
            com.aritxonly.bdfun.ui.VideoPagePresentationState(scope, it.playbackPauses,
                it.videoReadCache.scope(), it.automaticVideoQuality, it.settings, it.videoPageDependencies)
        }
    val homeFeedState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.homeFeedState
    val homeFirstScreenReady get() = checkNotNull(container) { "AppGraph 尚未初始化" }.homeFirstScreenReady
    internal val livePageState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.livePageState
    internal val bangumiPageState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.bangumiPageState
    internal val popularPageState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.popularPageState
    internal val cinemaPageState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.cinemaPageState
    internal val cinemaRankState get() = checkNotNull(container) { "AppGraph 尚未初始化" }.cinemaRankState

    /** 登录态：MainActivity 与 LoginActivity 共享，登录成功直接写这里。 */
    internal val mainTabRequests get() = checkNotNull(container) { "AppGraph 尚未初始化" }.mainTabRequests
    val session get() = checkNotNull(container) { "AppGraph 尚未初始化" }.session
    internal suspend fun refreshSession() = checkNotNull(container) { "AppGraph 尚未初始化" }.sessionController.refresh()
    internal fun refreshRemoteSettings() { container?.refreshRemoteSettings() }
    internal fun logout() = checkNotNull(container) { "AppGraph 尚未初始化" }.sessionController.logout()
    internal fun currentAppIconVariantOrNull(): com.aritxonly.bdfun.core.domain.AppIconVariant? =
        container?.settings?.resolvedAppIcon

    internal fun isPlaybackBlockingIconSync(): Boolean =
        container?.playbackSessionState?.value?.let(::isPlaybackBlockingIconSync) == true

    internal fun observePlaybackBlockingIconSync(onBusyChanged: (Boolean) -> Unit): Boolean {
        val current = container ?: return false
        current.appScope.launch {
            current.playbackSessionState
                .map(::isPlaybackBlockingIconSync)
                .distinctUntilChanged()
                .drop(1)
                .collect(onBusyChanged)
        }
        return true
    }

    @Synchronized
    fun ensure(context: Context) {
        com.aritxonly.bdfun.di.installAppImageLoader(context)
        if (container == null) container = com.aritxonly.bdfun.di.createAppContainer(context)
    }
}
