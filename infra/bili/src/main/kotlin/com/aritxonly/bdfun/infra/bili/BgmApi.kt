package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.core.model.music.BgmTrackSummary
import com.aritxonly.bdfun.infra.bili.mapper.mapBgmDetail
import com.aritxonly.bdfun.infra.bili.mapper.mapBgmRecommendVideos
import com.aritxonly.bdfun.infra.bili.mapper.mapBgmTrackList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 查询视频内识别出的多首 BGM 列表（`发现音乐 (N)`）。 */
internal suspend fun BiliApiContext.bgmMultipleList(aid: Long, cid: Long): List<BgmTrackSummary> =
    withContext(Dispatchers.IO) {
        if (aid <= 0L || cid <= 0L) return@withContext emptyList()
        val data = dataRequest(
            "/x/copyright-music-publicity/bgm/multiple/music",
            mapOf("aid" to aid.toString(), "cid" to cid.toString()),
        )
        mapBgmTrackList(data)
    }

/** 查询单首 BGM 的详细信息、封面底色、互动统计与近 30 日热度趋势。 */
internal suspend fun BiliApiContext.bgmDetail(musicId: String): BgmDetail =
    withContext(Dispatchers.IO) {
        val id = musicId.trim()
        if (id.isEmpty()) return@withContext BgmDetail(musicId = "", title = "")
        val data = dataRequest(
            "/x/copyright-music-publicity/bgm/detail",
            mapOf("music_id" to id),
        )
        mapBgmDetail(id, data)
    }

/** 查询使用同一首 BGM 的推荐视频列表；该接口传 pn/ps 会返回空，保持裸参数调用。 */
internal suspend fun BiliApiContext.bgmRecommendVideos(musicId: String): List<BgmRecommendVideo> =
    withContext(Dispatchers.IO) {
        val id = musicId.trim()
        if (id.isEmpty()) return@withContext emptyList()
        val data = dataRequest(
            "/x/copyright-music-publicity/bgm/recommend_list",
            mapOf("music_id" to id),
        )
        mapBgmRecommendVideos(data)
    }

/** 切换音乐「想听/喜欢」状态：`state=1` 添加，`state=2` 取消（需登录 + CSRF）。 */
internal suspend fun BiliApiContext.bgmSetWishListen(musicId: String, wish: Boolean): Boolean =
    withContext(Dispatchers.IO) {
        val id = musicId.trim()
        if (id.isEmpty()) throw BiliException(-400, "缺少音乐 ID")
        if (csrf.isBlank()) throw BiliException(-101, "请先登录")
        postRequest(
            "/x/copyright-music-publicity/bgm/wish/update",
            mapOf(
                "music_id" to id,
                "state" to if (wish) "1" else "2",
                "csrf" to csrf,
            ),
        )
        true
    }
