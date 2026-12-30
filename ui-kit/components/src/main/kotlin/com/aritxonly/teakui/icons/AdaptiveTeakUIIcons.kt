package com.aritxonly.teakui.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.icons.lucide.LucideCatalog

/** 按当前主题选取轮廓。布局、颜色和无障碍说明由图标所在的控件持有。 */
@Immutable
class AdaptiveTeakUIIcons private constructor(private val mode: ThemeMode) :
    LucideCatalog(LucideCatalog.Regular) {
    val lucide = LucideCatalog.Regular
    val drawables = TeakDrawableIcons()

    val Add: ImageVector get() = TeakIconMapping.Add.resolve(mode)
    val Album: ImageVector get() = TeakIconMapping.Album.resolve(mode)
    val All: ImageVector get() = TeakIconMapping.All.resolve(mode)
    val Background: ImageVector get() = TeakIconMapping.Background.resolve(mode)
    val BankCards: ImageVector get() = TeakIconMapping.BankCards.resolve(mode)
    val Blocklist: ImageVector get() = TeakIconMapping.Blocklist.resolve(mode)
    val Back: ImageVector get() = TeakIconMapping.Back.resolve(mode)
    val ChevronBackward: ImageVector get() = TeakIconMapping.ChevronBackward.resolve(mode)
    val ChevronForward: ImageVector get() = TeakIconMapping.ChevronForward.resolve(mode)
    val Close: ImageVector get() = TeakIconMapping.Close.resolve(mode)
    val Community: ImageVector get() = TeakIconMapping.Community.resolve(mode)
    val ContactsBook: ImageVector get() = TeakIconMapping.ContactsBook.resolve(mode)
    val ContactsCircle: ImageVector get() = TeakIconMapping.ContactsCircle.resolve(mode)
    val Copy: ImageVector get() = TeakIconMapping.Copy.resolve(mode)
    val Delete: ImageVector get() = TeakIconMapping.Delete.resolve(mode)
    val Download: ImageVector get() = TeakIconMapping.Download.resolve(mode)
    val ExpandMore: ImageVector get() = TeakIconMapping.ExpandMore.resolve(mode)
    val Filter: ImageVector get() = TeakIconMapping.Filter.resolve(mode)
    val Folder: ImageVector get() = TeakIconMapping.Folder.resolve(mode)
    val Home: ImageVector get() = TeakIconMapping.Home.resolve(mode)
    val Image: ImageVector get() = TeakIconMapping.Image.resolve(mode)
    val Info: ImageVector get() = TeakIconMapping.Info.resolve(mode)
    val Link: ImageVector get() = TeakIconMapping.Link.resolve(mode)
    val Lock: ImageVector get() = TeakIconMapping.Lock.resolve(mode)
    val Messages: ImageVector get() = TeakIconMapping.Messages.resolve(mode)
    val More: ImageVector get() = TeakIconMapping.More.resolve(mode)
    val Ok: ImageVector get() = TeakIconMapping.Ok.resolve(mode)
    val Phone: ImageVector get() = TeakIconMapping.Phone.resolve(mode)
    val Play: ImageVector get() = TeakIconMapping.Play.resolve(mode)
    val Playlist: ImageVector get() = TeakIconMapping.Playlist.resolve(mode)
    val Promotions: ImageVector get() = TeakIconMapping.Promotions.resolve(mode)
    val Recent: ImageVector get() = TeakIconMapping.Recent.resolve(mode)
    val Refresh: ImageVector get() = TeakIconMapping.Refresh.resolve(mode)
    val Reply: ImageVector get() = TeakIconMapping.Reply.resolve(mode)
    val Report: ImageVector get() = TeakIconMapping.Report.resolve(mode)
    val Reset: ImageVector get() = TeakIconMapping.Reset.resolve(mode)
    val RotateLeft: ImageVector get() = TeakIconMapping.RotateLeft.resolve(mode)
    val ScreenMirroring: ImageVector get() = TeakIconMapping.ScreenMirroring.resolve(mode)
    val Search: ImageVector get() = TeakIconMapping.Search.resolve(mode)
    val SearchDevice: ImageVector get() = TeakIconMapping.SearchDevice.resolve(mode)
    val Send: ImageVector get() = TeakIconMapping.Send.resolve(mode)
    val Settings: ImageVector get() = TeakIconMapping.Settings.resolve(mode)
    val Tune: ImageVector get() = TeakIconMapping.Tune.resolve(mode)
    val Undo: ImageVector get() = TeakIconMapping.Undo.resolve(mode)
    val Unlock: ImageVector get() = TeakIconMapping.Unlock.resolve(mode)
    val VolumeOff: ImageVector get() = TeakIconMapping.VolumeOff.resolve(mode)
    val VolumeUp: ImageVector get() = TeakIconMapping.VolumeUp.resolve(mode)
    val Share: ImageVector get() = TeakIconMapping.Share.resolve(mode)
    val ArrowRight: ImageVector get() = TeakIconMapping.ArrowRight.resolve(mode)
    val SearchCleanup: ImageVector get() = TeakIconMapping.SearchCleanup.resolve(mode)

    companion object {
        val Hyper = AdaptiveTeakUIIcons(ThemeMode.Hyper)

        fun forTheme(mode: ThemeMode): AdaptiveTeakUIIcons = Hyper

        val current: AdaptiveTeakUIIcons
            @Composable get() = forTheme(LocalTeakThemeMode.current)
    }
}
