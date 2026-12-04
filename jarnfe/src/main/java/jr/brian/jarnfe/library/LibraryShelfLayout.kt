package jr.brian.jarnfe.library

import androidx.compose.ui.input.key.Key
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.ui.focus.jarnFocusBorderReach
import kotlin.math.abs
import kotlin.math.sign

/** Below this many items the shelf stops at its ends instead of wrapping. */
internal const val SHELF_WRAP_MIN_ITEMS = 4

/** Neighbors shown on each side of the centered item. */
internal const val SHELF_NEIGHBORS = 2

/** One more slot each side stays composed, so an item can slide out instead of vanishing. */
internal const val SHELF_COMPOSED_REACH = SHELF_NEIGHBORS + 1

internal const val SHELF_NEIGHBOR_ALPHA = 0.55f
internal const val SHELF_CENTER_Y = 0.42f
internal const val SHELF_SETTLE_MS = 150L
internal const val SHELF_BADGE_HOLD_MS = 450L

/** Space under the card for one line (systems: name and game count) or two (games), in dp. */
internal const val SHELF_ONE_LINE_CAPTION = 48f
internal const val SHELF_TWO_LINE_CAPTION = 72f

/** Room left under the card with no caption: enough for its focus border, like the 20dp focus edge. */
internal const val SHELF_NO_CAPTION = 20f

/** Kept between the focus border's furthest reach and a neighbor, in dp. */
internal const val SHELF_BORDER_CLEARANCE = 2f

/** The most neighbors a row filling to its edges shows on one side. */
internal const val SHELF_FILL_MAX = 12

/** Narrow windows get a wider card, so one partial neighbor peeks on each side. */
private const val SHELF_NARROW_GROWTH = 1.8f

/**
 * How a shelf sizes and spaces its cards, as fractions of the shelf width. The centered card is
 * [widthFraction] wide, neighbors are scaled by [neighborScale], [neighborsBefore] and
 * [neighborsAfter] show on each side, and the card sits near [centerY] of the shelf height.
 * [showsCaption] off drops the lines under the centered card whatever the content asks for.
 * With [heightFraction] the card is a box that tall, as a fraction of the shelf height, and its
 * shape follows from the shelf's size instead of [aspectRatio]. A [vertical] shelf runs top to
 * bottom with the centered card in the middle, and Up and Down move it. With [focusX] a row's
 * centered card sits at that point across the shelf instead of its middle. [artFit] fills each
 * card with its art that way, [artKind] is the system picture a theme's cards show, and [plate]
 * off draws the art with no card behind it. With [pitchFraction] a row's item middles sit that
 * fraction of the shelf width apart, as a theme's carousel spaces them. With [stacks] the shelf
 * draws as box spines instead (see [LibraryStacks]).
 */
internal data class LibraryShelfGeometry(
    val widthFraction: Float,
    val aspectRatio: Float,
    val neighborScale: Float,
    val gapFraction: Float,
    val captionReserve: Float,
    val neighborsBefore: Int = SHELF_NEIGHBORS,
    val neighborsAfter: Int = SHELF_NEIGHBORS,
    val centerY: Float = SHELF_CENTER_Y,
    val showsCaption: Boolean = true,
    val heightFraction: Float? = null,
    val vertical: Boolean = false,
    val focusX: Float? = null,
    val artFit: ThemeFit? = null,
    val artKind: SystemArtKind? = null,
    val plate: Boolean = true,
    val pitchFraction: Float? = null,
    val stacks: LibraryStacksLook? = null,
) {
    /** The card's width over height on a [width] by [height] shelf. */
    fun cardAspect(width: Float, height: Float, narrow: Boolean): Float {
        val boxHeight = heightFraction?.let { height * it } ?: return aspectRatio
        val boxWidth = width * cardWidthFraction(narrow)
        return if (boxHeight > 0f && boxWidth > 0f) boxWidth / boxHeight else aspectRatio
    }

    fun cardWidthFraction(narrow: Boolean): Float =
        if (narrow && !vertical) widthFraction * SHELF_NARROW_GROWTH else widthFraction
}

/** Jarn's own shelf geometry, from the approved "Carousel A, Shelf" mockup. */
internal enum class LibraryShelfKind(val geometry: LibraryShelfGeometry) {
    Systems(
        LibraryShelfGeometry(
            widthFraction = 0.30f,
            aspectRatio = 16f / 10f,
            neighborScale = 0.62f,
            gapFraction = 0.02f,
            captionReserve = SHELF_ONE_LINE_CAPTION,
        ),
    ),
    Games(
        LibraryShelfGeometry(
            widthFraction = 0.17f,
            aspectRatio = 3f / 4f,
            neighborScale = 0.70f,
            gapFraction = 0.016f,
            captionReserve = SHELF_TWO_LINE_CAPTION,
        ),
    ),
}

