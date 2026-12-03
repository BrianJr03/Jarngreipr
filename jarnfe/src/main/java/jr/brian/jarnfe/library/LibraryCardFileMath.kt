package jr.brian.jarnfe.library

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/*
 * Card File geometry, from Talanah's approved design and sizing rules. Lengths are in dp. The front
 * card fits the list box's width first, the strips behind it stay a fixed height whatever the
 * screen, and the drum sits at the box's top left with the side panel beside it.
 */

/** Cards composed at once. Only the visible range is shown, and it never needs more than this. */
internal const val CARD_FILE_POOL = 14

/** A theme's default for the most strips behind the front card; the box's height may allow fewer. */
internal const val CARD_FILE_BEHIND = 7

/** Cards kept composed past each end of what shows, so one can flip in or out instead of popping. */
private const val CARD_FILE_SPARE = 2

/** The most cards a theme can show behind the front one and still fit the pool. */
internal const val CARD_FILE_MAX_BEHIND = CARD_FILE_POOL - 2 * CARD_FILE_SPARE - 1

/** A theme's behind count, kept to what the pool can show. */
internal fun cardFileBehind(requested: Int): Int = requested.coerceIn(1, CARD_FILE_MAX_BEHIND)

/** How much of each card behind shows above the one in front of it. Never scaled. */
internal const val CARD_FILE_STRIP = 24f

/** A letter tab's height, rising above its card's top edge. */
internal const val CARD_FILE_TAB_HEIGHT = 22f

/** The front card's title header. */
internal const val CARD_FILE_HEADER = 34f

private const val CARD_FILE_WIDTH_SHARE = 0.92f
private const val CARD_FILE_MAX_WIDTH = 460f
private const val CARD_FILE_HEIGHT_RATIO = 0.47f
private const val CARD_FILE_MIN_HEIGHT = 120f
private const val CARD_FILE_MIN_STRIPS = 2
private const val CARD_FILE_MAX_STRIPS = 6
private const val CARD_FILE_SIDE_GAP = 32f

private const val CARD_FILE_BEHIND_TILT = 7f
private const val CARD_FILE_DIM_STEP = 0.11f
private const val CARD_FILE_DIM_MAX = 0.6f
private const val CARD_FILE_RING_REACH = 0.45f

/** A card flipping forward falls, comes closer and turns over, in shares of the card's height. */
private const val CARD_FILE_FALL = 120f / 196f
private const val CARD_FILE_FALL_DEPTH = 40f / 196f
private const val CARD_FILE_FALL_TILT = 75f
private const val CARD_FILE_FALL_DIM = 0.45f
private const val CARD_FILE_FALL_FADE_START = 0.2f
private const val CARD_FILE_FALL_FADE_LENGTH = 0.5f
private const val CARD_FILE_REDUCED_HIDE = 0.5f

/** The design's perspective, as a share of the card's height (900 over 196 in the design). */
private const val CARD_FILE_PERSPECTIVE = 900f / 196f

/** A camera distance of one is 72 pixels away (one inch at Skia's 72 dpi). */
private const val CARD_FILE_CAMERA_UNIT_PX = 72f

/** The design's tab columns, in shares of the card's width (196, 52 and 46 of 420). */
private const val CARD_FILE_TAB_FIRST_X = 196f / 420f
private const val CARD_FILE_TAB_PITCH = 52f / 420f
private const val CARD_FILE_TAB_WIDTH = 46f / 420f
private const val CARD_FILE_TAB_MIN_WIDTH = 32f
private const val CARD_FILE_TAB_COLUMNS = 4

/**
 * Where the card file sits in its box: the front card [cardWidth] by [cardHeight] with its top at
 * [cardTop], [strips] cards readable behind it, and the side panel from [sideLeft] across, its
 * top at [sideTop] (the topmost strip's).
 */
internal data class CardFileLayout(
    val cardWidth: Float,
    val cardHeight: Float,
    val strips: Int,
    val cardTop: Float,
    val sideLeft: Float,
    val sideTop: Float,
) {
    /** From the box's top to the front card's bottom. */
    val drumHeight: Float get() = cardTop + cardHeight

    /** Cards drawn behind the front one: every strip, and one more fading in as the drum turns. */
    val behind: Int get() = strips + 1
}

/**
 * Lays the card file out in a [boxWidth] by [boxHeight] box. The front card takes the width first
 * (0.92 of the box, at most 460dp) at 0.47 of that tall. As many 24dp strips as fit go behind it,
 * 2 to 6 and at most the theme's [behindMax]; when even 2 don't fit the card gets shorter, down to
 * 120dp, before the strips go.
 */
