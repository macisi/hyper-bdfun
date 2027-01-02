package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** 收藏/历史形状为原字段构造回归，未使用或伪造登录账号响应。 */
class LibraryResponseMapperTest {
    @Test fun episodeWithoutBvidKeepsIdentityAndProgress() {
        val page = mapHistoryPage(JSONObject("""{"list":[
            {"history":{"business":"pgc","epid":42,"cid":5},"progress":76,"duration":120,"title":"A","show_title":"B"},
            {"history":{"business":"archive"}}
        ]}"""))
        val episode = page.items.single()
        assertEquals("ep42", episode.bvid)
        assertEquals(42L, episode.epId)
        assertEquals(76, episode.progress)
        assertEquals("A · B", episode.title)
    }

    private fun history() = JSONObject("""{"history":{"bvid":"BV1orW46aEba","oid":117584544403664},
        "title":"title","author_name":"author","author_mid":55,"view_at":88,"progress":-1,"duration":99,
        "videos":{"view":9,"danmaku":7}}""")

    @Test fun historyKeepsStatFallbackCursorVariantsAndThirtyMappedItemThreshold() {
        val data = JSONObject().put("list", JSONArray().put(JSONObject()).put(history()))
        val page = mapHistoryPage(data)
        assertEquals(1, page.items.size)
        assertEquals(117584544403664L, page.items.single().aid)
        assertEquals(55L, page.items.single().ownerMid)
        assertEquals(9, page.items.single().play)
        assertEquals(-1, page.items.single().progress)
        assertEquals(88L, page.viewAt)
        assertFalse(page.hasMore)
        assertEquals("cursorMax=null cursorViewAt=null cursorHasMore=null", describeHistoryCursor(data))
        for (flag in listOf<Any>(true, 1)) {
            assertTrue(mapHistoryPage(JSONObject(data.toString()).put("cursor", JSONObject().put("has_more", flag))).hasMore)
        }
        assertTrue(mapHistoryPage(JSONObject(data.toString()).put("has_more", true)).hasMore)
        val many = JSONArray().apply { repeat(30) { put(history()) } }
        assertTrue(mapHistoryPage(JSONObject().put("list", many)).hasMore)
        assertNull(mapLibraryVideoStats(JSONObject()))
        assertEquals(Triple(9L, 7L, true), mapLibraryVideoStats(JSONObject("""{"data":{"stat":{"view":9,"danmaku":7},"is_charging":true}}""")))
        assertEquals(Triple(9L, 7L, false), mapLibraryVideoStats(JSONObject("""{"data":{"stat":{"view":9,"danmaku":7}}}""")))
    }

    @Test fun historyUsesTopLevelKidSeparatelyFromOid() {
        val entry = mapHistoryPage(JSONObject("""{"list":[{"kid":123,"history":{"bvid":"BV1","oid":456,"business":"pgc","epid":789}}]}""")).items.single()
        assertEquals(123L, entry.historyKid)
        assertEquals(456L, entry.aid)
        assertEquals(789L, entry.epId)
    }

    @Test fun historyKeepsWatchedCidFromTheNestedArchiveRecord() {
        // 取自历史游标接口的 archive 响应示例，只保留续播相关字段。
        val data = JSONObject("""{"list":[{"history":{"oid":883617049,"bvid":"BV1sK4y147ob",
            "page":1,"cid":205017957,"business":"archive"},"progress":13,"duration":91}]}""")
        val entry = mapHistoryPage(data).items.single()
        assertEquals(205017957L, entry.cid)
        assertEquals(13, entry.progress)
        assertEquals(0L, mapHistoryPage(JSONObject().put("list", JSONArray().put(history()))).items.single().cid)
    }

    @Test fun historyMapsLiveAndArticleItemsWithCoversFallbackAndMetadata() {
        val page = mapHistoryPage(JSONObject("""{"list":[
            {"kid":888,"history":{"oid":888,"business":"live"},"title":"直播间","author_name":"主播",
             "author_mid":12,"cover":"https://i0.hdslb.com/live.jpg","badge":"直播中","live_status":1},
            {"kid":999,"history":{"oid":999,"business":"article"},"title":"专栏标题","author_name":"作者",
             "cover":"","covers":["https://i0.hdslb.com/a.jpg"],"uri":"https://www.bilibili.com/read/cv999"},
            {"kid":1000,"history":{"oid":1000,"business":"opus"},"title":"空封面","covers":[null]}
        ]}"""))
        assertEquals(3, page.items.size)
        val live = page.items[0]
        assertEquals("live:888", live.bvid)
        assertEquals(888L, live.aid)
        assertEquals(12L, live.ownerMid)
        assertEquals(1, live.liveStatus)
        assertEquals("直播中", live.badge)
        assertFalse(live.isVideoPlayable)
        assertFalse(live.isArchiveVideo)
        val article = page.items[1]
        assertEquals("article:999", article.bvid)
        assertTrue(article.cover.contains("a.jpg"))
        assertEquals("https://www.bilibili.com/read/cv999", article.uri)
        assertFalse(article.isVideoPlayable)
        assertFalse(article.isArchiveVideo)
        assertEquals("", page.items[2].cover)
    }

    @Test fun collectionIdsKeepNumericValuesAndObjectFallbackWithoutAddingStringSupport() {
        val ids = JSONArray("""[-1,0,7,7,"8",{"id":9},{"id":0,"media_id":10},{"id":-2}]""")
        assertEquals(setOf(-1L, 0L, 7L, 9L, 10L), mapFavoriteFolderIds(JSONObject().put("data", ids)))
        assertEquals(setOf(5L), mapFavoriteFolderIds(JSONObject("""{"data":{"list":[{"media_id":5}]}}""")))
        assertEquals(
            setOf(11L),
            mapFavoriteFolderIds(
                JSONObject("""{"data":{"list":[{"id":11,"fav_state":1},{"id":12,"fav_state":0}]}}"""),
            ),
        )
        val folder = mapFavoriteFolders(JSONObject("""{"list":[{"id":9,"title":"收藏夹","media_count":3}]}""")).single()
        assertEquals(9L, folder.id)
        assertEquals("收藏夹", folder.title)
        assertEquals(3, folder.count)
    }

