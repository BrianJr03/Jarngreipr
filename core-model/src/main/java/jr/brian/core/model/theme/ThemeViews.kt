package jr.brian.core.model.theme

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class ThemeView { Systems, Games }

/**
 * One optional layout per view; a missing view keeps Jarn's own layout.
 * Named fields rather than a map so a view added later is skipped by older builds.
 */
@Serializable
data class ThemeViews(
    val systems: ViewSpec? = null,
    val games: ViewSpec? = null,
) {
    operator fun get(view: ThemeView): ViewSpec? = when (view) {
        ThemeView.Systems -> systems
        ThemeView.Games -> games
    }
}

/**
 * Exactly one [primary] (the browsable list) plus decor [layers], drawn in [ThemeLayer.z] order.
 * [narrow] adjusts the view for a narrow screen (see [forArea]).
 */
@Serializable
data class ViewSpec(
    val primary: ThemePrimary,
    @Serializable(with = ThemeLayerListSerializer::class)
    val layers: List<ThemeLayer> = emptyList(),
    val narrow: ThemeViewPatch? = null,
)

/**
 * A rectangle in screen fractions: 0 to 1 on both axes, origin top left.
 * [originX] / [originY] pick the point of the rectangle that sits at ([x], [y]), so 0.5 / 0.5 centers it.
 */
@Serializable
data class ThemeRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val originX: Float = 0f,
    val originY: Float = 0f,
)

/**
 * A width and height in screen fractions, 0 to 1 on both axes: a [ThemeRect] without a position.
 * ES-DE's normalized item sizes map onto it as they are.
 */
@Serializable
data class ThemeSize(
    val width: Float,
    val height: Float,
)

@Serializable
enum class ThemeAxis {
    @SerialName("horizontal") Horizontal,
    @SerialName("vertical") Vertical,
}

@Serializable
enum class ThemeAlign {
    @SerialName("start") Start,
    @SerialName("center") Center,
    @SerialName("end") End,
}

/**
 * The view's browsable list, drawn by a Jarn component so focus and gamepad input always work.
 * [art] is what each item shows; null keeps the view's default (system art, or game cover).
 */
@Serializable
sealed interface ThemePrimary {
    val box: ThemeRect
    val art: ThemePicture?

    /**
     * A row with the focused item large in the center. [itemSize] is the centered item's box in
     * screen fractions, like [box]: each item's art fits inside it keeping its own shape, neighbors
     * are that box over [focusedScale], and a box taller than the shelf has room for shrinks to fit,
     * keeping its shape. A narrow screen still widens it so one neighbor peeks each side. Null
     * keeps Jarn's own card for the view. [focusX] and [focusY] put the centered item's middle at
     * that point of [box], 0 to 1, so the focus lands where the theme marks it; null keeps Jarn's
     * spot. [itemFit] fills each card with its art that way, and [itemPlate] off draws the art bare,
     * with no card behind it; null and on keep Jarn's own card. With [maxItemCount] a row's item
     * middles sit the box width over it apart, as many items as it says across the box; null keeps
     * Jarn's spacing.
     */
    @Serializable
    @SerialName("shelf")
    data class Shelf(
        override val box: ThemeRect,
        override val art: ThemePicture? = null,
        val axis: ThemeAxis = ThemeAxis.Horizontal,
        val itemsBefore: Int = 2,
        val itemsAfter: Int = 2,
        val focusedScale: Float = 1.2f,
        val showTitle: Boolean = true,
        val itemSize: ThemeSize? = null,
        /** Multiplies each item's logo, as ES-DE's carousel `imageColor` does. */
        val artTint: ThemeTint? = null,
        /** The centered item's tint in place of [artTint], as ES-DE's `imageSelectedColor`; white leaves it as it is, null keeps [artTint]. */
        val focusedArtTint: ThemeTint? = null,
        /** How much color the other items keep, 0 grey to 1 their own; null keeps it all. */
        val unfocusedArtSaturation: Float? = null,
        /** How bright the other items stay, 0 black to 1 their own; null keeps them as they are. */
        val unfocusedArtDimming: Float? = null,
        val focusX: Float? = null,
        val focusY: Float? = null,
        val itemFit: ThemeFit? = null,
        val itemPlate: Boolean = true,
        val maxItemCount: Float? = null,
        /** Draws the items as box spines that turn to face you on focus (Stacks); null keeps flat cards. */
        val spine: ThemeShelfSpine? = null,
    ) : ThemePrimary

