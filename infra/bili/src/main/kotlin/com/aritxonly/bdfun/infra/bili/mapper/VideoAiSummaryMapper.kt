package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoAiSummaryPart
import com.aritxonly.bdfun.core.model.video.VideoAiSummarySection
import org.json.JSONObject

internal fun mapVideoAiSummary(data: JSONObject): VideoAiSummary {
    val modelResult = data.optJSONObject("model_result") ?: return VideoAiSummary(available = false)
    val summary = modelResult.s("summary").trim()
    val sections = modelResult.optJSONArray("outline").objects().mapNotNull { sectionObj ->
        val title = sectionObj.s("title").trim()
        val parts = sectionObj.optJSONArray("part_outline").objects().mapNotNull { partObj ->
            val content = partObj.s("content").trim()
            if (content.isEmpty()) null else VideoAiSummaryPart(
                content = content,
                timestampSec = partObj.l("timestamp").coerceAtLeast(0L),
            )
        }
        if (title.isEmpty() && parts.isEmpty()) return@mapNotNull null
        val timestampSec = sectionObj.optLong("timestamp", -1L).takeIf { it >= 0L }
            ?: parts.firstOrNull()?.timestampSec
            ?: 0L
        VideoAiSummarySection(
            title = title,
            timestampSec = timestampSec,
            parts = parts,
        )
    }
    if (summary.isEmpty() && sections.isEmpty()) return VideoAiSummary(available = false)
    return VideoAiSummary(
        summary = summary,
        sections = sections,
        available = true,
    )
}