/** Signed slots from [center] to [index], taking the short way round when the shelf wraps. */
internal fun shelfDistance(index: Int, center: Int, count: Int): Int {
    if (count < SHELF_WRAP_MIN_ITEMS) return index - center
    var distance = Math.floorMod(index - center, count)
    if (distance > count / 2) distance -= count
    return distance
}

/** The next centered index. It wraps with enough items, otherwise it stops at the ends. */
internal fun shelfStep(center: Int, delta: Int, count: Int): Int = when {
    count <= 0 -> 0
    count >= SHELF_WRAP_MIN_ITEMS -> Math.floorMod(center + delta, count)
    else -> (center + delta).coerceIn(0, count - 1)
}

/**
 * The indices worth composing around [center], each listed once even on a short wrapped shelf.
 * One slot past [before] and [after] stays composed, so an item can slide out.
 */
internal fun shelfComposedIndices(
    center: Int,
    count: Int,
    before: Int = SHELF_NEIGHBORS,
    after: Int = SHELF_NEIGHBORS,
): List<Int> {
    if (count <= 0) return emptyList()
    return (-(before + 1)..(after + 1))
        .map { offset ->
            if (count >= SHELF_WRAP_MIN_ITEMS) Math.floorMod(center + offset, count) else center + offset
        }
        .filter { it in 0 until count }
        .distinct()
}

/** Horizontal center of the slot [distance] away from a [card] wide center, in the same unit as [shelfWidth]. */
internal fun shelfSlotX(
    distance: Int,
    shelfWidth: Float,
    geometry: LibraryShelfGeometry,
    card: Float,
    minGap: Float = 0f,
): Float {
    if (distance == 0) return 0f
    geometry.pitchFraction?.takeUnless { geometry.vertical }?.let { return distance * it * shelfWidth }
    val side = card * geometry.neighborScale
    val gap = maxOf(geometry.gapFraction * shelfWidth, minGap)
    val steps = abs(distance)
    return distance.sign * (card / 2 + gap + side / 2 + (steps - 1) * (side + gap))
}

/**
 * A [vertical][LibraryShelfGeometry.vertical] shelf shows only the neighbors whose whole card fits
 * in its [along] long side around the centered [card] long one. A row with its focus moved off the
 * middle to [center] fills each side out to its edge, a card reaching past it cut there (see
 * [shelfClipsSides]), so neither side is left empty. A centered row keeps its counts, its ends
 * running off the screen.
 */
internal fun LibraryShelfGeometry.withNeighborsThatFit(
    along: Float,
    card: Float,
    minGap: Float,
    center: Float = along / 2,
): LibraryShelfGeometry {
    if (!shelfClipsSides) {
        if (!vertical) return this
        fun fitting(count: Int, room: Float) = (1..count).takeWhile { slot ->
            abs(shelfSlotX(slot, along, this, card, minGap)) + card * neighborScale / 2 <= room
        }.size
        return copy(neighborsBefore = fitting(neighborsBefore, center), neighborsAfter = fitting(neighborsAfter, along - center))
    }
    fun reaching(room: Float) = (1..SHELF_FILL_MAX).takeWhile { slot ->
        abs(shelfSlotX(slot, along, this, card, minGap)) - card * neighborScale / 2 < room
    }.size
    return copy(neighborsBefore = reaching(center), neighborsAfter = reaching(along - center))
}

/** A row with its focus off the middle fills to its edges, so it cuts what reaches past them. */
internal val LibraryShelfGeometry.shelfClipsSides: Boolean get() = !vertical && focusX != null

/**
 * Signed slots from [center] to [index] on a row showing [before] and [after] neighbors. Each item
 * goes to the side it sits nearer on, relative to how far that side reaches, so a row with its
 * focus off the middle shows a short list on both sides instead of hiding part of it.
 */
internal fun shelfDistance(index: Int, center: Int, count: Int, before: Int, after: Int): Int {
    if (count < SHELF_WRAP_MIN_ITEMS) return index - center
    val ahead = Math.floorMod(index - center, count)
    val behind = count - ahead
    return if (ahead > 0 && behind.toLong() * after < ahead.toLong() * before) -behind else ahead
}

internal fun shelfSlotScale(distance: Int, geometry: LibraryShelfGeometry): Float =
    if (distance == 0) 1f else geometry.neighborScale

/** Full for the centered card, dimmed for the [before] and [after] neighbors, hidden past them. */
internal fun shelfSlotAlpha(
    distance: Int,
    before: Int = SHELF_NEIGHBORS,
    after: Int = SHELF_NEIGHBORS,
): Float = when (distance) {
    0 -> 1f
    in -before..after -> SHELF_NEIGHBOR_ALPHA
    else -> 0f
}

/**
 * One animated value drives both: below the neighbor dim the whole slot fades in or out, and
 * above it only the art brightens, so a card's background never changes for focus.
 */
internal fun shelfSlotVisibility(slotAlpha: Float): Float = (slotAlpha / SHELF_NEIGHBOR_ALPHA).coerceAtMost(1f)

