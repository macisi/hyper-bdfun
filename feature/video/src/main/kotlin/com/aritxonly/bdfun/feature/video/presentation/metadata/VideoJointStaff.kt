package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoStaff
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 联合投稿至少需要两名成员才展示；单人或普通投稿不占详情页空间。 */
internal fun visibleJointStaff(staff: List<VideoStaff>?): List<VideoStaff> =
    staff?.takeIf { it.size > 1 }.orEmpty()

/** 角色为空时只显示昵称，避免把分隔符留在可见文案里。 */
internal fun jointStaffLabel(member: VideoStaff): String =
    member.name + if (member.title.isNotBlank()) " · ${member.title}" else ""

@Composable
internal fun VideoJointStaff(detail: VideoDetail?, slots: VideoMetadataSlots) {
    val staff = visibleJointStaff(detail?.staff)
    if (staff.isEmpty()) return
    Spacer(Modifier.height(8.dp))
    Text(
        text = "联合投稿",
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        fontSize = 12.sp,
    )
    staff.forEach { member ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { slots.onOpenSpaceMid(member.mid) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            slots.avatar(
                member.face,
                Modifier.size(28.dp).clip(CircleShape),
            )
            Text(
                text = jointStaffLabel(member),
                color = MiuixTheme.colorScheme.onBackground,
                fontSize = 13.sp,
            )
        }
    }
}
