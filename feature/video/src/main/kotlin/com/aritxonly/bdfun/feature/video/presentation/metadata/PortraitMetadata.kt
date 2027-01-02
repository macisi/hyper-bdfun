package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.isBgmTag
import com.aritxonly.bdfun.core.domain.isTopicTag
import com.aritxonly.bdfun.core.model.video.VideoTag

@Composable
fun PortraitMetadata(
    content: VideoScreenContent,
    slots: VideoMetadataSlots,
    onTagClick: (VideoTag) -> Unit = {},
) {
    val detail = content.read.detail
    val metadata = content.metadata
    val info = VideoMetadataContent(detail, content.video, true, metadata.followers, metadata.videos,
        metadata.onlineCount, metadata.onlineText, metadata.tags)
    val description = remember(content.video.bvid) { VideoDescriptionStateHolder() }
    val (discoveryTags, regularTags) = metadata.tags.partition { it.isBgmTag() || it.isTopicTag() }
    Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
        VideoMetadataTitle(info, slots)
        VideoMetadataStatistics(info, slots)
        VideoMetadataIdentifier(info, description, if (description.expanded) 1f else 0f, slots)
        VideoMetadataDescription(detail?.desc, description, slots, regularTags, detail?.descriptionMentions.orEmpty())
        if (discoveryTags.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            VideoDiscoveryTagStrip(discoveryTags, onTagClick = onTagClick)
        }
    }
}
