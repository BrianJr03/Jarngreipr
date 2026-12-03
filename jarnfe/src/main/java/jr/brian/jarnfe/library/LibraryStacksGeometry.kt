package jr.brian.jarnfe.library

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/*
 * Stacks sizes are in design units: the approved mockup's pixels on its 960 by 540 stage. The
 * renderer multiplies them by one unit, fitted to the space it gets (see [stacksUnit]).
 */

internal const val STACKS_SPINE = 30f
internal const val STACKS_COVER = 196f
internal const val STACKS_COVER_HEIGHT = 280f
internal const val STACKS_GAP = 5f

/** Extra width a pulled-out cover takes, half on each side, so its focus border clears the spines. */
internal const val STACKS_FOCUS_ROOM = 14f

/** A letter tab's height and the gap under it, in dp: tabs keep a readable size on any screen. */
internal const val STACKS_TAB_HEIGHT_DP = 16f
internal const val STACKS_TAB_GAP_DP = 1f
internal const val STACKS_CAPTION_GAP = 14f

/** Where the focused item's middle sits across the shelf, as in the mockup (302 of 960). */
internal const val STACKS_ANCHOR = 302f / 960f

/** The most of the shelf's width a pulled-out cover may take. */
internal const val STACKS_MAX_COVER_FRACTION = 0.3f

/** A letter jump further than this many items spins there instead of gliding. */
internal const val STACKS_SPIN_DISTANCE = 12

internal const val STACKS_LIFT = 6f
internal const val STACKS_BOB = 3f
internal const val STACKS_BOB_PERIOD_MS = 1800f
internal const val STACKS_FLOAT_SETTLE_MS = 180

internal const val STACKS_LEAN_DEGREES = 2.4f
private const val STACKS_LEAN_REACH = 5f
private const val STACKS_LEAN_FROM = 0.6f
private const val STACKS_SPEED_LEAN = 0.35f
private const val STACKS_MAX_SPEED_LEAN = 5f
private const val STACKS_COVER_FADE = 2.4f
private const val STACKS_SPINE_FADE = 1.8f
private const val STACKS_Z_TOP = 100f

/** Spines past the edge each side stay composed, so one can slide in instead of popping. */
private const val STACKS_EDGE_SPARE = 1

/**
 * A theme's take on the shelf: [spine] is the resting width in design units (the mockup's 30 of a
 * 196 cover), and [leanDegrees] how far a neighbour leans.
 */
internal data class StacksShape(val spine: Float = STACKS_SPINE, val leanDegrees: Float = STACKS_LEAN_DEGREES) {
    /** One spine and its gap: how far the shelf moves per item. */
    val pitch: Float get() = spine + STACKS_GAP
}

/** The narrowest a spine gets on screen, so its title stays readable on a small, dense screen. */
internal const val STACKS_MIN_SPINE_DP = 22f

/** The smallest a spine's title gets on screen. */
internal const val STACKS_MIN_TITLE_SP = 12f

/**
 * This shape with its spine at least [minSpine] design units wide, short of a whole cover. The
 * covers keep their size, so a dense screen shows fewer, readable spines rather than more slivers.
 */
internal fun StacksShape.withMinSpine(minSpine: Float): StacksShape =
    if (spine >= minSpine) this else copy(spine = minSpine.coerceAtMost(STACKS_COVER))

/**
 * The shelf fitted to a box: one design [unit] in pixels, the focused item's [anchor] in design
 * units, how many spines fit [before] and [after] it, and the [shape] with its spine widened to
 * the minimum when needed.
 */
internal data class StacksFit(val unit: Float, val anchor: Float, val before: Int, val after: Int, val shape: StacksShape)

/**
 * Fits the shelf to a [width] by [height] box, in pixels: the cover fills the height left under
 * [top] and the letter tabs' [tab] room, and over [reserve] (with the caption's gap only
 * [withCaption]), the focus sits clear of [margin], and no spine is narrower than [minSpine] pixels.
 */
