package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoChapterMapperTest {
    @Test fun mapsChapterSecondsAndRejectsInvalidPoints() {
        val data = JSONObject("""{"view_points":[{"type":2,"from":0,"to":12,"content":"开场","imgUrl":"//example.com/a.jpg"},{"type":2,"from":12,"to":12,"content":"无效"}]}""")
        val chapter = mapVideoChapters(data).single()
        assertEquals("开场", chapter.title)
        assertEquals  (0L, chapter.startMs)
        assertEquals(12000L, chapter.endMs)
        assertEquals("https://example.com/a.jpg", chapter.imageUrl)
        assertEquals(emptyList<Any>(), mapVideoChapters(JSONObject("""{"view_points":[{"type":1,"from":0,"to":1,"content":"非章节"}]}""")))
    }

    @Test fun upgradesHttpAndRejectsBlankOrUnsupportedChapterImageUrls() {
        assertEquals(
            "https://i0.hdslb.com/bfs/vchapter/44762206176_0.jpg",
            normalizeChapterImageUrl("http://i0.hdslb.com/bfs/vchapter/44762206176_0.jpg"),
        )
        assertEquals(
            "https://i0.hdslb.com/bfs/vchapter/44762206176_0.jpg",
            normalizeChapterImageUrl("HTTP://i0.hdslb.com/bfs/vchapter/44762206176_0.jpg"),
        )
        assertEquals(
            "https://i0.hdslb.com/bfs/vchapter/44762206176_0.jpg",
            normalizeChapterImageUrl("  https://i0.hdslb.com/bfs/vchapter/44762206176_0.jpg "),
        )
        assertNull(normalizeChapterImageUrl("   "))
        assertNull(normalizeChapterImageUrl("ftp://example.com/a.jpg"))
    }
}