internal fun cardFileLayout(boxWidth: Float, boxHeight: Float, behindMax: Int = CARD_FILE_BEHIND): CardFileLayout {
    val width = minOf(boxWidth * CARD_FILE_WIDTH_SHARE, CARD_FILE_MAX_WIDTH).coerceAtLeast(0f)
    val room = boxHeight - CARD_FILE_TAB_HEIGHT
    var height = width * CARD_FILE_HEIGHT_RATIO
    if (room - height < CARD_FILE_MIN_STRIPS * CARD_FILE_STRIP) {
        height = minOf(height, maxOf(CARD_FILE_MIN_HEIGHT, room - CARD_FILE_MIN_STRIPS * CARD_FILE_STRIP))
    }
    val fit = ((room - height) / CARD_FILE_STRIP).toInt().coerceIn(CARD_FILE_MIN_STRIPS, CARD_FILE_MAX_STRIPS)
    val strips = minOf(fit, behindMax.coerceAtLeast(1))
    return CardFileLayout(
        cardWidth = width,
        cardHeight = height,
        strips = strips,
        cardTop = CARD_FILE_TAB_HEIGHT + strips * CARD_FILE_STRIP,
        sideLeft = width + CARD_FILE_SIDE_GAP,
        sideTop = CARD_FILE_TAB_HEIGHT,
    )
}

private const val CARD_FILE_RAIL_WIDTH = 28f
private const val CARD_FILE_RAIL_GAP = 16f

/** A side panel narrower than this drops its rail first, keeping the letter. */
private const val CARD_FILE_RAIL_ROOM = 150f

/** A box beside the drum, [left] across, [width] wide and [height] tall from the topmost strip. */
internal data class CardFileSideBox(val left: Float, val width: Float, val height: Float)

/** What sits beside the drum: the side [panel] and the A to Z [rail], each null when there is no room or no use. */
internal data class CardFileSide(val panel: CardFileSideBox?, val rail: CardFileSideBox?)

/**
 * The space right of the drum in a [boxWidth] box, from [CardFileLayout.sideLeft] across: the side
 * panel, and the A to Z rail at its right edge when [rail] (a list jumping by letter). Both run
 * from the topmost strip to the front card's bottom. A panel under 150dp drops the rail first and
 * keeps the letter column; with no room at all there is no panel.
 */
internal fun cardFileSide(boxWidth: Float, layout: CardFileLayout, rail: Boolean): CardFileSide {
    val height = layout.drumHeight - layout.sideTop
    val width = boxWidth - layout.sideLeft
    if (width <= 0f) return CardFileSide(null, null)
    val railBox = CardFileSideBox(boxWidth - CARD_FILE_RAIL_WIDTH, CARD_FILE_RAIL_WIDTH, height)
        .takeIf { rail && width >= CARD_FILE_RAIL_ROOM }
    val columnRight = railBox?.let { it.left - CARD_FILE_RAIL_GAP } ?: boxWidth
    return CardFileSide(CardFileSideBox(layout.sideLeft, columnRight - layout.sideLeft, height), railBox)
}

/** Letter jumps further than this many cards spin instead of gliding. */
internal const val CARD_FILE_SPIN_FROM = 10

/**
 * The most cards a spin turns through. A letter can hold hundreds of games, so a longer spin
 * starts this many cards before its target instead of blurring through all of them.
 */
internal const val CARD_FILE_SPIN_MAX_STEPS = 60

private const val CARD_FILE_IDLE_BOB = 2.5f
private const val CARD_FILE_IDLE_TILT = 0.8f
internal const val CARD_FILE_IDLE_BOB_PERIOD_MS = 1800f
/** The sway turns one radian per this many milliseconds, slower than the bob and out of step with it. */
private const val CARD_FILE_IDLE_TILT_RADIAN_MS = 2600f
private const val CARD_FILE_IDLE_TILT_PHASE = 0.9f

/** What the A to Z strip lists, "#" first, as the Name sort orders titles that start with no letter. */
internal val CardFileRailLetters: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }

/**
 * Where one card sits [distance] cards from the drum's position, positive meaning behind it. [lift]
 * moves it up (negative) or down in dp, [depth] toward the viewer in dp, and [rotationX] turns it,
 * around its top edge, or its bottom edge while [pivotBottom] (a card flipping forward). [dim]
 * shades it toward the background and [ring] is how strongly its focus ring shows.
 */
internal data class CardFileSlot(
    val lift: Float,
    val depth: Float,
    val rotationX: Float,
    val pivotBottom: Boolean,
    val alpha: Float,
    val dim: Float,
    val ring: Float,
)

/**
 * The card [distance] from the drum's position on a drum of [cardHeight] dp cards with [behind]
 * cards drawn behind. Cards behind step up one strip each, unscaled, so their titles keep their
 * size. Reduced motion only stacks the cards, whole strips apart, and drops a passed card instead
 * of flipping it. [idle] (0 to 1) with [nowMs] gently bobs the front card and sways the ones
 * behind; [index] keeps their sway apart.
 */