internal fun stacksFit(
    width: Float,
    height: Float,
    top: Float,
    reserve: Float,
    margin: Float,
    minSpine: Float,
    shape: StacksShape,
    tab: Float = 0f,
    withCaption: Boolean = false,
): StacksFit {
    val unit = stacksUnit(width, height, top + tab, reserve, withCaption)
    if (unit <= 0f) return StacksFit(0f, 0f, 0, 0, shape)
    val anchor = stacksAnchor(width, unit, margin) / unit
    val fitted = shape.withMinSpine(minSpine / unit)
    return StacksFit(unit, anchor, stacksSpinesIn(anchor, fitted), stacksSpinesIn(width / unit - anchor, fitted), fitted)
}

/** A shape from a theme's [restWidth], the resting width over the facing cover's, and [lean] in degrees. */
internal fun stacksShape(restWidth: Float, lean: Float): StacksShape =
    StacksShape(spine = (restWidth * STACKS_COVER).coerceIn(1f, STACKS_COVER), leanDegrees = lean.coerceAtLeast(0f))

/**
 * How far a cover is pulled out of the shelf at [position], 0 for a spine to 1 facing out, with
 * every cover held back to [scale] of that (0 while a fast sweep keeps them all in).
 */
internal fun stacksPull(index: Int, position: Float, scale: Float = 1f): Float =
    smoothstep((1f - abs(index - position)).coerceAtLeast(0f)) * scale.coerceIn(0f, 1f)

/** Two steps closer together than this make a fast sweep, which keeps every cover in. */
internal const val STACKS_RAPID_MS = 200L

/** Only spines this close to the focus lean against the scroll speed; further ones stay upright. */
internal const val STACKS_SPEED_LEAN_REACH = 4f

/** The outlined letter's font, in sp. */
internal const val STACKS_LETTER_FONT_SP = 56f

/**
 * The room kept under the covers with no caption: the focused cover's border and focus scale reach
 * about 7.25dp below it at Thor sizes (see jarnFocusBorderReach), so 8dp keeps it inside the box.
 */
internal const val STACKS_NO_CAPTION_DP = 8f

/** A focused cover's tab rises to sit 4dp over the focus ring: 6dp lift, 5dp ring and gap, 4dp, 16dp tab. */
internal const val STACKS_FOCUS_TAB_RISE_DP = 31f

/** A focused cover's tab sits this far in from the cover's left edge. */
internal const val STACKS_FOCUS_TAB_INSET_DP = 8f

internal fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** An item's width along the shelf, in design units: a spine growing into a cover with room for its border. */
internal fun stacksWidth(pull: Float, shape: StacksShape = StacksShape()): Float =
    shape.spine + (STACKS_COVER - shape.spine) * pull + STACKS_FOCUS_ROOM * pull

/** The cover's horizontal scale: the spine's width when pushed in, full when facing out. */
internal fun stacksCoverScale(pull: Float, shape: StacksShape = StacksShape()): Float =
    (shape.spine + (STACKS_COVER - shape.spine) * pull) / STACKS_COVER

internal fun stacksCoverAlpha(pull: Float): Float = (pull * STACKS_COVER_FADE).coerceIn(0f, 1f)

internal fun stacksSpineAlpha(pull: Float): Float = (1f - pull * STACKS_SPINE_FADE).coerceIn(0f, 1f)

/** The dark wash over a cover still turning out, so it reads as the side of a box. */
internal fun stacksShadeAlpha(pull: Float): Float = 1f - pull

/** Nearer the focused item draws on top. */
internal fun stacksZ(index: Int, position: Float): Float = STACKS_Z_TOP - (abs(index - position) * 2f).roundToInt()

/**
 * The left edge of each item from [first] to [last], in design units across the shelf, with the
 * item at [position] centered on [anchor]. The two covers trading places always take the same
 * width together, so the spines either side slide at one steady speed, one spine per item, and
 * never wobble back while a cover turns. Only the given range is worked out, so a list of any
 * length costs the same.
 */
