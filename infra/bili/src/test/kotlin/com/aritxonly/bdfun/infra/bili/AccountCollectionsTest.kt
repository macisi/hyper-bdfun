package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.mapper.mapFavoriteFolders
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountCollectionsTest {
    @Test fun onlyCustomFavoriteFoldersCanBeRemoved() {
        val data = JSONObject("{list:[{id:1,attr:0},{id:2,attr:1},{id:3,attr:2},{id:4,attr:3},{id:5}]}")
        val folders = mapFavoriteFolders(data)
        assertEquals(listOf(3L, 4L), folders.filter { it.canDelete }.map { it.id })
    }

    @Test fun groupingPreservesSpecialAndOmitsDefault() {
        val settings = followSettings(JSONObject("""{"tag":[-10,0,7,7],"special":1}"""))
        assertTrue(settings.special)
        assertEquals(setOf(-10L, 7L), settings.groupIds)
        assertEquals("-10,9", groupIdsField(settings.groupIds - 7L + 9L))
    }

    @Test fun clearingAllGroupsUsesDefault() {
        assertEquals("0", groupIdsField(followSettings(JSONObject("""{"tag":null}""")).groupIds))
        assertEquals("0", groupIdsField(setOf(0L)))
    }
}
