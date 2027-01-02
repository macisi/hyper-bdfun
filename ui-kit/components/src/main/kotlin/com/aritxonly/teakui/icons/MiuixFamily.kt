package com.aritxonly.teakui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

internal enum class IconWeightBand(val weight: Int, val symbolWeight: Float) {
    Light(300, SymbolWeights.Light),
    Normal(350, SymbolWeights.Normal),
    Regular(400, SymbolWeights.Regular),
    Medium(500, SymbolWeights.Medium),
    Demibold(600, SymbolWeights.Demibold);

    companion object {
        fun nearest(weight: Int): IconWeightBand {
            require(weight in 1..1000) { "Icon weight must be in 1..1000" }
            return entries.minBy { kotlin.math.abs(it.weight - weight) }
        }
    }
}

internal enum class MiuixFamily(
    private val symbol: () -> VariableSymbol,
) {
    Add({ MiuixIcons.Symbol.Add }),
    Album({ MiuixIcons.Symbol.SmartAlbum }),
    All({ MiuixIcons.Symbol.All }),
    Background({ MiuixIcons.Symbol.Background }),
    BankCards({ MiuixIcons.Symbol.BankCard }),
    Blocklist({ MiuixIcons.Symbol.Blocklist }),
    ChevronBackward({ MiuixIcons.Symbol.ChevronBackward }),
    ChevronForward({ MiuixIcons.Symbol.ChevronForward }),
    Clear({ MiuixIcons.Symbol.Clear }),
    Close({ MiuixIcons.Symbol.Close }),
    Community({ MiuixIcons.Symbol.Community }),
    ContactsBook({ MiuixIcons.Symbol.ContactsCircle }),
    ContactsCircle({ MiuixIcons.Symbol.ContactsCircle }),
    Copy({ MiuixIcons.Symbol.Copy }),
    Delete({ MiuixIcons.Symbol.Delete }),
    Download({ MiuixIcons.Symbol.Download }),
    ExpandMore({ MiuixIcons.Symbol.ExpandMore }),
    Favorites({ MiuixIcons.Symbol.Favorites }),
    Filter({ MiuixIcons.Symbol.Filter }),
    Folder({ MiuixIcons.Symbol.Folder }),
    Home({ MiuixIcons.Symbol.HomeFill }),
    Image({ MiuixIcons.Symbol.Image }),
    Info({ MiuixIcons.Symbol.Info }),
    Link({ MiuixIcons.Symbol.Link }),
    Lock({ MiuixIcons.Symbol.Lock }),
    Messages({ MiuixIcons.Symbol.Messages }),
    More({ MiuixIcons.Symbol.More }),
    Ok({ MiuixIcons.Symbol.Ok }),
    Phone({ MiuixIcons.Symbol.Phone }),
    Play({ MiuixIcons.Symbol.Play }),
    Playlist({ MiuixIcons.Symbol.Playlist }),
    Promotions({ MiuixIcons.Symbol.Promotions }),
    Recent({ MiuixIcons.Symbol.Clock }),
    Refresh({ MiuixIcons.Symbol.Refresh }),
    Reply({ MiuixIcons.Symbol.Messages }),
    Report({ MiuixIcons.Symbol.Report }),
    Reset({ MiuixIcons.Symbol.Reset }),
    RotateLeft({ MiuixIcons.Symbol.RotateLeft }),
    ScreenMirroring({ MiuixIcons.Symbol.ScreenMirroring }),
    Search({ MiuixIcons.Symbol.Search }),
    SearchDevice({ MiuixIcons.Symbol.SearchDevice }),
    Send({ MiuixIcons.Symbol.Send }),
    Settings({ MiuixIcons.Symbol.Settings }),
    Share({ MiuixIcons.Symbol.Share }),
    Tune({ MiuixIcons.Symbol.Tune }),
    Undo({ MiuixIcons.Symbol.Undo }),
    Unlock({ MiuixIcons.Symbol.Unlock }),
    VolumeOff({ MiuixIcons.Symbol.VolumeOff }),
    VolumeUp({ MiuixIcons.Symbol.VolumeUp });

    private val vectors = Array<ImageVector?>(IconWeightBand.entries.size) { null }

    fun at(band: IconWeightBand): ImageVector = synchronized(vectors) {
        vectors[band.ordinal] ?: symbol().toImageVector(weight = band.symbolWeight)
            .withSemanticName("${name}.${band.name}")
            .also { vectors[band.ordinal] = it }
    }

    fun owns(vector: ImageVector): Boolean {
        val suffix = vector.name.substringAfter('.', "")
        val band = IconWeightBand.entries.firstOrNull { it.name == suffix } ?: return false
        return vector === at(band)
    }
}
