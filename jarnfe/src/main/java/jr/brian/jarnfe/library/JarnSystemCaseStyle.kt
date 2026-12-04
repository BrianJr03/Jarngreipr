package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import jr.brian.core.ui.theme.jarnContrastRatio

/** A spine's title must read at least this well. */
internal const val JARN_CASE_TEXT_CONTRAST = 4.5

/** A band's logo or short name counts as a large graphic, so it reads at this lower bar. */
internal const val JARN_CASE_BAND_CONTRAST = 3.0

/** Longest short name a band shows, so it fits across a narrow spine. */
internal const val JARN_CASE_SHORT_MAX = 6

internal val JarnCaseLight = Color(0xFFFFFFFF)
internal val JarnCaseDark = Color(0xFF0A0908)

/** A translucent case shows this much of its plastic over the cover behind it. */
internal const val JARN_TRANSLUCENT_PLASTIC = 0.72f

private const val UNKNOWN_SATURATION = 0.5f
private const val UNKNOWN_LIGHTNESS = 0.42f

/** What a system's retail case is made of, which decides how its spine's body looks. */
internal enum class JarnCaseBody {
    /** Solid plastic: the body is the plastic colour. */
    Opaque,

    /** Tinted plastic over the cover: mostly plastic, a little of the cover. */
    Translucent,

    /** Clear plastic: the cover shows through whole, with a sheen and a pale outline. */
    Clear,

    /** A printed box: the cover colour, matte, with dark edges. */
    Cardboard,
}

/**
 * A system's North American retail case at spine size. [body] says what it is made of, [plastic]
 * its plastic colour (for a clear case, the lid's tint; null for a printed box), [band] and [text]
 * the band at the top of the spine, and [short] the name shown when there is no logo, or always
 * when [prefersShort] (a logo too thin to read at spine size). [bandScale] grows the band (Switch 2
 * prints a much taller one) and [trayEdge] is a jewel case's dark tray seen along the spine.
 */
@Immutable
internal data class JarnSystemCase(
    val body: JarnCaseBody,
    val plastic: Color?,
    val band: Color,
    val text: Color,
    val short: String,
    val prefersShort: Boolean = false,
    val bandScale: Float = 1f,
    val trayEdge: Color? = null,
)

private fun case(
    body: JarnCaseBody,
    plastic: Long?,
    band: Long,
    text: Long,
    short: String,
    prefersShort: Boolean = false,
    bandScale: Float = 1f,
    trayEdge: Long? = null,
) = JarnSystemCase(body, plastic?.let(::Color), Color(band), Color(text), short, prefersShort, bandScale, trayEdge?.let(::Color))

private const val WHITE = 0xFFFFFFFF
private const val BLACK = 0xFF000000
private const val DARK = 0xFF0A0908
private const val TRAY = 0xFF111111
private const val CLEAR_LID = 0xFFE8EEF2

/**
 * Talanah's real-case table (North American retail; hex values are visual estimates). Aliases
 * share a row. Provisional, to check against real boxes: n64, gb, gbc, gba band, nds band, psvita
 * band, xbox band, virtualboy, pokemini, segacd, saturn size, gamegear, neogeo band, pcengine, 3do,
 * atari*, wonderswan, c64, amiga.
 */