    @Serializable
    @SerialName("grid")
    data class Grid(
        override val box: ThemeRect,
        override val art: ThemePicture? = null,
        val columns: Int = 5,
        /** Item width over height. */
        val itemAspect: Float = 0.75f,
        /** Gap between items as a fraction of the box width. */
        val spacing: Float = 0.01f,
        val showTitle: Boolean = false,
        /** Multiplies each item's logo, as ES-DE's grid `imageColor` does. */
        val artTint: ThemeTint? = null,
        /** The focused tile's tint in place of [artTint], as ES-DE's `imageSelectedColor`; white leaves it as it is, null keeps [artTint]. */
        val focusedArtTint: ThemeTint? = null,
        /** How much color the other tiles keep, 0 grey to 1 their own; null keeps it all. */
        val unfocusedArtSaturation: Float? = null,
        /** How bright the other tiles stay, 0 black to 1 their own; null keeps them as they are. */
        val unfocusedArtDimming: Float? = null,
        /** How each tile's art fills it; null keeps Jarn's own. */
        val itemFit: ThemeFit? = null,
        /** Only rows that fit whole show, so no sliver of a row peeks at the box's edges. */
        val wholeRows: Boolean = false,
    ) : ThemePrimary

    @Serializable
    @SerialName("list")
    data class List(
        override val box: ThemeRect,
        override val art: ThemePicture? = null,
        val rows: Int = 10,
        val align: ThemeAlign = ThemeAlign.Start,
        val secondary: ThemeText? = null,
        val colors: ThemeListColors? = null,
        /** The text role of each row's name; null keeps Jarn's own. */
        val rowStyle: ThemeTextRole? = null,
    ) : ThemePrimary

    /**
     * Every system as a lane stacked down [box]: the focused system's lane opens to [openHeight] of
     * the box and browses its games, the others close to [closedHeight]. [itemAspect] is a game
     * tile's width over height. [showStrip] keeps a thin row of covers on closed lanes, and
     * [showLeftOff] marks the game each closed lane was left on. Needs schema 2.
     */
    @Serializable
    @SerialName("lanes")
    data class Lanes(
        override val box: ThemeRect,
        override val art: ThemePicture? = null,
        val openHeight: Float = 0.42f,
        val closedHeight: Float = 0.1f,
        val itemAspect: Float = 0.75f,
        val showStrip: Boolean = true,
        val showLeftOff: Boolean = true,
    ) : ThemePrimary

    /**
     * A card file: the focused item is the front card, with [behindCount] cards fanned behind it.
     * [letterTabs] puts a tab on the first card of each letter, and [itemAspect] is the card art's
     * width over height. Needs schema 2.
     */
    @Serializable
    @SerialName("drum")
    data class Drum(
        override val box: ThemeRect,
        override val art: ThemePicture? = null,
        val behindCount: Int = 7,
        val letterTabs: Boolean = true,
        val itemAspect: Float = 0.75f,
    ) : ThemePrimary
}

/**
 * How a [ThemePrimary.Shelf] draws as box spines. [restWidth] is a resting spine's width over the
 * focused item's, [lean] is how far the focused item's neighbors tilt in degrees, and
 * [letterTabs] marks the first spine of each letter. An older build skips it and draws a plain
 * shelf, so it keeps schema 1.
 */
@Serializable
data class ThemeShelfSpine(
    val restWidth: Float = 0.15f,
    val lean: Float = 2.4f,
    val letterTabs: Boolean = true,
)

/** The same list in a different box. */
fun ThemePrimary.withBox(box: ThemeRect): ThemePrimary = when (this) {
    is ThemePrimary.Shelf -> copy(box = box)
    is ThemePrimary.Grid -> copy(box = box)
    is ThemePrimary.List -> copy(box = box)
    is ThemePrimary.Lanes -> copy(box = box)
    is ThemePrimary.Drum -> copy(box = box)
}

/** The same list showing [art]. */
fun ThemePrimary.withArt(art: ThemePicture?): ThemePrimary = when (this) {
    is ThemePrimary.Shelf -> copy(art = art)
    is ThemePrimary.Grid -> copy(art = art)
    is ThemePrimary.List -> copy(art = art)
    is ThemePrimary.Lanes -> copy(art = art)
    is ThemePrimary.Drum -> copy(art = art)
}

/** The lowest schema that can read this list: schema 1 builds know only shelves, grids and lists. */
val ThemePrimary.minSchema: Int
    get() = when (this) {
        is ThemePrimary.Shelf, is ThemePrimary.Grid, is ThemePrimary.List -> 1
        is ThemePrimary.Lanes, is ThemePrimary.Drum -> 2
    }
