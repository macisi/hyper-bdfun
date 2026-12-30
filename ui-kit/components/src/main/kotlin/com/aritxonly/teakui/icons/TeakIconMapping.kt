package com.aritxonly.teakui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.ThemeMode
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.basic.SearchCleanup
import top.yukonga.miuix.kmp.icon.extended.*

internal enum class TeakIconMapping(
    val weights: MiuixFamily,
    val standard: () -> ImageVector,
    val origin: () -> ImageVector = standard,
) {
    Add(MiuixFamily.Add, { MiuixIcons.Regular.Add }, { MiuixIcons.Demibold.Add }),
    Album(MiuixFamily.Album, { MiuixIcons.Regular.Album }, { MiuixIcons.Demibold.Album }),
    All(MiuixFamily.All, { MiuixIcons.Regular.All }, { MiuixIcons.Demibold.All }),
    Background(MiuixFamily.Background, { MiuixIcons.Regular.Background }, { MiuixIcons.Demibold.Background }),
    BankCards(MiuixFamily.BankCards, { MiuixIcons.Regular.BankCards }, { MiuixIcons.Demibold.BankCards }),
    Blocklist(MiuixFamily.Blocklist, { MiuixIcons.Regular.Blocklist }, { MiuixIcons.Demibold.Blocklist }),
    Back(MiuixFamily.ChevronBackward, { MiuixIcons.Regular.ChevronBackward }, { MiuixIcons.Demibold.ChevronBackward }),
    ChevronBackward(MiuixFamily.ChevronBackward, { MiuixIcons.Regular.ChevronBackward }, { MiuixIcons.Demibold.ChevronBackward }),
    ChevronForward(MiuixFamily.ChevronForward, { MiuixIcons.Regular.ChevronForward }, { MiuixIcons.Demibold.ChevronForward }),
    Close(MiuixFamily.Close, { MiuixIcons.Regular.Close }, { MiuixIcons.Demibold.Close }),
    Community(MiuixFamily.Community, { MiuixIcons.Regular.Community }, { MiuixIcons.Demibold.Community }),
    ContactsBook(MiuixFamily.ContactsBook, { MiuixIcons.Regular.ContactsBook }, { MiuixIcons.Demibold.ContactsBook }),
    ContactsCircle(MiuixFamily.ContactsCircle, { MiuixIcons.Regular.ContactsCircle }, { MiuixIcons.Demibold.ContactsCircle }),
    Copy(MiuixFamily.Copy, { MiuixIcons.Regular.Copy }, { MiuixIcons.Demibold.Copy }),
    Delete(MiuixFamily.Delete, { MiuixIcons.Regular.Delete }, { MiuixIcons.Demibold.Delete }),
    Download(MiuixFamily.Download, { MiuixIcons.Regular.Download }, { MiuixIcons.Demibold.Download }),
    ExpandMore(MiuixFamily.ExpandMore, { MiuixIcons.Regular.ExpandMore }, { MiuixIcons.Demibold.ExpandMore }),
    Filter(MiuixFamily.Filter, { MiuixIcons.Regular.Filter }, { MiuixIcons.Demibold.Filter }),
    Folder(MiuixFamily.Folder, { MiuixIcons.Regular.Folder }, { MiuixIcons.Demibold.Folder }),
    Home(MiuixFamily.Home, { MiuixIcons.Regular.Home }, { MiuixIcons.Demibold.Home }),
    Image(MiuixFamily.Image, { MiuixIcons.Regular.Image }, { MiuixIcons.Demibold.Image }),
    Info(MiuixFamily.Info, { MiuixIcons.Regular.Info }, { MiuixIcons.Demibold.Info }),
    Link(MiuixFamily.Link, { MiuixIcons.Regular.Link }, { MiuixIcons.Demibold.Link }),
    Lock(MiuixFamily.Lock, { MiuixIcons.Regular.Lock }, { MiuixIcons.Demibold.Lock }),
    Messages(MiuixFamily.Messages, { MiuixIcons.Regular.Messages }, { MiuixIcons.Demibold.Messages }),
    More(MiuixFamily.More, { MiuixIcons.Regular.More }, { MiuixIcons.Demibold.More }),
    Ok(MiuixFamily.Ok, { MiuixIcons.Regular.Ok }, { MiuixIcons.Demibold.Ok }),
    Phone(MiuixFamily.Phone, { MiuixIcons.Regular.Phone }, { MiuixIcons.Demibold.Phone }),
    Play(MiuixFamily.Play, { MiuixIcons.Regular.Play }, { MiuixIcons.Demibold.Play }),
    Playlist(MiuixFamily.Playlist, { MiuixIcons.Regular.Playlist }, { MiuixIcons.Demibold.Playlist }),
    Promotions(MiuixFamily.Promotions, { MiuixIcons.Regular.Promotions }, { MiuixIcons.Demibold.Promotions }),
    Recent(MiuixFamily.Recent, { MiuixIcons.Regular.Recent }, { MiuixIcons.Demibold.Recent }),
    Refresh(MiuixFamily.Refresh, { MiuixIcons.Regular.Refresh }, { MiuixIcons.Demibold.Refresh }),
    Reply(MiuixFamily.Reply, { MiuixIcons.Regular.Reply }, { MiuixIcons.Demibold.Reply }),
    Report(MiuixFamily.Report, { MiuixIcons.Regular.Report }, { MiuixIcons.Demibold.Report }),
    Reset(MiuixFamily.Reset, { MiuixIcons.Regular.Reset }, { MiuixIcons.Demibold.Reset }),
    RotateLeft(MiuixFamily.RotateLeft, { MiuixIcons.Regular.RotateLeft }, { MiuixIcons.Demibold.RotateLeft }),
    ScreenMirroring(MiuixFamily.ScreenMirroring, { MiuixIcons.Regular.ScreenMirroring }, { MiuixIcons.Demibold.ScreenMirroring }),
    Search(MiuixFamily.Search, { MiuixIcons.Regular.Search }, { MiuixIcons.Demibold.Search }),
    SearchDevice(MiuixFamily.SearchDevice, { MiuixIcons.Regular.SearchDevice }, { MiuixIcons.Demibold.SearchDevice }),
    Send(MiuixFamily.Send, { MiuixIcons.Regular.Send }, { MiuixIcons.Demibold.Send }),
    Settings(MiuixFamily.Settings, { MiuixIcons.Regular.Settings }, { MiuixIcons.Demibold.Settings }),
    Tune(MiuixFamily.Tune, { MiuixIcons.Regular.Tune }, { MiuixIcons.Demibold.Tune }),
    Undo(MiuixFamily.Undo, { MiuixIcons.Regular.Undo }, { MiuixIcons.Demibold.Undo }),
    Unlock(MiuixFamily.Unlock, { MiuixIcons.Regular.Unlock }, { MiuixIcons.Demibold.Unlock }),
    VolumeOff(MiuixFamily.VolumeOff, { MiuixIcons.Regular.VolumeOff }, { MiuixIcons.Demibold.VolumeOff }),
    VolumeUp(MiuixFamily.VolumeUp, { MiuixIcons.Regular.VolumeUp }, { MiuixIcons.Demibold.VolumeUp }),
    Share(MiuixFamily.Share, { MiuixIcons.Medium.Share }, { MiuixIcons.Demibold.Share }),
    ArrowRight(MiuixFamily.ChevronForward, { MiuixIcons.Basic.ArrowRight }, { MiuixIcons.Demibold.ChevronForward }),
    SearchCleanup(MiuixFamily.Clear, { MiuixIcons.Basic.SearchCleanup });

    fun resolve(mode: ThemeMode): ImageVector = when (mode) {
        ThemeMode.Origin -> origin()
        else -> standard()
    }

    private fun weightedIcon(band: IconWeightBand): ImageVector {
        if (this != Back) return weights.at(band)
        return synchronized(backWeights) {
            backWeights.getOrPut(band) { weights.at(band).withSemanticName("Back." + band.name) }
        }
    }

    companion object {
        private val backWeights = java.util.EnumMap<IconWeightBand, ImageVector>(IconWeightBand::class.java)
        private val byName = entries.associateBy { it.name }

        private fun mappingOf(vector: ImageVector): TeakIconMapping? {
            val name = vector.name.substringBefore('.')
            val key = byName[name] ?: if (name == "Clear") SearchCleanup else return null
            if (vector === key.standard() || vector === key.origin()) return key
            if (key == Back && synchronized(backWeights) { backWeights.values.any { it === vector } }) return Back
            return key.takeIf { it.weights.owns(vector) }
        }

        fun weighted(vector: ImageVector, weight: Int): ImageVector {
            val band = IconWeightBand.nearest(weight)
            return vector.transformUnscaled { source ->
                mappingOf(source)?.weightedIcon(band)
                    ?: com.aritxonly.teakui.icons.lucide.LucideCatalog.withWeight(source, weight)
            }
        }
    }
}