private val JarnSystemCases: Map<String, JarnSystemCase> = buildMap {
    fun put(ids: List<String>, case: JarnSystemCase) = ids.forEach { put(it, case) }
    put("ps2", case(JarnCaseBody.Opaque, 0xFF141414, BLACK, WHITE, "PS2"))
    put("ps3", case(JarnCaseBody.Translucent, 0xFFE6ECF0, BLACK, WHITE, "PS3", prefersShort = true))
    put("psp", case(JarnCaseBody.Clear, 0xFFEEF2F5, BLACK, WHITE, "PSP"))
    put(listOf("psx", "ps1"), case(JarnCaseBody.Clear, CLEAR_LID, BLACK, WHITE, "PS1", trayEdge = TRAY))
    put("psvita", case(JarnCaseBody.Translucent, 0xFF4A8FD6, 0xFF003791, WHITE, "VITA"))
    put("xbox", case(JarnCaseBody.Opaque, 0xFF3B7A2A, 0xFF2F6B1E, WHITE, "XBOX"))
    put("xbox360", case(JarnCaseBody.Translucent, 0xFF4FA83D, 0xFFF2F2F2, 0xFF3F8F22, "360"))
    put(listOf("gc", "gamecube"), case(JarnCaseBody.Opaque, 0xFF141414, BLACK, WHITE, "GC"))
    put("wii", case(JarnCaseBody.Opaque, 0xFFF4F4F4, 0xFFD9D9D9, 0xFF6E6E6E, "Wii"))
    put("wiiu", case(JarnCaseBody.Opaque, 0xFF0095DA, 0xFF0086C8, WHITE, "Wii U"))
    put("switch", case(JarnCaseBody.Clear, 0xFFEDEFF1, 0xFFE60012, WHITE, "Switch"))
    put("switch2", case(JarnCaseBody.Translucent, 0xFFD4001C, 0xFFE60012, WHITE, "NS2", bandScale = 1.6f))
    put("nds", case(JarnCaseBody.Opaque, 0xFF1A1A1A, 0xFFE8E8E8, BLACK, "DS"))
    put(listOf("3ds", "n3ds"), case(JarnCaseBody.Opaque, 0xFFF5F5F5, WHITE, 0xFFCE181E, "3DS"))
    put("gb", case(JarnCaseBody.Cardboard, null, 0xFF2B2B8C, WHITE, "GB"))
    put("gbc", case(JarnCaseBody.Cardboard, null, BLACK, WHITE, "GBC"))
    put("gba", case(JarnCaseBody.Cardboard, null, 0xFF2E2A86, WHITE, "GBA"))
    put("nes", case(JarnCaseBody.Cardboard, null, BLACK, WHITE, "NES"))
    put("snes", case(JarnCaseBody.Cardboard, null, 0xFF3C3C3C, WHITE, "SNES"))
    put("n64", case(JarnCaseBody.Cardboard, null, BLACK, WHITE, "N64"))
    put(listOf("genesis", "megadrive"), case(JarnCaseBody.Opaque, 0xFF121212, 0xFFD2141E, WHITE, "MD"))
    put("mastersystem", case(JarnCaseBody.Opaque, 0xFF121212, WHITE, BLACK, "SMS"))
    put("segacd", case(JarnCaseBody.Clear, CLEAR_LID, BLACK, WHITE, "MCD", trayEdge = TRAY))
    put("saturn", case(JarnCaseBody.Clear, CLEAR_LID, BLACK, WHITE, "SAT", trayEdge = TRAY))
    put("dreamcast", case(JarnCaseBody.Clear, CLEAR_LID, WHITE, 0xFFF26722, "DC"))
    put("neogeo", case(JarnCaseBody.Opaque, 0xFF111111, BLACK, WHITE, "NEOGEO"))
    put("virtualboy", case(JarnCaseBody.Cardboard, null, BLACK, 0xFFE60012, "VB"))
    put("pokemini", case(JarnCaseBody.Cardboard, null, 0xFFFFCB05, 0xFF2A6BB0, "PMINI"))
    put("gamegear", case(JarnCaseBody.Cardboard, null, BLACK, WHITE, "GG"))
    put("pcengine", case(JarnCaseBody.Cardboard, null, BLACK, 0xFFFF6600, "PCE"))
    put("3do", case(JarnCaseBody.Cardboard, null, BLACK, WHITE, "3DO"))
    put("atari2600", case(JarnCaseBody.Cardboard, null, 0xFFC0C0C0, BLACK, "2600"))
    put("atarilynx", case(JarnCaseBody.Cardboard, null, BLACK, 0xFFFFD100, "LYNX"))
    put("atarijaguar", case(JarnCaseBody.Cardboard, null, BLACK, 0xFFE60012, "JAG"))
    put("wonderswan", case(JarnCaseBody.Cardboard, null, WHITE, BLACK, "WS"))
    put("c64", case(JarnCaseBody.Cardboard, null, 0xFF3E31A2, 0xFFA99FF0, "C64"))
    put("amiga", case(JarnCaseBody.Cardboard, null, 0xFF0055AA, WHITE, "AMIGA"))
    put(listOf("dos", "scummvm"), case(JarnCaseBody.Opaque, 0xFF2B2B2B, 0xFF3A3A3A, 0xFFC0C0C0, "DOS"))
    put(listOf("android", "androidgames"), case(JarnCaseBody.Opaque, 0xFF2E2E2E, 0xFF3DDC84, DARK, "APK"))
    put("steam", case(JarnCaseBody.Opaque, 0xFF1B2838, 0xFF2A475E, 0xFFC7D5E0, "STEAM"))
    put("arcade", case(JarnCaseBody.Opaque, 0xFF1A1A1A, BLACK, WHITE, "ARC"))
}

