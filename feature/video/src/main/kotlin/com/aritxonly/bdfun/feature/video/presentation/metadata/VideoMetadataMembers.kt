package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoStaff
import com.aritxonly.bdfun.design.FollowChip
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.feature.video.application.VideoInteractionState
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.chrome.TeakListDivider
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.TeakUiStyle
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

private object HorizontalOverscrollConsumer : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.x == 0f) Offset.Zero else Offset(available.x, 0f)
}

internal data class VideoMemberItem(
    val mid: Long,
    val name: String,
    val face: String,
    val role: String,
    val followed: Boolean,
    val mutual: Boolean = false,
)

/** 至少两名有效成员才视为联合投稿；普通投稿继续沿用原有作者行。 */
internal fun hasJointSubmission(staff: List<VideoStaff>?): Boolean =
    staff.orEmpty().count { it.mid > 0 && it.name.isNotBlank() } > 1

/** 普通投稿始终显示 UP 主；联合投稿把 UP 主放在首位，其余成员沿用接口顺序。 */
internal fun videoMembers(
    staff: List<VideoStaff>?,
    ownerMid: Long,
    ownerName: String,
    ownerFace: String,
    ownerFollowed: Boolean,
    memberFollowed: Map<Long, Boolean> = emptyMap(),
    ownerMutual: Boolean = false,
    memberMutual: Map<Long, Boolean> = emptyMap(),
): List<VideoMemberItem> {
    val rows = staff.orEmpty().filter { it.mid > 0 && it.name.isNotBlank() }.distinctBy { it.mid }
    val ownerRow = rows.firstOrNull { it.mid == ownerMid }
    val owner = VideoMemberItem(
        mid = ownerMid,
        name = ownerName.ifBlank { ownerRow?.name.orEmpty() },
        face = ownerFace.ifBlank { ownerRow?.face.orEmpty() },
        role = ownerRow?.title?.takeIf { it.isNotBlank() } ?: "UP主",
        followed = ownerFollowed,
        mutual = ownerMutual,
    )
    if (rows.size <= 1) return listOf(owner)
    return listOf(owner) + rows.filter { it.mid != ownerMid }.map { member ->
        VideoMemberItem(
            mid = member.mid,
            name = member.name,
            face = member.face,
            role = member.title.ifBlank { "参演" },
            followed = memberFollowed[member.mid] ?: false,
            mutual = memberMutual[member.mid] ?: false,
        )
    }
}

@Composable
internal fun VideoMetadataMembers(
    content: VideoMetadataContent,
    interaction: VideoInteractionState,
    actions: VideoMetadataActions,
    appearance: VideoMetadataAppearance,
    slots: VideoMetadataSlots,
) {
    val ownerMid = content.detail?.ownerMid?.takeIf { it > 0L } ?: content.video.ownerMid
    val members = videoMembers(
        staff = content.detail?.staff,
        ownerMid = ownerMid,
        ownerName = content.detail?.ownerName ?: content.video.ownerName,
        ownerFace = content.detail?.ownerFace ?: content.video.ownerFace,
        ownerFollowed = interaction.followed,
        memberFollowed = interaction.memberRelations.mapValues { it.value.followed },
        ownerMutual = interaction.mutual,
        memberMutual = interaction.memberRelations.mapValues { it.value.mutual },
    )
    val tapFeedback = rememberTeakTapFeedback()
    var showTeamSheet by remember { mutableStateOf(false) }
    val isTeam = members.size > 1
    Column(Modifier.fillMaxWidth()) {
        if (isTeam) {
            CreativeTeamHeader(members.size) { showTeamSheet = true }
            Spacer(Modifier.height(4.dp))
        }
        VideoMemberStrip(
            members = members,
            busy = interaction.busy,
            accent = appearance.accentColor,
            avatar = slots.avatar,
            onOpenOwner = actions.onOpenSpace,
            onOpenMember = slots.onOpenSpaceMid,
            onFollow = { member ->
                tapFeedback()
                actions.toggleMemberFollow(member)
            },
        )
    }
    if (isTeam) {
        TeamMembersSheet(
            show = showTeamSheet,
            members = members,
            busy = interaction.busy,
            avatar = slots.avatar,
            onDismiss = { showTeamSheet = false },
            onOpen = { index, member ->
                showTeamSheet = false
                if (index == 0) actions.onOpenSpace() else slots.onOpenSpaceMid(member.mid)
            },
            onFollow = actions.toggleMemberFollow,
        )
    }
}

