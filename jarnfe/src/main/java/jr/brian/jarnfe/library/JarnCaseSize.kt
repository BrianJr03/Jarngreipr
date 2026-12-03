package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable

/**
 * One item's size on the shelf, in design units: its resting [spine] width, its [height] (the
 * spine's and the turned-out cover's, all standing on one baseline) and its turned-out [cover]
 * width.
 */
@Immutable
internal data class StacksItemSize(
    val spine: Float,
    val height: Float = STACKS_COVER_HEIGHT,
    val cover: Float = STACKS_COVER,
)

/** Every item the same: the shape's spine and the full cover slot. */
internal fun StacksShape.uniformSize(): StacksItemSize = StacksItemSize(spine)

/** A retail case's size in millimetres, as it stands on a shelf: [height], face [width], spine [thickness]. */
@Immutable
internal data class JarnCaseSize(val height: Float, val width: Float, val thickness: Float)

/** The Thor games cover slot the case scale is set against: a DVD case fills it. */
internal const val JARN_CASE_SLOT_HEIGHT_DP = 195f
private const val DVD_HEIGHT_MM = 190f
private const val CASE_MIN_HEIGHT_DP = 96f
private const val CASE_MIN_SPINE_DP = 22f
private const val CASE_MAX_SPINE_DP = 48f
private const val CASE_SPINE_BASE_MM = 10f
private const val CASE_SPINE_DP_PER_MM = 1.1f

/** A turned-out cover is never wider than this, in dp at the Thor scale (1.4 times the 136dp slot). */
private const val CASE_MAX_COVER_DP = 1.4f * 136f

private val DvdCase = JarnCaseSize(190f, 135f, 14f)
private val JewelCase = JarnCaseSize(125f, 142f, 10.4f)
private val CardCase = JarnCaseSize(170f, 104f, 10f)
private val HandheldBox = JarnCaseSize(125f, 125f, 23f)
private val MegaBox = JarnCaseSize(181f, 129f, 23f)
private val LongBox = JarnCaseSize(280f, 142f, 24f)
private val LandscapeBox = JarnCaseSize(127f, 178f, 32f)
private val BigBox = JarnCaseSize(200f, 150f, 50f)

/**
 * North American retail case sizes by system id (see the real-case reference). Landscape boxes
 * (SNES, N64, Jaguar) stand on their long edge, so their spine is the short side and their cover
 * turns out wide. Systems with no packaging, and unknown ones, take a DVD case.
 */
private val JarnCaseSizes: Map<String, JarnCaseSize> = buildMap {
    fun put(ids: List<String>, size: JarnCaseSize) = ids.forEach { put(it, size) }
    put(listOf("ps2", "xbox", "xbox360", "gc", "gamecube", "wii", "wiiu"), DvdCase)
    put("ps3", JarnCaseSize(171.5f, 135f, 13f))
    put("psp", JarnCaseSize(168f, 99f, 14f))
    put(listOf("psx", "ps1", "dreamcast"), JewelCase)
    put("psvita", JarnCaseSize(135f, 105f, 12f))
    put(listOf("switch", "switch2"), CardCase)
    put("nds", JarnCaseSize(135f, 122f, 15f))
    put(listOf("3ds", "n3ds"), JarnCaseSize(135f, 122f, 12f))
    put(listOf("gb", "gbc", "gba"), HandheldBox)
    put("nes", JarnCaseSize(181f, 129f, 25f))
    put(listOf("snes", "n64", "atarijaguar"), LandscapeBox)
    put(listOf("genesis", "megadrive", "mastersystem"), MegaBox)
    put(listOf("segacd", "saturn"), LongBox)
    put("neogeo", JarnCaseSize(222f, 171f, 44f))
    put("virtualboy", JarnCaseSize(127f, 178f, 38f))
    put("pokemini", JarnCaseSize(95f, 70f, 25f))
    put("gamegear", JarnCaseSize(135f, 100f, 30f))
    put("pcengine", JarnCaseSize(125f, 142f, 14f))
    put("3do", JarnCaseSize(305f, 152f, 25f))
    put("atari2600", JarnCaseSize(197f, 140f, 38f))
    put("atarilynx", JarnCaseSize(180f, 140f, 30f))
    put("wonderswan", JarnCaseSize(120f, 95f, 25f))
    put(listOf("c64", "amiga"), BigBox)
    put(listOf("dos", "scummvm"), JarnCaseSize(190f, 135f, 22f))
}

/** [systemId]'s retail case size, or a DVD case's. */
internal fun jarnCaseSize(systemId: String): JarnCaseSize = JarnCaseSizes[systemId.lowercase()] ?: DvdCase

/** The spine's height at the Thor scale, in dp: a DVD case fills the slot, small boxes keep a usable height. */
internal fun jarnCaseHeightDp(size: JarnCaseSize): Float =
    (size.height * JARN_CASE_SLOT_HEIGHT_DP / DVD_HEIGHT_MM).coerceIn(CASE_MIN_HEIGHT_DP, JARN_CASE_SLOT_HEIGHT_DP)

/** The spine's width at the Thor scale, in dp: a jewel case 22, a DVD 26, a Game Boy box 36, an AES 48. */
internal fun jarnCaseSpineDp(size: JarnCaseSize): Float =
    (CASE_MIN_SPINE_DP + (size.thickness - CASE_SPINE_BASE_MM) * CASE_SPINE_DP_PER_MM).coerceIn(CASE_MIN_SPINE_DP, CASE_MAX_SPINE_DP)

/** The turned-out cover's width at the Thor scale, in dp: the case's own shape at its height, capped. */
internal fun jarnCaseCoverDp(size: JarnCaseSize): Float =
    (jarnCaseHeightDp(size) * size.width / size.height).coerceAtMost(CASE_MAX_COVER_DP)

/**
 * A case's size on the shelf, in design units: the Thor dp scale mapped onto the cover slot, so a
 * DVD case is exactly the slot and every other case keeps its proportion to it on any screen.
 */
internal fun jarnCaseItemSize(size: JarnCaseSize): StacksItemSize {
    val toUnits = STACKS_COVER_HEIGHT / JARN_CASE_SLOT_HEIGHT_DP
    return StacksItemSize(
        spine = jarnCaseSpineDp(size) * toUnits,
        height = jarnCaseHeightDp(size) * toUnits,
        cover = jarnCaseCoverDp(size) * toUnits,
    )
}

/** A case band's height in dp: 40dp on a full-height spine, shorter on smaller cases but never under 28dp. */
internal fun jarnCaseBandDp(heightUnits: Float, bandScale: Float = 1f): Float =
    (STACKS_CASE_BAND_DP * heightUnits / STACKS_COVER_HEIGHT).coerceAtLeast(CASE_MIN_BAND_DP) * bandScale

private const val CASE_MIN_BAND_DP = 28f
