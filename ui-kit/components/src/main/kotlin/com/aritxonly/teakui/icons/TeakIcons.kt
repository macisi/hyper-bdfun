package com.aritxonly.teakui.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.LocalTeakThemeMode
import top.yukonga.miuix.kmp.icon.MiuixIcons

/** 当前 HyperOS 主题的语义图标入口。 */
object TeakIcons {
    val Hyper get() = AdaptiveTeakUIIcons.Hyper

    val miuix get() = MiuixIcons

    val drawables @Composable get() = AdaptiveTeakUIIcons.current.drawables

    val Add: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Add
    val Album: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Album
    val All: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.All
    val Background: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Background
    val BankCards: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.BankCards
    val Blocklist: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Blocklist
    val Back: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Back
    val ChevronBackward: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ChevronBackward
    val ChevronForward: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ChevronForward
    val Close: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Close
    val Community: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Community
    val ContactsBook: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ContactsBook
    val ContactsCircle: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ContactsCircle
    val Copy: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Copy
    val Delete: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Delete
    val Download: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Download
    val ExpandMore: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ExpandMore
    val Favorites: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Favorites
    val Filter: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Filter
    val Folder: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Folder
    val Home: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Home
    val Image: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Image
    val Info: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Info
    val Link: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Link
    val Lock: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Lock
    val Messages: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Messages
    val More: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.More
    val Ok: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Ok
    val Phone: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Phone
    val Play: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Play
    val Playlist: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Playlist
    val Promotions: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Promotions
    val Recent: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Recent
    val Refresh: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Refresh
    val Reply: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Reply
    val Report: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Report
    val Reset: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Reset
    val RotateLeft: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.RotateLeft
    val ScreenMirroring: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ScreenMirroring
    val Search: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Search
    val SearchDevice: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.SearchDevice
    val Send: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Send
    val Settings: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Settings
    val Tune: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Tune
    val Undo: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Undo
    val Unlock: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Unlock
    val VolumeOff: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.VolumeOff
    val VolumeUp: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.VolumeUp
    val Share: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.Share
    val ArrowRight: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.ArrowRight
    val SearchCleanup: ImageVector @Composable get() = AdaptiveTeakUIIcons.current.SearchCleanup
}

/** 权重使用 1..1000。MIUIX 选取最接近的原生字重。 */
fun ImageVector.enforceWeight(w: Int): ImageVector = TeakIconMapping.weighted(this, w)

/** 使用现有主题枚举，新增主题时可直接进入权重表。 */
typealias WeightRole = com.aritxonly.teakui.ThemeMode

@Composable
fun ImageVector.weight(ws: Map<WeightRole, Int>): ImageVector =
    ws[LocalTeakThemeMode.current]?.let { enforceWeight(it) } ?: this