@Composable
private fun VideoMemberStrip(
    members: List<VideoMemberItem>,
    busy: Boolean,
    accent: Color,
    avatar: @Composable (String, Modifier) -> Unit,
    onOpenOwner: () -> Unit,
    onOpenMember: (Long) -> Unit,
    onFollow: (Long) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    LazyRow(
        modifier = Modifier.fillMaxWidth().nestedScroll(HorizontalOverscrollConsumer),
        contentPadding = PaddingValues(start = 16.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(members, key = { _, member -> member.mid }) { index, member ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 158.dp)
                        .clickable(interactionSource = null, indication = null) {
                            if (index == 0) onOpenOwner() else onOpenMember(member.mid)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    avatar(
                        member.face,
                        Modifier.size(40.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.widthIn(max = 108.dp).offset(y = 1.dp)) {
                        Text(
                            text = member.name,
                            color = colors.onBackground,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.size(2.dp))
                        Text(
                            text = member.role,
                            color = colors.onBackgroundVariant,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
                FollowChip(
                    mid = member.mid,
                    followed = member.followed,
                    surface = colors.surfaceContainerHigh,
                    accent = accent,
                    secondary = colors.onBackgroundVariant,
                    enabled = !busy,
                    iconOnly = true,
                    onClick = { onFollow(member.mid) },
                )
            }
        }
    }
}

@Composable
private fun TeamMembersSheet(
    show: Boolean,
    members: List<VideoMemberItem>,
    busy: Boolean,
    avatar: @Composable (String, Modifier) -> Unit,
    onDismiss: () -> Unit,
    onOpen: (Int, VideoMemberItem) -> Unit,
    onFollow: (Long) -> Unit,
) {
    HyperWindowBottomSheet(
        show = show,
        title = "创作团队",
        maxBodyHeight = 420.dp,
        onDismissRequest = onDismiss,
        startAction = {
            TeakIconButton(onClick = onDismiss) { Icon(teakIcons.Close, "关闭") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            contentPadding = PaddingValues(
                start = TeakUiStyle.design.contentInset(16.dp),
                end = TeakUiStyle.design.contentInset(16.dp),
                top = 8.dp,
                bottom = 24.dp,
            ),
        ) {
            itemsIndexed(members, key = { _, member -> member.mid }) { index, member ->
                VideoMemberSheetRow(
                    member = member,
                    busy = busy,
                    avatar = avatar,
                    onOpen = { onOpen(index, member) },
                    onFollow = { onFollow(member.mid) },
                )
                if (index < members.lastIndex) TeakListDivider(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CreativeTeamHeader(count: Int, onClick: () -> Unit) {
    val color = MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        Modifier.fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("创作团队", Modifier.weight(1f), fontSize = 12.sp, color = color)
        Text("共${count}人", fontSize = 12.sp, color = color)
        Spacer(Modifier.width(4.dp))
        AppGlyph(MiuixIcons.Symbol.ChevronForward, color, size = 14.dp)
    }
}

@Composable
private fun VideoMemberSheetRow(
    member: VideoMemberItem,
    busy: Boolean,
    avatar: @Composable (String, Modifier) -> Unit,
    onOpen: () -> Unit,
    onFollow: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.weight(1f).clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            avatar(
                member.face,
                Modifier.size(48.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = member.name,
                    color = colors.onSurfaceContainer,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = member.role,
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FollowChip(
            mid = member.mid,
            followed = member.followed,
            surface = colors.surfaceContainerHigh,
            accent = colors.primary,
            secondary = colors.onBackgroundVariant,
            enabled = !busy,
            label = when {
                busy -> "处理中"
                member.mutual -> "已互关"
                member.followed -> "已关注"
                else -> "关注"
            },
            onClick = onFollow,
        )
    }
}
