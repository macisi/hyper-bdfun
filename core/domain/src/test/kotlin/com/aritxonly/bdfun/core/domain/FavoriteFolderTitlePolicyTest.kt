package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FavoriteFolderTitlePolicyTest {
    @Test fun trimsWhitespaceBeforeCounting() {
        assertEquals("收藏夹", FavoriteFolderTitlePolicy.normalize("  收藏夹 \n"))
        assertNull(FavoriteFolderTitlePolicy.validate("  收藏夹  "))
        assertEquals("夹".repeat(20), FavoriteFolderTitlePolicy.normalize(" ".repeat(4) + "夹".repeat(20)))
    }

    @Test fun rejectsBlankAndOverlongTitles() {
        assertEquals(FavoriteFolderTitleError.Empty, FavoriteFolderTitlePolicy.validate(""))
        assertEquals(FavoriteFolderTitleError.Empty, FavoriteFolderTitlePolicy.validate("   "))
        assertEquals(FavoriteFolderTitleError.TooLong, FavoriteFolderTitlePolicy.validate("夹".repeat(21)))
        assertNull(FavoriteFolderTitlePolicy.validate("夹".repeat(20)))
    }
}