internal fun stacksLefts(
    position: Float,
    first: Int,
    last: Int,
    anchor: Float,
    shape: StacksShape = StacksShape(),
): FloatArray {
    if (last < first) return FloatArray(0)
    val base = floor(position).toInt()
    val fraction = position - base
    val widthAt = { index: Int -> stacksWidth(stacksPull(index, position), shape) }
    val leftOfBase = relativeLeftsFrom(base, first, last, widthAt)
    val offset = anchor - stacksWidth(1f, shape) / 2 - fraction * shape.pitch
    return FloatArray(last - first + 1) { slot ->
        val index = first + slot
        leftOfBase[slot] + offset + STACKS_FOCUS_ROOM / 2 * stacksPull(index, position)
    }
}

/** Left edges from [first] to [last] measured from [base]'s left edge, which may lie outside the range. */
private fun relativeLeftsFrom(base: Int, first: Int, last: Int, widthAt: (Int) -> Float): FloatArray {
    val lefts = FloatArray(last - first + 1)
    val start = base.coerceIn(first, last)
    var left = 0f
    for (index in base until start) left += widthAt(index) + STACKS_GAP
    for (index in base - 1 downTo start) left -= widthAt(index) + STACKS_GAP
    lefts[start - first] = left
    for (index in start + 1..last) lefts[index - first] = lefts[index - 1 - first] + widthAt(index - 1) + STACKS_GAP
    for (index in start - 1 downTo first) lefts[index - first] = lefts[index + 1 - first] - widthAt(index) - STACKS_GAP
    return lefts
}

/**
 * The items worth composing at [position]: [before] spines left of the focused item and [after]
 * right of it, plus a spare each side, kept inside the list.
 */
internal fun stacksWindow(position: Float, count: Int, before: Int, after: Int): IntRange {
    if (count <= 0) return IntRange.EMPTY
    val base = floor(position).toInt()
    val first = (base - before - STACKS_EDGE_SPARE).coerceIn(0, count - 1)
    val last = (base + 1 + after + STACKS_EDGE_SPARE).coerceIn(0, count - 1)
    return first..last
}

/** How many spines fit in [room] design units, rounded up so the edge is never left bare. */
internal fun stacksSpinesIn(room: Float, shape: StacksShape = StacksShape()): Int =
    ceil(room.coerceAtLeast(0f) / shape.pitch).toInt()

/**
 * The tilt in degrees of the item [distance] items from the focus: neighbours lean away from it,
 * less the further they are, and spines within [STACKS_SPEED_LEAN_REACH] of it lean against a
 * [velocity] (items per second) scroll, so a sweep tilts only the few layers near the focus.
 */
internal fun stacksLean(distance: Float, velocity: Float, pull: Float, degrees: Float = STACKS_LEAN_DEGREES): Float {
    val away = abs(distance)
    val rest = if (away > STACKS_LEAN_FROM) {
        distance.sign * degrees * (1f - (away - 1f) / STACKS_LEAN_REACH).coerceAtLeast(0f)
    } else {
        0f
    }
    if (away > STACKS_SPEED_LEAN_REACH) return rest
    val drag = (-velocity * STACKS_SPEED_LEAN).coerceIn(-STACKS_MAX_SPEED_LEAN, STACKS_MAX_SPEED_LEAN)
    return rest + drag * (1f - pull)
}

/** How far up an item rises, in design units: a pulled-out cover lifts, and bobs once [float] is on. */
internal fun stacksLift(pull: Float, float: Float, timeMs: Long): Float {
    val bob = sin((timeMs % STACKS_BOB_PERIOD_MS.toLong()) / STACKS_BOB_PERIOD_MS * 2f * PI.toFloat())
    return -STACKS_LIFT * pull - STACKS_BOB * bob * pull * float
}

/**
 * One design unit for a [width] by [height] shelf: the cover fits under [topMargin] (which
 * includes any letter tabs) and over [captionReserve], with the caption's gap only [withCaption],
 * and never takes more than its share of the width.
 */
