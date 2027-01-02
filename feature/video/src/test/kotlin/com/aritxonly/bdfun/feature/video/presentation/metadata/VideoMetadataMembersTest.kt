package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.VideoStaff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMetadataMembersTest {
    private fun staff(mid: Long, name: String, title: String = "") =
        VideoStaff(mid, name, "https://example.com/$mid.jpg", title)

    @Test fun ordinaryVideoShowsOnlyOwnerWithUpRole() {
        val members = videoMembers(null, 7, "UP", "face", false)
        assertEquals(listOf(VideoMemberItem(7, "UP", "face", "UP主", false)), members)
    }

    @Test fun jointSubmissionKeepsOwnerFirstAndUsesRoleFallbacks() {
        val members = videoMembers(
            staff = listOf(staff(7, "UP", "UP主"), staff(8, "参演成员", "参演"), staff(9, "其他成员")),
            ownerMid = 7,
            ownerName = "UP",
            ownerFace = "face",
            ownerFollowed = true,
            memberFollowed = mapOf(8L to true),
        )
        assertEquals(listOf(7L, 8L, 9L), members.map { it.mid })
        assertEquals(listOf("UP主", "参演", "参演"), members.map { it.role })
        assertTrue(members[0].followed)
        assertTrue(members[1].followed)
        assertFalse(members[2].followed)
    }

    @Test fun singleStaffEntryDoesNotDuplicateOwner() {
        val members = videoMembers(listOf(staff(7, "UP", "UP主")), 7, "UP", "face", false)
        assertEquals(1, members.size)
        assertEquals("UP主", members.single().role)
    }

    @Test fun onlyMultipleValidMembersCountAsJointSubmission() {
        assertFalse(hasJointSubmission(null))
        assertFalse(hasJointSubmission(emptyList()))
        assertFalse(hasJointSubmission(listOf(staff(7, "UP", "UP主"))))
        assertFalse(hasJointSubmission(listOf(staff(7, "UP", "UP主"), staff(0, "", "参演"))))
        assertTrue(hasJointSubmission(listOf(staff(7, "UP", "UP主"), staff(8, "成员", "参演"))))
    }
}
