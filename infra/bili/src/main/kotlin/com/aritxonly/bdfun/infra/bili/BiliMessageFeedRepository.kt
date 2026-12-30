package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.MessageFeedRepository
import com.aritxonly.bdfun.core.model.message.MessageCursor

internal class BiliMessageFeedRepository(private val api: BiliApiContext) : MessageFeedRepository {
    override suspend fun page(type: Int, cursor: MessageCursor?) = biliOutcome { api.messagesPage(type, cursor) }
    override suspend fun followers(page: Int) = biliOutcome { api.newFollowers(page) }
    override suspend fun follow(mid: Long, follow: Boolean) = biliOutcome { api.followUser(mid, follow) }
    override suspend fun dynamic(id: String) = biliOutcome { api.dynamicDetail(id) }
    override suspend fun dynamicByAlbum(albumId: String) = biliOutcome { api.dynamicDetailByAlbum(albumId) }
    override suspend fun delete(type: Int?, id: String) = biliOutcome {
        if (type == null) api.deleteSystemMessage(id) else api.deleteFeedMessage(type, id)
        Unit
    }
    override suspend fun notice(id: String, enabled: Boolean) = biliOutcome { api.setLikeNotice(id, enabled); Unit }
}
