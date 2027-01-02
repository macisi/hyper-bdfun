package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BgmMapperTest {
    @Test
    fun mapsMultipleBgmListAndUsesSquareCoverWithoutNullStrings() {
        val data = JSONObject(
            """
            {
              "list": [
                {
                  "music_id": "MA421284382091773576",
                  "music_title": "热き决闘者たち",
                  "actor": null,
                  "cover_url": "http://i0.hdslb.com/bfs/station_src/music_metadata/280e.jpg"
                },
                {
                  "music_id": null,
                  "music_title": "跳过空ID"
                }
              ]
            }
            """.trimIndent(),
        )
        val list = mapBgmTrackList(data)
        assertEquals(1, list.size)
        assertEquals("MA421284382091773576", list[0].musicId)
        assertEquals("热き决闘者たち", list[0].title)
        assertEquals("", list[0].artist)
        assertTrue(list[0].coverUrl.startsWith("https://"))
        assertTrue(list[0].coverUrl.contains("240w_240h_1c.webp"))
    }

    @Test
    fun mapsBgmDetailHandlingNullsMultipleArtistsAndMvAidFallback() {
        val data = JSONObject(
            """
            {
              "music_title": "热き决闘者たち",
              "origin_artist": null,
              "origin_artist_list": null,
              "artists_list": [
                { "name": "歌手A" },
                { "name": "歌手B" },
                { "name": "歌手A" }
              ],
              "album": null,
              "mv_cover": null,
              "cover_url": "http://i0.hdslb.com/bfs/station_src/music_metadata/280e.jpg",
              "bg_color": null,
              "wish_count": 996,
              "listen_pv": 981449912,
              "music_hot": 1642463,
              "music_relation": 1325,
              "music_publish": null,
              "music_rank": null,
              "recreation_rank": "第3名",
              "flow_attr": { "no_comment": true, "no_share": false },
              "mv_bvid": null,
              "mv_aid": 170001,
              "music_comment": { "state": 1, "nums": 58, "oid": 16013, "page_type": 47 },
              "hot_song_heat": {
                "last_heat": 1642463,
                "song_heat": [
                  { "date": 1798732800, "heat": 1642463 },
                  { "date": 1798646400, "heat": 1547312 }
                ]
              }
            }
            """.trimIndent(),
        )
        val detail = mapBgmDetail("MA421284382091773576", data)
        assertEquals("歌手A / 歌手B", detail.artist)
        assertEquals("", detail.album)
        assertEquals("", detail.bgColorHex)
        assertEquals("", detail.publishDate)
        assertEquals("", detail.musicRank)
        assertEquals("第3名", detail.recreationRank)
        assertFalse(detail.flowAttr.allowComment)
        assertTrue(detail.flowAttr.allowShare)
        assertEquals("BV17x411w7KC", detail.mvBvid)
        assertTrue(detail.comment.enabled)
        assertEquals(58L, detail.comment.count)
        assertEquals(16013L, detail.comment.oid)
        assertEquals(47, detail.comment.type)
        assertEquals(2, detail.heatTrend.size)
        assertEquals(1798646400L, detail.heatTrend[0].dateSeconds)
        assertTrue(detail.coverUrl.startsWith("https://"))
        assertTrue(detail.coverUrl.contains("360w_360h_1c.webp"))
    }

    @Test
    fun mapsRecommendVideosWithNullLabelFallbackAndAidToBvid() {
        val data = JSONObject(
            """
            {
              "list": [
                {
                  "aid": 170001,
                  "bvid": null,
                  "cid": 1149719880,
                  "cover": "http://i0.hdslb.com/bfs/archive/ea3d.jpg",
                  "title": "热烈的决斗者",
                  "mid": 37880130,
                  "up_nick_name": "玩音乐的EZ",
                  "play": 735492,
                  "danmu": 1063,
                  "duration": 109,
                  "label": null,
                  "label_list": [ { "name": "人气飙升" } ],
                  "cover_mark": { "name": "精选" }
                }
              ]
            }
            """.trimIndent(),
        )
        val videos = mapBgmRecommendVideos(data)
        assertEquals(1, videos.size)
        assertEquals("BV17x411w7KC", videos[0].bvid)
        assertEquals("人气飙升", videos[0].badgeLabel)
        assertEquals("精选", videos[0].coverMark)
        assertTrue(videos[0].cover.startsWith("https://"))
    }
}