    @Test fun createdFolderMapsAddFolderResponseAndFallsBackToMediaId() {
        // /x/v3/fav/folder/add 的 data 形状与 created/list-all 的列表项一致。
        val data = JSONObject("""{"id":23456789,"fid":23456789,"mid":123456,"attr":1,
            "title":"稍后再看","fav_state":0,"media_count":0,"cover":""}""")
        val folder = mapCreatedFavoriteFolder(data)
        assertEquals(23456789L, folder.id)
        assertEquals("稍后再看", folder.title)
        assertEquals(0, folder.count)
        val fallback = mapCreatedFavoriteFolder(JSONObject("""{"media_id":42,"title":"目标","media_count":2}"""))
        assertEquals(42L, fallback.id)
        assertEquals(2, fallback.count)
    }

    @Test fun favoriteFoldersMapIntroAndPrivacyAttrBits() {
        val folders = mapFavoriteFolders(JSONObject("""{"list":[
            {"id":1,"title":"默认","media_count":3,"attr":0},
            {"id":2,"title":"自建","media_count":4,"attr":22,"intro":"简介",
             "cover":"http://i0.hdslb.com/bfs/archive/raw.jpg"}]}"""))
        assertEquals(2, folders.size)
        assertTrue(folders[0].isDefault)
        assertEquals(true, folders[0].isPublic)
        assertEquals("", folders[0].intro)
        assertFalse(folders[1].isDefault)
        assertEquals(true, folders[1].isPublic)
        assertEquals(22, folders[1].attr)
        assertEquals("简介", folders[1].intro)
        assertEquals("http://i0.hdslb.com/bfs/archive/raw.jpg", folders[1].sourceCover)
        val privateFolder = mapCreatedFavoriteFolder(JSONObject(
            """{"media_id":5,"title":"私密","attr":23,"intro":"仅自己可见"}""",
        ))
        assertEquals(false, privateFolder.isPublic)
        assertFalse(privateFolder.isDefault)
        assertEquals("仅自己可见", privateFolder.intro)
        val legacy = mapFavoriteFolders(JSONObject("""{"list":[{"id":6,"title":"旧响应"}]}""")).single()
        assertNull(legacy.attr)
        assertNull(legacy.isPublic)
        assertFalse(legacy.isDefault)
    }

    @Test fun watchLaterAndFavoriteVideosRetainDistinctFieldsAndRawPageSizeFallback() {
        val later = mapWatchLater(JSONObject("""{"list":[{}, {"bvid":"BV1orW46aEba","aid":4,
            "owner":{"mid":77,"name":"owner"},"add_at":8,"progress":5,"stat":{"view":7}}]}""")).single()
        assertEquals("owner", later.author)
        assertEquals(77L, later.ownerMid)
        assertEquals(8L, later.viewedAt)
        assertEquals(7, later.play)
        val valid = JSONObject("""{"bvid":"BV1orW46aEba","id":117584544403664,"upper":{"mid":9,"name":"UP"},
            "cnt_info":{"play":11,"danmaku":12},"pubtime":99,
            "ugc":{"first_cid":3,"dimension":{"width":1080,"height":1920,"rotate":0}}}""")
        val mapped = mapFavoriteVideos(JSONObject().put("medias", JSONArray().put(valid)))
        assertEquals(117584544403664L, mapped.first.single().aid)
        assertEquals(11L, mapped.first.single().play)
        assertEquals(99L, mapped.first.single().pubdate)
        assertEquals(1080, mapped.first.single().videoWidth)
        assertEquals(1920, mapped.first.single().videoHeight)
        assertFalse(mapped.second)
        val raw = JSONObject().put("medias", JSONArray().apply { repeat(20) { put(JSONObject()) } })
        assertTrue(mapFavoriteVideos(raw).first.isEmpty())
        assertTrue(mapFavoriteVideos(raw).second)
        assertFalse(mapFavoriteVideos(raw.put("has_more", false)).second)
    }

    @Test fun relationMappingKeepsRawPaginationAndEventTimeLoginReads() {
        val raw = JSONArray().put(JSONObject().put("mid", 0))
        repeat(19) { raw.put(JSONObject().put("mid", 9)) }
        val data = JSONObject().put("list", raw).put("total", 0)
        assertEquals(listOf(9L), mapRelationTargetIds(data))
        var reads = 0
        val result = mapRelationPage(data, JSONObject("""{"9":{"attribute":6}}"""), { ++reads == 1 }, 1)
        assertEquals(19, result.items.size)
        assertEquals(19, reads)
        assertEquals(6, result.items.first().attribute)
        assertEquals(0, result.items.last().attribute)
        assertEquals(2, result.nextPage)
        assertNull(mapRelationPage(data, null, { true }, 1).items.first().attribute)
        // 批量关系接口只为有关系的 mid 返回条目：成功响应里缺失的 id 就是未关注，不再是未知。
        val single = JSONObject().put("list", JSONArray().put(JSONObject().put("mid", 7)))
        assertEquals(0, mapRelationPage(single, JSONObject(), { true }, 1).items.single().attribute)
        assertEquals(20, mapFollowings(data).size)
        assertEquals(0, mapRelationAttribute(JSONObject()))
        assertEquals(4L to 5L, mapRelationStat(JSONObject("""{"following":4,"follower":5}""")))
    }
}
