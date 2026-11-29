package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.ThemeColors

/**
 * An ES-DE theme as a Jarn theme. [assets] are the theme-relative files the spec points at, to
 * copy next to it. [colorCandidates] are the raw colors the layout uses, for the M2 fallback
 * ticket to turn into readable tokens; until then the spec carries the caller's colors.
 */
data class EsdeTranslation(
    val spec: JarnThemeSpec,
    val assets: List<String>,
    val colorCandidates: List<EsdeColorCandidate>,
    val report: EsdeTranslationReport,
) {
    /** This translation with [note] reported as a change to the whole theme. */
    fun withThemeNote(note: EsdeTranslationNote): EsdeTranslation =
        copy(report = report.copy(adjusted = listOf(EsdeReportItem(null, null, note)) + report.adjusted))
}

/**
 * [systemsTopClear] is the top band of the Systems view that stays free for the Continue playing
 * strip (the frontend's library header band). [safeBottom] is where the button hints start, so a
 * layout ending lower is fitted above it. [fallbackColors] fill the spec's tokens.
 */
data class EsdeTranslateOptions(
    val fallbackColors: ThemeColors,
    val fallbackName: String,
    val systemsTopClear: Float,
    val safeBottom: Float = ESDE_SAFE_BOTTOM,
)

/** Jarn's own layouts end here so the hint bar stays clear. */
const val ESDE_SAFE_BOTTOM = 0.90f

/** A raw ES-DE color (`RRGGBB` or `RRGGBBAA`) and where it was set. */
data class EsdeColorCandidate(
    val view: EsdeView,
    val element: EsdeElementKey,
    val property: String,
    val value: String,
)

data class EsdeTranslationReport(
    val translated: List<EsdeReportItem>,
    val adjusted: List<EsdeReportItem>,
    val notUsed: List<EsdeReportItem>,
)

/** [element] is null for notes about the whole theme or view. The UI turns [note] into player-facing text. */
data class EsdeReportItem(
    val view: EsdeView?,
    val element: EsdeElementKey?,
    val note: EsdeTranslationNote? = null,
)

enum class EsdeTranslationNote {
    /** A wheel carousel became a straight row or column. */
    WheelAsShelf,
    /** Moved down so the Continue playing strip stays clear. */
    MovedBelowHeaderBand,
    /** The layout was squeezed a little so nothing sits under the button hints. */
    FittedAboveHints,
    /** The theme left the size to the image; Jarn picked one. */
    SizeGuessed,
    /** Tiled images draw cropped instead. */
    TileAsCrop,
    /** A per-system file became Jarn's own system logo or art. */
    PerSystemFileAsSystemArt,
    /** The element only exists for some systems, so it only shows on those. */
    ShownOnSomeSystems,
    /** The first media type Jarn doesn't track (3D box, back cover) was skipped for the next one. */
    MediaKindSkipped,
    /** Text, dates and ratings stacked so an empty row gives its room to the next. */
    StackedDetails,
    /** The system name shows where the theme's logo would, for systems with no logo. */
    NameWhenNoLogo,
    /** The theme's narrow aspect ratio layout is used on narrow screens. */
    NarrowScreenLayout,
    /** The narrow layout uses a different list type; Jarn keeps the wide one and moves only the rest. */
    NarrowListTypeKept,
    /** The theme's own font isn't used yet. */
    FontNotUsed,
    /** An ES-DE element type Jarn has no layer for. */
    UnsupportedElement,
    /** A second browsable list in the same view. Jarn uses the first. */
    ExtraPrimary,
    /** Only media Jarn doesn't track (3D box, back cover). */
    UnsupportedMedia,
    /** A file or text that changes per system in a way Jarn can't follow. */
    DiffersPerSystem,
    /** Game or system info Jarn doesn't show. */
    UnsupportedField,
    /** Everything the element set was unreadable, unknown or outside the theme folder. */
    NothingReadable,
    /** Hidden by the theme. */
    Hidden,
    /** The view has no carousel, grid or text list, so Jarn keeps its own layout. */
    NoPrimary,
    /** A theme in the format from before ES-DE, which Jarn doesn't read. */
    LegacyTheme,
    /** A plain picture the theme tints draws as a fill in the nearest Jarn color. */
    TintedFillAsPanel,
    /** The theme tints a picture, which Jarn draws untinted. */
    TintNotUsed,
    /** Text the layout left less than one line of room for, and no room to grow. */
    TextTooSmall,
    /** Text the layout left less than one line of room for grew to one line. */
    TextRoomGrown,
    /** Taller text gave a little room to small text beside it. */
    TextRoomShared,
    /** Turned at an angle, which Jarn can't draw yet. */
    Rotated,
    /** The theme's selector picture; Jarn draws focus on the item itself. */
    SelectorDrawnByJarn,
    /** A label whose value Jarn doesn't show, so the label went too. */
    LabelWithoutValue,
    /** A per-system overlay shows the theme's default picture on every system. */
    PerSystemOverlayAsDefault,
    /** The list reached past the screen's edge, so it was pulled back on screen. */
    KeptOnScreen,
    /** A small icon whose value Jarn doesn't show, so the icon went too. */
    IconWithoutValue,
    /** Icons and labels show only when the value beside them has something to show. */
    ShownWithItsValue,
    /** The theme's own moving decoration shows as its still picture. */
    ThemeVideoAsStill,
    /** The theme's own moving decoration has no still picture, and Jarn doesn't play theme videos yet. */
    ThemeVideoNotPlayed,
    /** Transitions and variant triggers (no videos, no media) aren't read from ES-DE themes yet. */
    TransitionsAndTriggers,
    /** A divider line between game details, which would cross them once they move up or down. */
    DividerInDetails,
    /** A frame or plate around info Jarn doesn't show, so it would draw empty. */
    FrameWithoutValue,
    /** Text moved off the focused tile, which Jarn draws bigger than ES-DE does. */
    KeptClearOfFocus,
    /** A label on the focused tile with no room to move off it, which the bigger tile would cover. */
    LabelUnderFocus,
    /** On narrow screens the list widens into free room beside it, so names fit. */
    NarrowListWidened,
    /** A text shadow drawn as a second, darker copy of the text; Jarn's text plates keep text readable instead. */
    ShadowCopy,
    /** A light theme whose own dark color scheme's pictures are used, so they suit Jarn's light text. */
    DarkSchemeArt,
}
