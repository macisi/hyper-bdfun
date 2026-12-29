package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteFolderPolicyTest {
    private fun folder(id: Long, attr: Int? = null) =
        FavoriteFolder(id, "收藏夹$id", 0, "", attr = attr)

    @Test fun emptyFolderListReturnsMinusOne() {
        assertEquals(-1, resolveDefaultFavoriteFolderIndex(emptyList()))
    }

    @Test fun explicitDefaultAtNonZeroPositionIsPreferred() {
        // attr=22 带 bit1，表示自建收藏夹；attr=0 才是默认收藏夹
        val folders = listOf(folder(1, attr = 22), folder(2, attr = 0))
        assertEquals(1, resolveDefaultFavoriteFolderIndex(folders))
    }

    @Test fun missingAttrFallsBackToFirstFolder() {
        val folders = listOf(folder(1), folder(2), folder(3))
        assertEquals(0, resolveDefaultFavoriteFolderIndex(folders))
    }

    @Test fun introNormalizeTrimsAndTruncatesTo200Chars() {
        assertEquals("收藏夹简介", FavoriteFolderIntroPolicy.normalize("  收藏夹简介 \n"))
        val long = "夹".repeat(205)
        val normalized = FavoriteFolderIntroPolicy.normalize(long)
        assertEquals(200, normalized.length)
        assertEquals("夹".repeat(200), normalized)
        assertEquals(200, FavoriteFolderIntroPolicy.normalize(" ".repeat(4) + "夹".repeat(205)).length)
    }
}
