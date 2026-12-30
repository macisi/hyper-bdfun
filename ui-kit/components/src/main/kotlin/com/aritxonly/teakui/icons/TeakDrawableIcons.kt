package com.aritxonly.teakui.icons

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import com.aritxonly.teakui.components.R

/** 预设选定的 Lucide 图标（HyperOS 线宽）。 */
@Immutable
class TeakDrawableIcons internal constructor() {
    @get:DrawableRes val ArchiveArrowDown: Int get() = R.drawable.hybrid_archive_arrow_down
    @get:DrawableRes val ArchiveArrowUp: Int get() = R.drawable.hybrid_archive_arrow_up
    @get:DrawableRes val Filter: Int get() = R.drawable.hybrid_filter
    @get:DrawableRes val CirclePlay: Int get() = R.drawable.hybrid_circle_play
    @get:DrawableRes val SquareText: Int get() = R.drawable.hybrid_square_text
    @get:DrawableRes val SquarePlay: Int get() = R.drawable.hybrid_square_play
    @get:DrawableRes val AtSign: Int get() = R.drawable.hybrid_at_sign
    @get:DrawableRes val ThumbsUp: Int get() = R.drawable.hybrid_thumbs_up
    @get:DrawableRes val ThumbsUpFilled: Int get() = R.drawable.hybrid_thumbs_up_filled
    @get:DrawableRes val ThumbsDown: Int get() = R.drawable.hybrid_thumbs_down
    @get:DrawableRes val ThumbsDownFilled: Int get() = R.drawable.hybrid_thumbs_down_filled
    @get:DrawableRes val BookHeadphonesFilled: Int get() = R.drawable.hybrid_book_headphones_filled
    @get:DrawableRes val CoinsFilled: Int get() = R.drawable.hybrid_coins_filled
    @get:DrawableRes val SendHorizontalFilled: Int get() = R.drawable.hybrid_send_horizontal_filled
    @get:DrawableRes val ZapFilled: Int get() = R.drawable.hybrid_zap_filled
    @get:DrawableRes val ArrowLeftRight: Int get() = R.drawable.hybrid_arrow_left_right
    @get:DrawableRes val ArrowUp: Int get() = R.drawable.hybrid_arrow_up
    @get:DrawableRes val Captions: Int get() = R.drawable.hybrid_captions
    @get:DrawableRes val Cast: Int get() = R.drawable.hybrid_cast
    @get:DrawableRes val CircleFadingPlay: Int get() = R.drawable.hybrid_circle_fading_play
    @get:DrawableRes val CirclePile: Int get() = R.drawable.hybrid_circle_pile
    @get:DrawableRes val Clock: Int get() = R.drawable.hybrid_clock
    @get:DrawableRes val ClockFading: Int get() = R.drawable.hybrid_clock_fading
    @get:DrawableRes val FaceGrinning: Int get() = R.drawable.hybrid_face_grinning
    @get:DrawableRes val FaceSlightlyFrowning: Int get() = R.drawable.hybrid_face_slightly_frowning
    @get:DrawableRes val Gauge: Int get() = R.drawable.hybrid_gauge
    @get:DrawableRes val GraphStar: Int get() = R.drawable.hybrid_graph_star
    @get:DrawableRes val Headphones: Int get() = R.drawable.hybrid_headphones
    @get:DrawableRes val LampCeiling: Int get() = R.drawable.hybrid_lamp_ceiling
    @get:DrawableRes val MirrorRectangular: Int get() = R.drawable.hybrid_mirror_rectangular
    @get:DrawableRes val Palette: Int get() = R.drawable.hybrid_palette
    @get:DrawableRes val PictureInPicture2: Int get() = R.drawable.hybrid_picture_in_picture_2
    @get:DrawableRes val Repeat2: Int get() = R.drawable.hybrid_repeat_2
    @get:DrawableRes val Send: Int get() = R.drawable.hybrid_send
    @get:DrawableRes val Star: Int get() = R.drawable.hybrid_star
    @get:DrawableRes val StarFilled: Int get() = R.drawable.hybrid_star_filled
    @get:DrawableRes val Sun: Int get() = R.drawable.hybrid_sun
    @get:DrawableRes val Timer: Int get() = R.drawable.hybrid_timer
    @get:DrawableRes val Users: Int get() = R.drawable.hybrid_users
    @get:DrawableRes val Volume1: Int get() = R.drawable.hybrid_volume_1
    @get:DrawableRes val ArrowUpToLine: Int get() = R.drawable.hybrid_arrow_up_to_line
    @get:DrawableRes val ArrowDownToLine: Int get() = R.drawable.hybrid_arrow_down_to_line
    @get:DrawableRes val LocateFixedFilled: Int get() = R.drawable.hybrid_locate_fixed_filled
    @get:DrawableRes val ChevronDown: Int get() = R.drawable.hybrid_chevron_down
    @get:DrawableRes val Award: Int get() = R.drawable.hybrid_award
    @get:DrawableRes val MonitorPlay: Int get() = R.drawable.hybrid_monitor_play
    @get:DrawableRes val FilePlay: Int get() = R.drawable.hybrid_file_play
    @get:DrawableRes val UserRoundPlus: Int get() = R.drawable.hybrid_user_round_plus

    @DrawableRes fun like(selected: Boolean): Int = if (selected) ThumbsUpFilled else ThumbsUp
    @DrawableRes fun dislike(selected: Boolean): Int = if (selected) ThumbsDownFilled else ThumbsDown
}