internal fun cardFileSlot(
    distance: Float,
    reduced: Boolean,
    cardHeight: Float = CARD_FILE_MAX_WIDTH * CARD_FILE_HEIGHT_RATIO,
    idle: Float = 0f,
    nowMs: Float = 0f,
    index: Int = 0,
    behind: Int = CARD_FILE_BEHIND,
): CardFileSlot {
    if (distance >= 0f) {
        val ring = smoothStep(1f - distance / CARD_FILE_RING_REACH)
        val dim = (distance * CARD_FILE_DIM_STEP).coerceIn(0f, CARD_FILE_DIM_MAX)
        val alpha = if (distance > behind - 1) (behind - distance).coerceIn(0f, 1f) else 1f
        if (reduced) {
            return CardFileSlot(-CARD_FILE_STRIP * distance.roundToInt(), 0f, 0f, false, alpha, dim, ring)
        }
        val near = min(distance, 1f)
        val bob = idle * CARD_FILE_IDLE_BOB * (1f - distance).coerceIn(0f, 1f) * wave(nowMs, CARD_FILE_IDLE_BOB_PERIOD_MS)
        val sway = idle * CARD_FILE_IDLE_TILT * near * sin(nowMs / CARD_FILE_IDLE_TILT_RADIAN_MS + index * CARD_FILE_IDLE_TILT_PHASE)
        return CardFileSlot(
            lift = -CARD_FILE_STRIP * distance - bob,
            depth = 0f,
            rotationX = near * CARD_FILE_BEHIND_TILT + sway,
            pivotBottom = false,
            alpha = alpha,
            dim = dim,
            ring = ring,
        )
    }
    val passed = min(1f, -distance)
    val ring = smoothStep(1f - passed / CARD_FILE_RING_REACH)
    val dim = passed * CARD_FILE_FALL_DIM
    if (reduced) {
        return CardFileSlot(0f, 0f, 0f, true, if (distance < -CARD_FILE_REDUCED_HIDE) 0f else 1f, dim, ring)
    }
    return CardFileSlot(
        lift = passed * CARD_FILE_FALL * cardHeight,
        depth = passed * CARD_FILE_FALL_DEPTH * cardHeight,
        rotationX = -passed * CARD_FILE_FALL_TILT,
        pivotBottom = true,
        alpha = 1f - smoothStep((passed - CARD_FILE_FALL_FADE_START) / CARD_FILE_FALL_FADE_LENGTH),
        dim = dim,
        ring = ring,
    )
}

/** How much a card [depth] dp toward the viewer grows on a drum of [cardHeight] dp cards. */
internal fun cardFileDepthScale(depth: Float, cardHeight: Float): Float {
    val perspective = CARD_FILE_PERSPECTIVE * cardHeight
    return if (perspective <= depth) 1f else perspective / (perspective - depth)
}

/** The layer camera distance that gives a [cardHeightPx] card's flip the design's perspective. */
internal fun cardFileCameraDistance(cardHeightPx: Float): Float =
    (CARD_FILE_PERSPECTIVE * cardHeightPx / CARD_FILE_CAMERA_UNIT_PX).coerceAtLeast(1f)

/** The cards worth composing with the drum at [position], from the one flipping away to the last one fading in. */
internal fun cardFileVisibleRange(position: Float, count: Int, behind: Int = CARD_FILE_BEHIND): IntRange {
    if (count <= 0) return IntRange.EMPTY
    val front = position.roundToInt()
    return maxOf(0, front - CARD_FILE_SPARE)..minOf(count - 1, front + cardFileBehind(behind) + CARD_FILE_SPARE)
}

/** The item pool slot [slot] shows with the drum at [position], or null when it rests. Each index keeps one slot. */
internal fun cardFilePoolIndex(slot: Int, position: Float, count: Int, behind: Int = CARD_FILE_BEHIND): Int? =
    cardFileVisibleRange(position, count, behind).firstOrNull { Math.floorMod(it, CARD_FILE_POOL) == slot }

/** One card along, stopping at the ends. */
internal fun cardFileStep(index: Int, delta: Int, count: Int): Int =
    if (count <= 0) 0 else (index + delta).coerceIn(0, count - 1)

/** Up on the first card leaves the drum, so the tabs above stay in reach. */
internal fun cardFileLeavesUp(index: Int, delta: Int): Boolean = delta < 0 && index <= 0

/** Whether a move of [distance] cards is a spin (listSpin) rather than a jump (listJump). */
internal fun cardFileSpins(distance: Int): Boolean = abs(distance) > CARD_FILE_SPIN_FROM

