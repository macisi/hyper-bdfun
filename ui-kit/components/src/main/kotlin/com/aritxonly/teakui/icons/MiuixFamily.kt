package com.aritxonly.teakui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*

internal enum class IconWeightBand(val weight: Int) {
    Light(300), Normal(350), Regular(400), Medium(500), Demibold(600);

    companion object {
        fun nearest(weight: Int): IconWeightBand {
            require(weight in 1..1000) { "Icon weight must be in 1..1000" }
            return entries.minBy { kotlin.math.abs(it.weight - weight) }
        }
    }
}

internal enum class MiuixFamily(
    private val light: () -> ImageVector,
    private val normal: () -> ImageVector,
    private val regular: () -> ImageVector,
    private val medium: () -> ImageVector,
    private val demibold: () -> ImageVector,
) {
    Add({ MiuixIcons.Light.Add }, { MiuixIcons.Normal.Add }, { MiuixIcons.Regular.Add }, { MiuixIcons.Medium.Add }, { MiuixIcons.Demibold.Add }),
    Album({ MiuixIcons.Light.Album }, { MiuixIcons.Normal.Album }, { MiuixIcons.Regular.Album }, { MiuixIcons.Medium.Album }, { MiuixIcons.Demibold.Album }),
    All({ MiuixIcons.Light.All }, { MiuixIcons.Normal.All }, { MiuixIcons.Regular.All }, { MiuixIcons.Medium.All }, { MiuixIcons.Demibold.All }),
    Background({ MiuixIcons.Light.Background }, { MiuixIcons.Normal.Background }, { MiuixIcons.Regular.Background }, { MiuixIcons.Medium.Background }, { MiuixIcons.Demibold.Background }),
    BankCards({ MiuixIcons.Light.BankCards }, { MiuixIcons.Normal.BankCards }, { MiuixIcons.Regular.BankCards }, { MiuixIcons.Medium.BankCards }, { MiuixIcons.Demibold.BankCards }),
    Blocklist({ MiuixIcons.Light.Blocklist }, { MiuixIcons.Normal.Blocklist }, { MiuixIcons.Regular.Blocklist }, { MiuixIcons.Medium.Blocklist }, { MiuixIcons.Demibold.Blocklist }),
    ChevronBackward({ MiuixIcons.Light.ChevronBackward }, { MiuixIcons.Normal.ChevronBackward }, { MiuixIcons.Regular.ChevronBackward }, { MiuixIcons.Medium.ChevronBackward }, { MiuixIcons.Demibold.ChevronBackward }),
    ChevronForward({ MiuixIcons.Light.ChevronForward }, { MiuixIcons.Normal.ChevronForward }, { MiuixIcons.Regular.ChevronForward }, { MiuixIcons.Medium.ChevronForward }, { MiuixIcons.Demibold.ChevronForward }),
    Clear({ MiuixIcons.Light.Clear }, { MiuixIcons.Normal.Clear }, { MiuixIcons.Regular.Clear }, { MiuixIcons.Medium.Clear }, { MiuixIcons.Demibold.Clear }),
    Close({ MiuixIcons.Light.Close }, { MiuixIcons.Normal.Close }, { MiuixIcons.Regular.Close }, { MiuixIcons.Medium.Close }, { MiuixIcons.Demibold.Close }),
    Community({ MiuixIcons.Light.Community }, { MiuixIcons.Normal.Community }, { MiuixIcons.Regular.Community }, { MiuixIcons.Medium.Community }, { MiuixIcons.Demibold.Community }),
    ContactsBook({ MiuixIcons.Light.ContactsBook }, { MiuixIcons.Normal.ContactsBook }, { MiuixIcons.Regular.ContactsBook }, { MiuixIcons.Medium.ContactsBook }, { MiuixIcons.Demibold.ContactsBook }),
    ContactsCircle({ MiuixIcons.Light.ContactsCircle }, { MiuixIcons.Normal.ContactsCircle }, { MiuixIcons.Regular.ContactsCircle }, { MiuixIcons.Medium.ContactsCircle }, { MiuixIcons.Demibold.ContactsCircle }),
    Copy({ MiuixIcons.Light.Copy }, { MiuixIcons.Normal.Copy }, { MiuixIcons.Regular.Copy }, { MiuixIcons.Medium.Copy }, { MiuixIcons.Demibold.Copy }),
    Delete({ MiuixIcons.Light.Delete }, { MiuixIcons.Normal.Delete }, { MiuixIcons.Regular.Delete }, { MiuixIcons.Medium.Delete }, { MiuixIcons.Demibold.Delete }),
    Download({ MiuixIcons.Light.Download }, { MiuixIcons.Normal.Download }, { MiuixIcons.Regular.Download }, { MiuixIcons.Medium.Download }, { MiuixIcons.Demibold.Download }),
    ExpandMore({ MiuixIcons.Light.ExpandMore }, { MiuixIcons.Normal.ExpandMore }, { MiuixIcons.Regular.ExpandMore }, { MiuixIcons.Medium.ExpandMore }, { MiuixIcons.Demibold.ExpandMore }),
    Filter({ MiuixIcons.Light.Filter }, { MiuixIcons.Normal.Filter }, { MiuixIcons.Regular.Filter }, { MiuixIcons.Medium.Filter }, { MiuixIcons.Demibold.Filter }),
    Folder({ MiuixIcons.Light.Folder }, { MiuixIcons.Normal.Folder }, { MiuixIcons.Regular.Folder }, { MiuixIcons.Medium.Folder }, { MiuixIcons.Demibold.Folder }),
    Home({ MiuixIcons.Light.Home }, { MiuixIcons.Normal.Home }, { MiuixIcons.Regular.Home }, { MiuixIcons.Medium.Home }, { MiuixIcons.Demibold.Home }),
    Image({ MiuixIcons.Light.Image }, { MiuixIcons.Normal.Image }, { MiuixIcons.Regular.Image }, { MiuixIcons.Medium.Image }, { MiuixIcons.Demibold.Image }),
    Info({ MiuixIcons.Light.Info }, { MiuixIcons.Normal.Info }, { MiuixIcons.Regular.Info }, { MiuixIcons.Medium.Info }, { MiuixIcons.Demibold.Info }),
    Link({ MiuixIcons.Light.Link }, { MiuixIcons.Normal.Link }, { MiuixIcons.Regular.Link }, { MiuixIcons.Medium.Link }, { MiuixIcons.Demibold.Link }),
    Lock({ MiuixIcons.Light.Lock }, { MiuixIcons.Normal.Lock }, { MiuixIcons.Regular.Lock }, { MiuixIcons.Medium.Lock }, { MiuixIcons.Demibold.Lock }),
    Messages({ MiuixIcons.Light.Messages }, { MiuixIcons.Normal.Messages }, { MiuixIcons.Regular.Messages }, { MiuixIcons.Medium.Messages }, { MiuixIcons.Demibold.Messages }),
    More({ MiuixIcons.Light.More }, { MiuixIcons.Normal.More }, { MiuixIcons.Regular.More }, { MiuixIcons.Medium.More }, { MiuixIcons.Demibold.More }),
    Ok({ MiuixIcons.Light.Ok }, { MiuixIcons.Normal.Ok }, { MiuixIcons.Regular.Ok }, { MiuixIcons.Medium.Ok }, { MiuixIcons.Demibold.Ok }),
    Phone({ MiuixIcons.Light.Phone }, { MiuixIcons.Normal.Phone }, { MiuixIcons.Regular.Phone }, { MiuixIcons.Medium.Phone }, { MiuixIcons.Demibold.Phone }),
    Play({ MiuixIcons.Light.Play }, { MiuixIcons.Normal.Play }, { MiuixIcons.Regular.Play }, { MiuixIcons.Medium.Play }, { MiuixIcons.Demibold.Play }),
    Playlist({ MiuixIcons.Light.Playlist }, { MiuixIcons.Normal.Playlist }, { MiuixIcons.Regular.Playlist }, { MiuixIcons.Medium.Playlist }, { MiuixIcons.Demibold.Playlist }),
    Promotions({ MiuixIcons.Light.Promotions }, { MiuixIcons.Normal.Promotions }, { MiuixIcons.Regular.Promotions }, { MiuixIcons.Medium.Promotions }, { MiuixIcons.Demibold.Promotions }),
    Recent({ MiuixIcons.Light.Recent }, { MiuixIcons.Normal.Recent }, { MiuixIcons.Regular.Recent }, { MiuixIcons.Medium.Recent }, { MiuixIcons.Demibold.Recent }),
    Refresh({ MiuixIcons.Light.Refresh }, { MiuixIcons.Normal.Refresh }, { MiuixIcons.Regular.Refresh }, { MiuixIcons.Medium.Refresh }, { MiuixIcons.Demibold.Refresh }),
    Reply({ MiuixIcons.Light.Reply }, { MiuixIcons.Normal.Reply }, { MiuixIcons.Regular.Reply }, { MiuixIcons.Medium.Reply }, { MiuixIcons.Demibold.Reply }),
    Report({ MiuixIcons.Light.Report }, { MiuixIcons.Normal.Report }, { MiuixIcons.Regular.Report }, { MiuixIcons.Medium.Report }, { MiuixIcons.Demibold.Report }),
    Reset({ MiuixIcons.Light.Reset }, { MiuixIcons.Normal.Reset }, { MiuixIcons.Regular.Reset }, { MiuixIcons.Medium.Reset }, { MiuixIcons.Demibold.Reset }),
    RotateLeft({ MiuixIcons.Light.RotateLeft }, { MiuixIcons.Normal.RotateLeft }, { MiuixIcons.Regular.RotateLeft }, { MiuixIcons.Medium.RotateLeft }, { MiuixIcons.Demibold.RotateLeft }),
    ScreenMirroring({ MiuixIcons.Light.ScreenMirroring }, { MiuixIcons.Normal.ScreenMirroring }, { MiuixIcons.Regular.ScreenMirroring }, { MiuixIcons.Medium.ScreenMirroring }, { MiuixIcons.Demibold.ScreenMirroring }),
    Search({ MiuixIcons.Light.Search }, { MiuixIcons.Normal.Search }, { MiuixIcons.Regular.Search }, { MiuixIcons.Medium.Search }, { MiuixIcons.Demibold.Search }),
    SearchDevice({ MiuixIcons.Light.SearchDevice }, { MiuixIcons.Normal.SearchDevice }, { MiuixIcons.Regular.SearchDevice }, { MiuixIcons.Medium.SearchDevice }, { MiuixIcons.Demibold.SearchDevice }),
    Send({ MiuixIcons.Light.Send }, { MiuixIcons.Normal.Send }, { MiuixIcons.Regular.Send }, { MiuixIcons.Medium.Send }, { MiuixIcons.Demibold.Send }),
    Settings({ MiuixIcons.Light.Settings }, { MiuixIcons.Normal.Settings }, { MiuixIcons.Regular.Settings }, { MiuixIcons.Medium.Settings }, { MiuixIcons.Demibold.Settings }),
    Share({ MiuixIcons.Light.Share }, { MiuixIcons.Normal.Share }, { MiuixIcons.Regular.Share }, { MiuixIcons.Medium.Share }, { MiuixIcons.Demibold.Share }),
    Tune({ MiuixIcons.Light.Tune }, { MiuixIcons.Normal.Tune }, { MiuixIcons.Regular.Tune }, { MiuixIcons.Medium.Tune }, { MiuixIcons.Demibold.Tune }),
    Undo({ MiuixIcons.Light.Undo }, { MiuixIcons.Normal.Undo }, { MiuixIcons.Regular.Undo }, { MiuixIcons.Medium.Undo }, { MiuixIcons.Demibold.Undo }),
    Unlock({ MiuixIcons.Light.Unlock }, { MiuixIcons.Normal.Unlock }, { MiuixIcons.Regular.Unlock }, { MiuixIcons.Medium.Unlock }, { MiuixIcons.Demibold.Unlock }),
    VolumeOff({ MiuixIcons.Light.VolumeOff }, { MiuixIcons.Normal.VolumeOff }, { MiuixIcons.Regular.VolumeOff }, { MiuixIcons.Medium.VolumeOff }, { MiuixIcons.Demibold.VolumeOff }),
    VolumeUp({ MiuixIcons.Light.VolumeUp }, { MiuixIcons.Normal.VolumeUp }, { MiuixIcons.Regular.VolumeUp }, { MiuixIcons.Medium.VolumeUp }, { MiuixIcons.Demibold.VolumeUp });

    fun at(band: IconWeightBand): ImageVector = when (band) {
        IconWeightBand.Light -> light()
        IconWeightBand.Normal -> normal()
        IconWeightBand.Regular -> regular()
        IconWeightBand.Medium -> medium()
        IconWeightBand.Demibold -> demibold()
    }

    fun owns(vector: ImageVector): Boolean {
        val suffix = vector.name.substringAfter('.', "")
        val band = IconWeightBand.entries.firstOrNull { it.name == suffix } ?: return false
        return vector === at(band)
    }
}
