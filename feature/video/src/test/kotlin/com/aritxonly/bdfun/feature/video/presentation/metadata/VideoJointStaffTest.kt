package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.VideoStaff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoJointStaffTest {
    private fun member(mid: Long, name: String = "成员$mid", title: String = "手工制作") =
        VideoStaff(mid, name, "https://example.com/$mid.jpg", title)

    @Test fun missingEmptyAndSingleMemberAreHidden() {
        assertTrue(visibleJointStaff(null).isEmpty())
        assertTrue(visibleJointStaff(emptyList()).isEmpty())
        assertTrue(visibleJointStaff(listOf(member(1))).isEmpty())
    }

    @Test fun multipleMembersRemainInResponseOrder() {
        val members = listOf(member(3), member(1), member(2))
        assertEquals(members, visibleJointStaff(members))
    }

    @Test fun labelOmitsSeparatorWhenRoleIsBlank() {
        assertEquals("小猪P_ · UP主", jointStaffLabel(member(1, "小猪P_", "UP主")))
        assertEquals("某成员", jointStaffLabel(member(2, "某成员", "")))
        assertEquals("某成员", jointStaffLabel(member(3, "某成员", "   ")))
    }
}
