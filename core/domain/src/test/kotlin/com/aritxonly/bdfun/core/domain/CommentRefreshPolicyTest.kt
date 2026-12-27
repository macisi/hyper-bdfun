package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentRefreshPolicyTest {
    @Test fun refreshWaitsForPlayerAndAnimation() {
        assertFalse(canRefreshVideoComments(false, -1f, 200f, 200f))
        assertFalse(canRefreshVideoComments(false, 0f, 199f, 200f))
        assertTrue(canRefreshVideoComments(false, 0f, 200f, 200f))
        assertTrue(canRefreshVideoComments(true, -1f, 100f, 200f))
    }
}
