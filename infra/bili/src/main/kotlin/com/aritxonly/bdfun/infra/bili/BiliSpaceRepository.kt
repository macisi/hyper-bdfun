package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.SpaceRepository
import com.aritxonly.bdfun.infra.bili.mapper.mapSpaceVideos
import com.aritxonly.bdfun.core.model.user.SpaceSeason

internal class BiliSpaceRepository(private val api: BiliApiContext) : SpaceRepository {
    override suspend fun searchVideos(mid: Long, keyword: String, page: Int) = biliOutcome {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val data = api.dataRequest("/x/space/wbi/arc/search",
                mapOf("mid" to mid.toString(), "keyword" to keyword, "pn" to page.toString(),
                    "ps" to "30", "order" to "pubdate"), signed = true,
                referer = "https://space.bilibili.com/$mid")
            mapSpaceVideos(data, api::parseSpaceVideo).also(api::prefetchVideoDimensions)
        }
    }
    override suspend fun block(mid: Long) = biliOutcome { api.blockUser(mid) }
    override suspend fun profile(mid: Long) = biliOutcome { api.space(mid) }
    override suspend fun seasons(mid: Long) = biliOutcome { api.spaceSeasonsSeries(mid) }
    override suspend fun dynamics(mid: Long, offset: String) = biliOutcome { api.userFeeds(mid, offset) }
    override suspend fun likeFeed(id: String, liked: Boolean) = biliOutcome { api.likeFeed(id, liked) }
    override suspend fun reportDynamic(
        dynamicId: String, accusedMid: Long, reason: com.aritxonly.bdfun.core.domain.DynamicReportReason,
    ) = biliOutcome { api.reportDynamic(dynamicId, accusedMid, reason) }
    override suspend fun relation(mid: Long) = biliOutcome { api.relation(mid) }
    override suspend fun videos(mid: Long, page: Int, byPlay: Boolean, afterAid: Long) =
        biliOutcome { api.spaceVideos(mid, page, byPlay, afterAid) }
    override suspend fun articles(mid: Long, page: Int) = biliOutcome { api.spaceArticles(mid, page) }
    override suspend fun bangumi(mid: Long, page: Int) = biliOutcome { api.spaceBangumi(mid, page) }
    override suspend fun shop(mid: Long) = biliOutcome { api.spaceShop(mid) }
    override suspend fun collection(mid: Long, collection: SpaceSeason) = biliOutcome { api.spaceCollectionArchives(mid, collection) }
    override suspend fun follow(mid: Long, followed: Boolean) = biliOutcome { api.followUser(mid, followed) }
}
