package com.aritxonly.teakui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.ThemeMode
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.icon.symbol.SearchBoxClear
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

private val basicArrowRight: ImageVector by lazy {
    MiuixIcons.Symbol.Next.toImageVector(SymbolWeights.Regular).withSemanticName("ArrowRight.Regular")
}

private val basicSearchCleanup: ImageVector by lazy {
    MiuixIcons.Symbol.SearchBoxClear.toImageVector(SymbolWeights.Regular).withSemanticName("SearchCleanup.Regular")
}

internal enum class TeakIconMapping(
    val weights: MiuixFamily,
    val standard: () -> ImageVector = { weights.at(IconWeightBand.Regular) },
    val origin: () -> ImageVector = { weights.at(IconWeightBand.Demibold) },
) {
    Add(MiuixFamily.Add),
    Album(MiuixFamily.Album),
    All(MiuixFamily.All),
    Background(MiuixFamily.Background),
    BankCards(MiuixFamily.BankCards),
    Blocklist(MiuixFamily.Blocklist),
    Back(MiuixFamily.ChevronBackward),
    ChevronBackward(MiuixFamily.ChevronBackward),
    ChevronForward(MiuixFamily.ChevronForward),
    Close(MiuixFamily.Close),
    Community(MiuixFamily.Community),
    ContactsBook(MiuixFamily.ContactsBook),
    ContactsCircle(MiuixFamily.ContactsCircle),
    Copy(MiuixFamily.Copy),
    Delete(MiuixFamily.Delete),
    Download(MiuixFamily.Download),
    ExpandMore(MiuixFamily.ExpandMore),
    Favorites(MiuixFamily.Favorites),
    Filter(MiuixFamily.Filter),
    Folder(MiuixFamily.Folder),
    Home(MiuixFamily.Home),
    Image(MiuixFamily.Image),
    Info(MiuixFamily.Info),
    Link(MiuixFamily.Link),
    Lock(MiuixFamily.Lock),
    Messages(MiuixFamily.Messages),
    More(MiuixFamily.More),
    Ok(MiuixFamily.Ok),
    Phone(MiuixFamily.Phone),
    Play(MiuixFamily.Play),
    Playlist(MiuixFamily.Playlist),
    Promotions(MiuixFamily.Promotions),
    Recent(MiuixFamily.Recent),
    Refresh(MiuixFamily.Refresh),
    Reply(MiuixFamily.Reply),
    Report(MiuixFamily.Report),
    Reset(MiuixFamily.Reset),
    RotateLeft(MiuixFamily.RotateLeft),
    ScreenMirroring(MiuixFamily.ScreenMirroring),
    Search(MiuixFamily.Search),
    SearchDevice(MiuixFamily.SearchDevice),
    Send(MiuixFamily.Send),
    Settings(MiuixFamily.Settings),
    Tune(MiuixFamily.Tune),
    Undo(MiuixFamily.Undo),
    Unlock(MiuixFamily.Unlock),
    VolumeOff(MiuixFamily.VolumeOff),
    VolumeUp(MiuixFamily.VolumeUp),
    Share(MiuixFamily.Share, { MiuixFamily.Share.at(IconWeightBand.Medium) }),
    ArrowRight(MiuixFamily.ChevronForward, { basicArrowRight }),
    SearchCleanup(MiuixFamily.Clear, { basicSearchCleanup }, { basicSearchCleanup });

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
                mappingOf(source)?.weightedIcon(band) ?: source
            }
        }
    }
}
