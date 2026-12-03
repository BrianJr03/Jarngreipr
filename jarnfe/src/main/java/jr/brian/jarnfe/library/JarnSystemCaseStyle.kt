package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import jr.brian.core.ui.theme.jarnContrastRatio

/** The text on a case band must read at least this well, or it falls back to light or dark. */
internal const val JARN_CASE_TEXT_CONTRAST = 4.5

/** Longest short name a band shows, so it fits across a narrow spine. */
internal const val JARN_CASE_SHORT_MAX = 6

internal val JarnCaseLight = Color(0xFFFFFFFF)
internal val JarnCaseDark = Color(0xFF0A0908)

private const val UNKNOWN_SATURATION = 0.5f
private const val UNKNOWN_LIGHTNESS = 0.42f

/**
 * How a system's real game case looks at the top of a spine: the [band] colour, the [text]
 * colour for its logo or name, and the [short] name shown when there is no logo. With
 * [prefersShort] the band shows the short name even when the system has a logo, for logos too
 * thin to read at spine size.
 */
@Immutable
internal data class JarnSystemCase(val band: Color, val text: Color, val short: String, val prefersShort: Boolean = false)

private fun case(band: Long, text: Color, short: String, prefersShort: Boolean = false) =
    JarnSystemCase(Color(band), text, short, prefersShort)

private fun case(band: Long, text: Long, short: String) = JarnSystemCase(Color(band), Color(text), short)

/** Systems in Jarn's ES-DE list that the spec's table doesn't cover, following the same approach. */
private val JarnMoreSystemCases: Map<String, JarnSystemCase> = mapOf(
    "switch2" to case(0xFFC8001E, JarnCaseLight, "NS2"),
    "psvita" to case(0xFF1F4E9A, JarnCaseLight, "VITA"),
    "segacd" to case(0xFF141414, JarnCaseLight, "MCD"),
    "mastersystem" to case(0xFF121212, 0xFFE1251B, "SMS"),
    "gamegear" to case(0xFF1A1A1A, JarnCaseLight, "GG"),
    "neogeo" to case(0xFF0E0E0E, 0xFFE0B12A, "NEOGEO"),
    "arcade" to case(0xFF1A1A1A, 0xFFF5C400, "ARC"),
    "3do" to case(0xFF101010, JarnCaseLight, "3DO"),
    "atari2600" to case(0xFF1A1A1A, JarnCaseLight, "2600"),
    "atarijaguar" to case(0xFF111111, 0xFFE1251B, "JAG"),
    "atarilynx" to case(0xFF1E1E1E, JarnCaseLight, "LYNX"),
    "wonderswan" to case(0xFF2B3A8C, JarnCaseLight, "WS"),
    "c64" to case(0xFF6B5B4B, JarnCaseLight, "C64"),
    "amiga" to case(0xFFE8E2D0, JarnCaseDark, "AMIGA"),
    "dos" to case(0xFF2A2A2A, JarnCaseLight, "DOS"),
    "pcengine" to case(0xFF151515, JarnCaseLight, "PCE"),
    "pokemini" to case(0xFFF7D02C, JarnCaseDark, "PMINI"),
    "virtualboy" to case(0xFF8B0000, JarnCaseLight, "VB"),
    "scummvm" to case(0xFF3B7A3B, JarnCaseLight, "SCUMM"),
)

/**
 * Real case colours by ES-DE system id, from Talanah's #677 spec, plus the other systems Jarn
 * knows. Aliases (genesis and megadrive, android and androidgames, 3ds and n3ds, psx and ps1, gc
 * and gamecube) share a row.
 */
private val JarnSystemCases: Map<String, JarnSystemCase> = buildMap {
    put("ps2", case(0xFF0B0B0D, JarnCaseLight, "PS2"))
    put("ps3", case(0xFF101418, JarnCaseLight, "PS3", prefersShort = true))
    put("psp", case(0xFF1A1A1C, JarnCaseLight, "PSP"))
    case(0xFF121212, JarnCaseLight, "PS1").let { put("psx", it); put("ps1", it) }
    put("xbox", case(0xFF1C1C1C, 0xFF7CC242, "XBOX"))
    put("xbox360", case(0xFF5DC21E, JarnCaseDark, "360"))
    case(0xFF2B2340, JarnCaseLight, "GC").let { put("gc", it); put("gamecube", it) }
    put("wii", case(0xFFF2F2F2, JarnCaseDark, "Wii"))
    put("wiiu", case(0xFF0094D8, JarnCaseLight, "Wii U"))
    put("switch", case(0xFFE60012, JarnCaseLight, "Switch"))
    put("saturn", case(0xFF1C1C1C, JarnCaseLight, "SAT"))
    put("steam", case(0xFF171A21, 0xFF66C0F4, "STEAM"))
    put("n64", case(0xFF1E1E22, JarnCaseLight, "N64"))
    put("nds", case(0xFFE6E6E8, JarnCaseDark, "DS"))
    case(0xFFF0F0F0, 0xFFC8102E, "3DS").let { put("3ds", it); put("n3ds", it) }
    put("gba", case(0xFF4B2D84, JarnCaseLight, "GBA"))
    put("gb", case(0xFF9A9EA6, JarnCaseDark, "GB"))
    put("gbc", case(0xFFF3C300, JarnCaseDark, "GBC"))
    put("snes", case(0xFF6E6E78, JarnCaseLight, "SNES"))
    put("nes", case(0xFF141414, 0xFFE1251B, "NES"))
    case(0xFF111111, 0xFFE1251B, "MD").let { put("genesis", it); put("megadrive", it) }
    put("dreamcast", case(0xFFF5F5F5, 0xFFF26B21, "DC"))
    case(0xFF3DDC84, JarnCaseDark, "APK").let { put("android", it); put("androidgames", it) }
    putAll(JarnMoreSystemCases)
}

/** The ids with a known case, for tests and the PM's review. */
internal val jarnKnownCaseIds: Set<String> get() = JarnSystemCases.keys

/**
 * [systemId]'s case: its row in the table, or for an unknown system a band in a hue hashed from
 * its id with white text and the id cut to [JARN_CASE_SHORT_MAX] as its name. Either way the text
 * colour is checked against the band and falls back to light or dark when it would not read.
 */
internal fun jarnSystemCase(systemId: String): JarnSystemCase {
    val case = JarnSystemCases[systemId.lowercase()] ?: JarnSystemCase(
        band = Color.hsl(Math.floorMod(systemId.lowercase().hashCode(), 360).toFloat(), UNKNOWN_SATURATION, UNKNOWN_LIGHTNESS),
        text = JarnCaseLight,
        short = systemId.uppercase().take(JARN_CASE_SHORT_MAX),
    )
    return case.copy(text = jarnCaseText(case.band, case.text))
}

/** [wanted] when it reads on [band] at [JARN_CASE_TEXT_CONTRAST], otherwise light or dark, whichever reads better. */
internal fun jarnCaseText(band: Color, wanted: Color): Color = when {
    jarnContrastRatio(wanted, band) >= JARN_CASE_TEXT_CONTRAST -> wanted
    jarnContrastRatio(JarnCaseLight, band) >= jarnContrastRatio(JarnCaseDark, band) -> JarnCaseLight
    else -> JarnCaseDark
}