/** The ids with a known case, for tests and the PM's review. */
internal val jarnKnownCaseIds: Set<String> get() = JarnSystemCases.keys

/**
 * [systemId]'s case: its row in the table, or for an unknown system a printed box (the cover's
 * colour) with a band in a hue hashed from its id, white text and the id cut to
 * [JARN_CASE_SHORT_MAX]. Either way the band text is checked against the band at
 * [JARN_CASE_BAND_CONTRAST] and falls back to light or dark when it would not read.
 */
internal fun jarnSystemCase(systemId: String): JarnSystemCase {
    val id = systemId.lowercase()
    val case = JarnSystemCases[id] ?: JarnSystemCase(
        body = JarnCaseBody.Cardboard,
        plastic = null,
        band = Color.hsl(Math.floorMod(id.hashCode(), 360).toFloat(), UNKNOWN_SATURATION, UNKNOWN_LIGHTNESS),
        text = JarnCaseLight,
        short = systemId.uppercase().take(JARN_CASE_SHORT_MAX),
    )
    return case.copy(text = jarnCaseText(case.band, case.text))
}

/**
 * The title printed down a spine: a system's own spine shows its case's short name (PS3, GBA,
 * NS2), since the focused system's full name already shows above the shelf. A game keeps [full].
 */
internal fun jarnSpineTitle(full: String, case: JarnSystemCase?, forGame: Boolean): String =
    if (case != null && !forGame) case.short else full

/** [wanted] when it reads on [band] at [JARN_CASE_BAND_CONTRAST], otherwise light or dark, whichever reads better. */
internal fun jarnCaseText(band: Color, wanted: Color): Color = when {
    jarnContrastRatio(wanted, band) >= JARN_CASE_BAND_CONTRAST -> wanted
    else -> jarnLightOrDarkOn(band)
}

/** White or near-black, whichever reads better on [background]. */
internal fun jarnLightOrDarkOn(background: Color): Color =
    if (jarnContrastRatio(JarnCaseLight, background) >= jarnContrastRatio(JarnCaseDark, background)) JarnCaseLight else JarnCaseDark

/**
 * A spine's body colour for [case]: the plastic for solid plastic, plastic over a little of the
 * [cover] for translucent plastic, and the [cover] itself for a clear case or a printed box. Until
 * the cover's colour is known, a translucent case shows its plastic, a clear case its lid tint,
 * and a printed box [fallback].
 */
internal fun jarnCaseBodyColor(case: JarnSystemCase, cover: Color?, fallback: Color): Color = when (case.body) {
    JarnCaseBody.Opaque -> case.plastic ?: fallback
    JarnCaseBody.Translucent -> {
        val plastic = case.plastic ?: fallback
        cover?.let { lerp(it, plastic, JARN_TRANSLUCENT_PLASTIC) } ?: plastic
    }
    JarnCaseBody.Clear -> cover ?: case.plastic ?: fallback
    JarnCaseBody.Cardboard -> cover ?: fallback
}
