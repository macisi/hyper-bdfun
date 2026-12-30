package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.dynamicFeedTypes
import com.aritxonly.bdfun.core.model.message.MessageCursor

internal const val DYNAMIC_FEED_PATH = "/x/polymer/web-dynamic/v1/feed/all"
internal const val DYNAMIC_PORTAL_PATH = "/x/polymer/web-dynamic/v1/portal"
internal const val DYNAMIC_UP_LIST_PATH = "/x/polymer/web-dynamic/v1/uplist"
internal const val DYNAMIC_OPUS_DETAIL_PATH = "/x/polymer/web-dynamic/v1/opus/detail"
internal const val DYNAMIC_FEED_FEATURES =
    "itemOpusStyle,listOnlyfans,opusBigCover,onlyfansVote,decorationCard,onlyfansAssetsV2," +
        "forwardListHidden,ugcDelete,onlyfansQaCard,commentsNewVersion,avatarAutoTheme," +
        "sunflowerStyle,cardsEnhance,eva3CardOpus,eva3CardVideo,eva3CardComment,eva3CardVote,eva3CardUser"
internal const val DYNAMIC_OPUS_DETAIL_FEATURES =
    "onlyfansVote,onlyfansAssetsV2,onlyfansOpusCard,decorationCard,htmlNewStyle,ugcDelete," +
        "editable,opusPrivateVisible,opusTribeeApprovedThread,opusTribeeRejectThread," +
        "opusTribeeFeatured,opusTribeeModifyCategory,opusTribeeRemoveThread,opusTribeeCoin," +
        "tribeeEdit,avatarAutoTheme,avatarTypeOpus,sunflowerStyle,articleEnhance,cardsEnhance," +
        "eva3CardOpus,eva3CardVideo,eva3CardComment,eva3CardVote,eva3CardUser"
internal val dynamicPortalParams = mapOf("up_list_more" to "1", "web_location" to "333.1365")

internal fun dynamicFeedParams(type: String, offset: String, hostMid: Long?): Map<String, String> {
    require(type in dynamicFeedTypes)
    return buildMap {
        if (type == "up") {
            require(hostMid != null && hostMid > 0)
            put("host_mid", hostMid.toString())
        } else put("type", type)
        if (offset.isNotEmpty()) put("offset", offset)
        put("features", DYNAMIC_FEED_FEATURES)
    }
}

internal fun dynamicUpListParams(offset: String) = mapOf(
    "offset" to offset, "platform" to "web", "web_location" to "333.1365",
)

internal fun messageFeedParams(type: Int, cursor: MessageCursor?): Map<String, String> {
    require(type in 0..2)
    return buildMap {
        put("platform", "web"); put("mobi_app", "web"); put("build", "0")
        put("web_location", "333.40164")
        cursor?.let {
            put("id", it.id.toString())
            put(listOf("reply_time", "at_time", "like_time")[type], it.time.toString())
        }
    }
}

internal fun messageDeleteType(type: Int): Int = when (type) {
    0 -> 1 // Reply
    1 -> 2 // Mention
    2 -> 0 // Like
    else -> error("Unknown message feed")
}

internal fun sessionPinOperation(pinned: Boolean): String = if (pinned) "0" else "1"

internal fun relationListParams(mid: Long, fans: Boolean, page: Int, frequent: Boolean): Map<String, String> = buildMap {
    put("vmid", mid.toString()); put("pn", page.toString()); put("ps", "20"); put("order", "desc")
    if (!fans) put("order_type", if (frequent) "attention" else "")
}
