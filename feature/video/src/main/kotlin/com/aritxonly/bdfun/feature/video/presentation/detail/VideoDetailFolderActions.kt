package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.feature.video.application.VideoInteractionStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 收藏夹面板的新建动作：详情页只建夹，全屏面板建夹后顺手收藏当前视频。 */
class VideoDetailFolderActions internal constructor(
    private val scope: CoroutineScope,
    private val interaction: VideoInteractionStateHolder,
    private val host: VideoDetailActionHost,
    private val ensureLogin: () -> Boolean,
) {
    fun create(title: String, isPublic: Boolean) {
        if (!ensureLogin()) return
        scope.launch {
            when (val result = interaction.createFolder(title, isPublic)) {
                is Outcome.Success -> host.showToast("已创建「${result.value.title}」")
                is Outcome.Failure -> host.showToast(result.error.messageOr("新建收藏夹失败"))
            }
        }
    }

    fun createAndFavorite(title: String, isPublic: Boolean) {
        if (!ensureLogin()) return
        scope.launch {
            when (val result = interaction.createFolder(title, isPublic)) {
                is Outcome.Failure -> host.showToast(result.error.messageOr("新建收藏夹失败"))
                is Outcome.Success -> {
                    val folder = result.value
                    if (folder.id in interaction.state.value.folderIds) {
                        host.showToast("已创建「${folder.title}」")
                        return@launch
                    }
                    val message = interaction.toggleFolder(folder.id)
                    val favorited = folder.id in interaction.state.value.folderIds
                    host.showToast(when {
                        message == null -> "已创建「${folder.title}」"
                        favorited -> "已创建「${folder.title}」并收藏"
                        else -> "已创建「${folder.title}」，但收藏失败"
                    })
                }
            }
        }
    }
}