internal fun shelfArtAlpha(slotAlpha: Float): Float = maxOf(slotAlpha, SHELF_NEIGHBOR_ALPHA)

/** How centered a slot is, 0 for a neighbor or beyond to 1 for the centered card, from the same value. */
internal fun shelfArtFocus(slotAlpha: Float): Float =
    ((slotAlpha - SHELF_NEIGHBOR_ALPHA) / (1f - SHELF_NEIGHBOR_ALPHA)).coerceIn(0f, 1f)

/**
 * The gap a centered card [cardWidth] by [cardHeight] needs so its focus border clears a neighbor,
 * beside it or, on a [vertical] shelf, above and below it.
 */
internal fun shelfMinGap(cardWidth: Float, cardHeight: Float, vertical: Boolean = false): Float {
    val reach = jarnFocusBorderReach(cardWidth, cardHeight)
    return (if (vertical) maxOf(reach.top, reach.bottom) else reach.sides) + SHELF_BORDER_CLEARANCE
}

/** A move of more than one slot is a wrap, which snaps instead of sliding across the row. */
internal fun shelfSlotJumps(previous: Int?, next: Int): Boolean =
    previous != null && abs(previous - next) > 1

/** The letter shown while scrolling fast. Anything that isn't a letter reads as "#". */
internal fun shelfBadgeLetter(title: String): String {
    val first = title.trimStart().firstOrNull() ?: return "#"
    return if (first.isLetter()) first.uppercase() else "#"
}

/** Where the centered card sits, in the same unit as the shelf size passed to [shelfFit]. */
internal data class ShelfFit(
    val cardWidth: Float,
    val cardHeight: Float,
    val centerY: Float,
    val aspectRatio: Float,
    val centerX: Float,
)

/**
 * Fits the card into whatever height is left, for example under the Continue playing card.
 * [topMargin] leaves room for the focus float, and [captionReserve] keeps the title and its gap
 * inside the shelf. The card keeps [geometry]'s width when there is room and sits near its
 * [LibraryShelfGeometry.centerY], and otherwise shrinks and centers in the space it has. Across,
 * it sits at [LibraryShelfGeometry.focusX], kept far enough in that its focus border stays inside.
 */
internal fun shelfFit(
    width: Float,
    height: Float,
    geometry: LibraryShelfGeometry,
    narrow: Boolean,
    topMargin: Float,
    captionReserve: Float,
): ShelfFit {
    if (geometry.vertical) return verticalShelfFit(width, height, geometry, topMargin)
    val area = (height - topMargin - captionReserve).coerceAtLeast(0f)
    val aspect = geometry.cardAspect(width, height, narrow)
    val cardHeight = minOf(width * geometry.cardWidthFraction(narrow) / aspect, area)
    val highest = topMargin + cardHeight / 2
    val lowest = topMargin + area - cardHeight / 2
    val centerY = (height * geometry.centerY).coerceIn(highest, maxOf(highest, lowest))
    val cardWidth = cardHeight * aspect
    return ShelfFit(cardWidth, cardHeight, centerY, aspect, shelfCenterX(width, cardWidth, cardHeight, geometry.focusX))
}

/** The centered card's middle across a [width] wide row: at [focusX] of it, or its middle. */
internal fun shelfCenterX(width: Float, cardWidth: Float, cardHeight: Float, focusX: Float?): Float {
    val wanted = focusX ?: return width / 2
    val half = cardWidth / 2 + jarnFocusBorderReach(cardWidth, cardHeight).sides
    return (width * wanted).coerceIn(half, maxOf(half, width - half))
}

/** A vertical shelf's card: its width when the column has room for it, centered on the column's middle. */
private fun verticalShelfFit(width: Float, height: Float, geometry: LibraryShelfGeometry, margin: Float): ShelfFit {
    val aspect = geometry.cardAspect(width, height, narrow = false)
    val cardHeight = minOf(width * geometry.cardWidthFraction(narrow = false) / aspect, (height - 2 * margin).coerceAtLeast(0f))
    return ShelfFit(cardHeight * aspect, cardHeight, height / 2, aspect, width / 2)
}

/**
 * The step a direction key makes on a shelf: -1 or 1 along it, 0 for a key it swallows, null for
 * one it leaves alone so focus moves on. A row moves with Left and Right, swallows Down and lets
 * Up leave; a [vertical] shelf moves with Up and Down and lets Left and Right leave, so the D-pad
 * always reaches the tabs. Along the shelf the ends behave the same either way (see [shelfStep]).
 */
internal fun shelfKeyDelta(key: Key, vertical: Boolean): Int? = when (key) {
    Key.DirectionLeft -> if (vertical) null else -1
    Key.DirectionRight -> if (vertical) null else 1
    Key.DirectionUp -> if (vertical) -1 else null
    Key.DirectionDown -> if (vertical) 1 else 0
    else -> null
}