/** Where a move from [from] to [to] starts turning: [maxSteps] cards short of [to] when it is further than that. */
internal fun cardFileJumpStart(from: Int, to: Int, maxSteps: Int = CARD_FILE_SPIN_MAX_STEPS): Int {
    val distance = to - from
    return if (abs(distance) <= maxSteps) from else to - distance.sign * maxSteps
}

/** Which of the tab columns across the card tops a letter's tab sits in, "A" in the first. */
internal fun cardFileTabColumn(letter: String): Int {
    val rail = CardFileRailLetters.indexOf(letter).coerceAtLeast(0)
    return Math.floorMod(rail - 1, CARD_FILE_TAB_COLUMNS)
}

/** A tab's left edge across a [cardWidth] card, in the same unit. */
internal fun cardFileTabX(letter: String, cardWidth: Float): Float =
    cardWidth * (CARD_FILE_TAB_FIRST_X + cardFileTabColumn(letter) * CARD_FILE_TAB_PITCH)

/** A tab's width on a [cardWidth] dp card. */
internal fun cardFileTabWidth(cardWidth: Float): Float = maxOf(cardWidth * CARD_FILE_TAB_WIDTH, CARD_FILE_TAB_MIN_WIDTH)

/** How wide a title strip behind the front card can be before the tabs on the card in front cover it. */
internal fun cardFileStripTitleWidth(cardWidth: Float): Float =
    (cardWidth * CARD_FILE_TAB_FIRST_X - CARD_FILE_INSET - CARD_FILE_TITLE_GAP).coerceAtLeast(0f)

private const val CARD_FILE_TITLE_GAP = 8f

/** The rail row a letter group sits on, "#" for anything not on the rail. */
internal fun cardFileRailIndex(letter: String): Int = CardFileRailLetters.indexOf(letter).coerceAtLeast(0)

/**
 * The letter groups of a list, read once: each item's [groups] entry, which items start a group
 * (and so carry a tab), and how many items each letter holds.
 */
internal class CardFileLetters(val groups: List<String>) {
    val counts: Map<String, Int> = groups.groupingBy { it }.eachCount()

    fun startsGroup(index: Int): Boolean = index in groups.indices && (index == 0 || groups[index - 1] != groups[index])

    fun has(letter: String): Boolean = letter in counts
}

internal const val CARD_FILE_INSET = 16f
internal const val CARD_FILE_BODY_PAD = 10f
private const val CARD_FILE_COVER_ASPECT = 104f / 140f

/** A wide art slot leaves the text column at least this wide. */
private const val CARD_FILE_MIN_TEXT_WIDTH = 120f

/** A card narrower than this drops its blurb. */
private const val CARD_FILE_ROOMY_WIDTH = 360f

/** Whether a [cardWidth] dp card is too narrow for its blurb. */
internal fun cardFileNarrow(cardWidth: Float): Boolean = cardWidth < CARD_FILE_ROOMY_WIDTH

/** The art slot in a card's body, [width] by [height] dp, with the text column starting at [textLeft]. */
internal data class CardFileArtSlot(val width: Float, val height: Float, val textLeft: Float)

/**
 * The art slot for art shaped [aspect] (width over height) in a [cardWidth] by [bodyHeight] body.
 * Tall or square art keeps the cover slot, the body's height less padding, and fits inside it.
 * Wide art gets a slot as wide as the aspect asks at that height and the text moves right; it
 * narrows (and shortens) only to leave the text room.
 */
internal fun cardFileArtSlot(aspect: Float?, cardWidth: Float, bodyHeight: Float): CardFileArtSlot {
    val height = (bodyHeight - CARD_FILE_BODY_PAD * 2).coerceAtLeast(0f)
    val widest = (cardWidth - CARD_FILE_INSET * 3 - CARD_FILE_MIN_TEXT_WIDTH).coerceAtLeast(0f)
    if (aspect == null || aspect <= 1f) {
        val width = minOf(height * CARD_FILE_COVER_ASPECT, widest)
        return CardFileArtSlot(width, height, CARD_FILE_INSET * 2 + width)
    }
    val width = minOf(height * aspect, widest)
    return CardFileArtSlot(width, width / aspect, CARD_FILE_INSET * 2 + width)
}

/** Where the progress bar fills to, 0 to 1, with the drum at [position] of [count] cards. */
internal fun cardFileProgress(position: Float, count: Int): Float =
    if (count <= 0) 0f else ((position + 1f) / count).coerceIn(0f, 1f)

/** The card number the position line shows, 1 based. */
internal fun cardFileShownNumber(position: Float, count: Int): Int =
    if (count <= 0) 0 else position.roundToInt().coerceIn(0, count - 1) + 1

private fun smoothStep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun wave(nowMs: Float, periodMs: Float): Float = sin(nowMs / periodMs * 2f * PI.toFloat())