internal fun stacksUnit(
    width: Float,
    height: Float,
    topMargin: Float,
    captionReserve: Float,
    withCaption: Boolean = true,
): Float {
    val tall = STACKS_COVER_HEIGHT + if (withCaption) STACKS_CAPTION_GAP else 0f
    val byHeight = (height - topMargin - captionReserve).coerceAtLeast(0f) / tall
    val byWidth = width * STACKS_MAX_COVER_FRACTION / STACKS_COVER
    return minOf(byHeight, byWidth).coerceAtLeast(0f)
}

/** Where the focused item's middle sits on a [width] wide shelf, far enough in for its cover and [margin]. */
internal fun stacksAnchor(width: Float, unit: Float, margin: Float): Float {
    val half = (STACKS_COVER + STACKS_FOCUS_ROOM) / 2 * unit
    return (width * STACKS_ANCHOR).coerceIn(margin + half, maxOf(margin + half, width - half))
}

/** The next focused index. Stacks stop at their ends, since a shelf of boxes has a first and a last. */
internal fun stacksStep(center: Int, delta: Int, count: Int): Int =
    if (count <= 0) 0 else (center + delta).coerceIn(0, count - 1)

/** The room letter tabs take over the spines, in dp, or none when a theme turns them off. */
internal fun stacksTabRoomDp(letterTabs: Boolean): Float =
    if (letterTabs) STACKS_TAB_HEIGHT_DP + STACKS_TAB_GAP_DP else 0f

/** Whether a letter tab sits on [index]: the first item of each letter group. */
internal fun stacksStartsGroup(index: Int, groupAt: (Int) -> String): Boolean =
    index == 0 || groupAt(index - 1) != groupAt(index)

/** Covers kept built at once: the focused one and its neighbours either side. */
internal const val STACKS_COVER_SLOTS = 3

/**
 * The covers worth having built, most wanted first: the focused one, the two the glide is turning
 * between, then the focus's neighbours, so the next step either way finds its cover already there.
 * While [rapid] only [held], the last settled one, is wanted, so a fast sweep swaps nothing.
 */
internal fun stacksCoverWants(center: Int, base: Int, count: Int, rapid: Boolean, held: Int): List<Int> {
    val order = if (rapid) listOf(held) else listOf(center, base, base + 1, center - 1, center + 1)
    return order.filter { it in 0 until count }.distinct().take(STACKS_COVER_SLOTS)
}

/**
 * Hands each cover slot its item. A slot keeps its item while it is still [wanted], and only the
 * slots holding something unwanted (or nothing) take the wanted items not yet held, so a step
 * swaps at most the one game that came into reach. -1 is an empty slot.
 */
internal fun stacksAssignSlots(previous: IntArray, wanted: List<Int>, count: Int): IntArray {
    val slots = IntArray(previous.size) { slot -> previous[slot].takeIf { it in 0 until count } ?: -1 }
    val missing = wanted.filter { it !in slots }.iterator()
    for (slot in slots.indices) {
        if (!missing.hasNext()) break
        if (slots[slot] !in wanted) slots[slot] = missing.next()
    }
    return slots
}

/** How the shelf travels to a newly focused item. */
internal enum class StacksMove { Glide, Jump, Spin, Snap }

/** What moved the focus: a D-pad step, a letter jump, or a change made elsewhere. */
internal enum class StacksCause { Step, Letter, Elsewhere }

/** A change made elsewhere this close still glides; further it snaps. */
private const val STACKS_GLIDE_REACH = 1.5f

/**
 * A step glides, keeping its speed while a direction is held. A letter jump eases there, spinning
 * when it is far. A change made elsewhere glides to a neighbour and snaps further, so a new sort
 * or a return from another tab never sweeps through the list.
 */
internal fun stacksMoveFor(from: Float, to: Int, cause: StacksCause): StacksMove {
    val distance = abs(to - from)
    return when (cause) {
        StacksCause.Step -> StacksMove.Glide
        StacksCause.Letter -> if (distance > STACKS_SPIN_DISTANCE) StacksMove.Spin else StacksMove.Jump
        StacksCause.Elsewhere -> if (distance <= STACKS_GLIDE_REACH) StacksMove.Glide else StacksMove.Snap
    }
}
