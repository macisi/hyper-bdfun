package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.library.CollectedFavoriteKind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCollectedMapperTest {
    @Test fun mapsCollectedFoldersAndUgcSeasonsWithPagination() {
        val data = JSONObject(
            """
            {
              "count": 2,
              "has_more": true,
              "list": [
                {
                  "id": 9001,
                  "fid": 90,
                  "title": "看见中国系列",
                  "cover": "//i0.hdslb.com/bfs/archive/season.jpg",
                  "intro": "系列简介",
                  "media_count": 22,
                  "type": 21,
                  "upper": { "mid": 123, "name": "世茹很如意", "face": "//i0.hdslb.com/bfs/face/u.jpg" }
                },
                {
                  "id": 9002,
                  "fid": 91,
                  "title": "别人的精选",
                  "cover": "https://i0.hdslb.com/bfs/archive/folder.jpg",
                  "intro": "",
                  "media_count": 8,
                  "type": 11,
                  "upper": { "mid": 456, "name": "UP主", "face": "" }
                }
              ]
            }
            """.trimIndent(),
        )
        val page = mapCollectedFavoritesPage(data)
        assertTrue(page.hasMore)
        assertEquals(2, page.total)
        assertEquals(CollectedFavoriteKind.UgcSeason, page.items[0].kind)
        assertEquals("世茹很如意", page.items[0].upperName)
        assertEquals(22, page.items[0].count)
        assertEquals(CollectedFavoriteKind.CollectedFolder, page.items[1].kind)
    }

    @Test fun mapsSeasonFavoriteVideosAndHasMore() {
        val data = JSONObject(
            """
            {
              "info": { "media_count": 22 },
              "medias": [
                {
                  "id": 1001,
                  "bvid": "BV1xx411c7mD",
                  "title": "第1集",
                  "cover": "//i0.hdslb.com/bfs/archive/v1.jpg",
                  "duration": 120,
                  "upper": { "mid": 123, "name": "世茹很如意" },
                  "cnt_info": { "play": 1234, "danmaku": 56 }
                }
              ]
            }
            """.trimIndent(),
        )
        val (videos, hasMore) = mapSeasonFavoriteVideos(data, page = 1, pageSize = 20)
        assertEquals(1, videos.size)
        assertEquals("BV1xx411c7mD", videos[0].bvid)
        assertTrue(hasMore)
        val (_, hasMoreLast) = mapSeasonFavoriteVideos(data, page = 2, pageSize = 20)
        assertFalse(hasMoreLast)
    }
}
