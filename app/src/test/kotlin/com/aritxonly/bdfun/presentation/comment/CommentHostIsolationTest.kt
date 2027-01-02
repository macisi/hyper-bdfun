package com.aritxonly.bdfun.presentation.comment

import com.aritxonly.bdfun.ui.shouldForwardReplyToHost
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentHostIsolationTest {
    @Test
    fun forwardsReplyToHostOnlyWhenSessionActiveAndBindingEnabled() {
        assertTrue(shouldForwardReplyToHost(sessionActive = true, bindHostComposer = true))
        assertFalse(shouldForwardReplyToHost(sessionActive = true, bindHostComposer = false))
        assertFalse(shouldForwardReplyToHost(sessionActive = false, bindHostComposer = true))
        assertFalse(shouldForwardReplyToHost(sessionActive = false, bindHostComposer = false))
    }
}
