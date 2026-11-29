package jr.brian.frontend.look.esde

import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeMeta
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeSize
import jr.brian.core.model.theme.ThemeSource
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.ThemeTokens
import jr.brian.core.model.theme.ThemeViews
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.stack
import java.io.File
import kotlin.math.roundToInt

private val PRIMARY_TYPES = setOf("carousel", "grid", "textlist")
private const val IMAGE_TINT_PREFIX = "image"
private const val DEFAULT_MAX_ITEMS = 3f
private const val DEFAULT_ITEM_SCALE = 1.2f
private const val MAX_FOCUSED_SCALE = 2f
private const val DEFAULT_GRID_ITEM_WIDTH = 0.15f
private const val DEFAULT_GRID_ITEM_HEIGHT = 0.25f
private const val DEFAULT_GRID_SPACING = 0.02f
private const val MIN_COLUMNS = 2
private const val MAX_COLUMNS = 10
private const val MIN_ROWS = 3
private const val MAX_ROWS = 20
private const val DEFAULT_LIST_FONT_SIZE = 0.045f
private const val DEFAULT_LIST_LINE_SPACING = 1.5f
/** A text list column thinner than this cuts names in Jarn's row text. */
private const val THIN_LIST_WIDTH = 0.3f
private const val MIN_PRIMARY_HEIGHT = 0.15f
/** ES-DE's default carousel itemSize height, as a fraction of the screen. */
private const val DEFAULT_CAROUSEL_ITEM_HEIGHT = 0.155f
/** The shelf's 20dp focus float on the 349dp reference stage, as a fraction of the screen. */
private const val SHELF_FOCUS_ROOM = 0.06f
/** The shelf's 48dp one-line caption reserve on the reference stage. */
private const val SHELF_CAPTION_ROOM = 0.14f
private const val FIT_SLACK = 0.001f
/** The shelf's 20dp focus float on the reference stage's width, as a fraction of the screen. */
private const val WHEEL_FOCUS_ROOM = 0.025f
/** The shortest list row that stays readable on the reference stage; ES-DE's small rows merge into fewer. */
private const val MIN_LIST_ROW_DP = 40f
private val DefaultCarouselBox = ThemeRect(0f, 0.38f, 1f, 0.24f)
private val DefaultBox = ThemeRect(0.05f, 0.1f, 0.9f, 0.8f)
/** The size assumed for a left-out element that states none, to find what frames it. */
private val LEFT_OUT_SIZE = 0.1f to 0.03f

/**
 * Turns a parsed ES-DE theme into a Jarn theme: the layout keeps its shape, anything Jarn can't
 * draw is listed in the report, and nothing throws. Layout comes from the first system that
 * defines each element; elements only some systems have show only on those.
 */
object EsdeThemeTranslator {

    /**
     * [narrowModel] is the same theme parsed with its narrow aspect ratio ([narrowAspectRatioOf]);
     * where it lays a view out differently, the view gets a [ViewSpec.narrow] patch.
     */
    fun translate(
        model: EsdeThemeModel,
        options: EsdeTranslateOptions,
        narrowModel: EsdeThemeModel? = null,
        plainCheck: EsdePlainImageCheck = EsdePlainImageCheck.Unknown,
    ): EsdeTranslation {
        val report = EsdeReportBuilder()
        val wide = translateViews(model, options, report, plainCheck)
        val views = (narrowModel?.let { withNarrowPatches(wide, it, options, report, plainCheck) } ?: wide).let { views ->
            views.copy(
                systems = views.systems?.withNarrowListRoom(EsdeView.System, report),
                games = views.games?.withNarrowListRoom(EsdeView.Gamelist, report),
            )
        }
        val themeNote = if (model.isLegacy) EsdeTranslationNote.LegacyTheme else EsdeTranslationNote.TransitionsAndTriggers
        report.notUsed(null, null, themeNote)
        val spec = JarnThemeSpec(
            meta = ThemeMeta(
                name = model.capabilities.themeName?.ifBlank { null } ?: options.fallbackName,
                source = ThemeSource.EsDe,
            ),
            // TODO(M2 fallback ticket): repair colorCandidates into tokens; fonts and radius stay Jarn's for now.
            tokens = ThemeTokens(colors = options.fallbackColors),
            views = views,
        )
        return EsdeTranslation(spec, report.assets(), report.colors(), report.report())
    }

    private fun translateViews(
        model: EsdeThemeModel,
        options: EsdeTranslateOptions,
        report: EsdeReportBuilder,
        plainCheck: EsdePlainImageCheck,
    ): ThemeViews {
        val aspect = aspectOf(model.selection.aspectRatio)
        val band = options.systemsTopClear
        val fills = EsdeTintedFills.of(model, plainCheck)
        val themeBg = EsdeColorExtractor.extract(model).bg
        return ThemeViews(
            systems = translateView(model, EsdeView.System, aspect, report, fills, themeBg)
                ?.clearOfBand(band, report)
                ?.fittedAbove(options.safeBottom, band, EsdeView.System, report)
                ?.withRowRoom(EsdeView.System, report)
                ?.withReadableText(EsdeView.System, report, options.safeBottom)
                ?.withValuesClearOfStars(EsdeView.System, report)
                ?.clearOfFocusedTile(band, options.safeBottom, EsdeView.System, report),
            games = translateView(model, EsdeView.Gamelist, aspect, report, fills, themeBg)
                ?.fittedAbove(options.safeBottom, 0f, EsdeView.Gamelist, report)
                ?.withRowRoom(EsdeView.Gamelist, report)
                ?.withReadableText(EsdeView.Gamelist, report, options.safeBottom)
                ?.withValuesClearOfStars(EsdeView.Gamelist, report)
                ?.clearOfFocusedTile(0f, options.safeBottom, EsdeView.Gamelist, report)
                ?.withLastRowsReachingDown(options.safeBottom),
        )
    }

    /**
     * Squeezes the view between [top] and [safeBottom] when anything ends below the hint bar line,
     * scaling every placement the same way so nothing starts to overlap. Full-width backdrops stay,
     * except frames over smaller art ([overlayFrameIds]), which squeeze with it.
     * Text that no longer fits its role steps down to a smaller one.
     */
    private fun ViewSpec.fittedAbove(safeBottom: Float, top: Float, view: EsdeView, report: EsdeReportBuilder): ViewSpec {
        val placed = layers.filterNot { it.isBackdrop() }.map { it.rect } + primary.box
        val lowest = placed.maxOf { it.top() + it.height }
        if (lowest <= safeBottom + FIT_SLACK || lowest <= top) return this
        val factor = (safeBottom - top) / (lowest - top)
        fun ThemeRect.squeezed(): ThemeRect {
            val newTop = top + (top() - top).coerceAtLeast(0f) * factor
            val newHeight = height * factor
            return copy(y = newTop + originY * newHeight, height = newHeight)
        }
        report.adjusted(view, null, EsdeTranslationNote.FittedAboveHints)
        val frames = layers.overlayFrameIds()
        return copy(
            primary = primary.withBox(primary.box.squeezed()),
            layers = layers.map { layer -> if (layer.staysPut(frames)) layer else layer.withRect(layer.rect.squeezed()).withFittedRole() },
        )
    }

    /** The narrow pass reports only how it differs; its assets join the theme's. */
    private fun withNarrowPatches(
        wide: ThemeViews,
        narrowModel: EsdeThemeModel,
        options: EsdeTranslateOptions,
        report: EsdeReportBuilder,
        plainCheck: EsdePlainImageCheck,
    ): ThemeViews {
        val narrowReport = EsdeReportBuilder()
        val narrow = translateViews(narrowModel, options, narrowReport, plainCheck)
        report.addAssets(narrowReport.assets())
        fun patched(view: EsdeView, wideSpec: ViewSpec?, narrowSpec: ViewSpec?): ViewSpec? {
            if (wideSpec == null || narrowSpec == null) return wideSpec
            return wideSpec.copy(narrow = narrowPatch(wideSpec, narrowSpec, view, report))
        }
        return ThemeViews(
            systems = patched(EsdeView.System, wide.systems, narrow.systems),
            games = patched(EsdeView.Gamelist, wide.games, narrow.games),
        )
    }

    private fun translateView(
        model: EsdeThemeModel,
        view: EsdeView,
        aspect: Float,
        report: EsdeReportBuilder,
        fills: EsdeTintedFills,
        themeBg: Color?,
    ): ViewSpec? {
        val elements = model.elementsIn(view)
        if (elements.isEmpty()) return null
        val primaries = elements.filter { it.key.type in PRIMARY_TYPES && it.bool("visible") != false }
        val primaryElement = primaries.firstOrNull()
        primaries.drop(1).forEach { report.notUsed(view, it.key, EsdeTranslationNote.ExtraPrimary) }
        val primary = primaryElement?.let { primaryOf(it, view, aspect, report, elements) }
        if (primary == null) {
            report.notUsed(view, null, EsdeTranslationNote.NoPrimary)
            return null
        }
        report.collectColors(view, primaryElement)
        report.translated(view, primaryElement.key)

        val primaryZ = primaryElement.float("zIndex") ?: ESDE_PRIMARY_Z
        val shadows = elements.shadowCopies()
        shadows.forEach { report.notUsed(view, it, EsdeTranslationNote.ShadowCopy) }
        val layers = EsdeLayerTranslator(view, primaryZ, aspect, report, fills, elements).let { translator ->
            elements.filter { it.key.type !in PRIMARY_TYPES && it.key !in shadows }.mapNotNull(translator::translate)
        }
        val leftOut = report.notUsedIn(view).toSet()
        val leftOutInfo = elements.filter { it.key in leftOut && it.key !in shadows && it.key.type in ESDE_INFO_TYPES }
        val arranged = layers.withoutOrphanLabels(view, report.notUsedIn(view), report)
            .withDecorPartners(view, report.notUsedIn(view), report)
            .withoutEmptyFrames(
                view,
                leftOutInfo.map { it.rect(LEFT_OUT_SIZE).rect },
                report,
                chrome = leftOutInfo.filter { it.key.type in ESDE_CHROME_TYPES }.map { it.rect(LEFT_OUT_SIZE).rect },
            )
            .withTextInSlots(elements)
            .withIconsAtTheirSpot(aspect)
            .withLabelsBesideValues(view, report)
            .logoOrName(view, report)
            .let { placed -> placed.stacked(view, report).withRidersInStacks(placed) }
            .withoutDividersInStacks(view, report).withDecorTextBehindStacks()
        val below = elements.filter { it.key.type !in PRIMARY_TYPES && it.zIndex() < primaryZ }
        val listed = primary.keptOnScreen(view, primaryElement.key, report)
            .withListColors(primaryElement, EsdeListBackdrop(below, fills, themeBg))
        return ViewSpec(primary = listed, layers = arranged.sortedBy { it.z })
    }

    private fun primaryOf(
        element: EsdeElementAcrossSystems,
        view: EsdeView,
        aspect: Float,
        report: EsdeReportBuilder,
        elements: List<EsdeElementAcrossSystems>,
    ): ThemePrimary {
        val artwork = view == EsdeView.System && isEsdeArtworkCarousel(element.props["staticImage"], elements.map { it.key to it.props })
        return when (element.key.type) {
            "carousel" -> shelfOf(element, view, report, artwork)
            "grid" -> gridOf(element, view, aspect, report, artwork)
            else -> textListOf(element)
        }
    }

    private fun shelfOf(element: EsdeElementAcrossSystems, view: EsdeView, report: EsdeReportBuilder, artwork: Boolean): ThemePrimary.Shelf {
        val type = element.props["type"]?.trim().orEmpty()
        if (type.endsWith("Wheel")) report.adjusted(view, element.key, EsdeTranslationNote.WheelAsShelf)
        val maxItems = element.float("maxItemCount") ?: DEFAULT_MAX_ITEMS
        val side = ((maxItems - 1f) / 2f).toInt().coerceAtLeast(1)
        val axis = if (type.startsWith("vertical")) ThemeAxis.Vertical else ThemeAxis.Horizontal
        val scale = (element.float("itemScale") ?: DEFAULT_ITEM_SCALE).coerceIn(1f, MAX_FOCUSED_SCALE)
        val art = primaryArt(element, view, report, artwork)
        // ES-DE shows an item's name only when it has no picture, so a shelf of art has no captions.
        val showTitle = art == null
        val box = element.rect(DefaultCarouselBox.width to DefaultCarouselBox.height).rect.withDefaultPos(element, DefaultCarouselBox)
        val horizontal = axis == ThemeAxis.Horizontal
        val shelf = ThemePrimary.Shelf(
            box = if (horizontal) box.tallEnoughFor(element, scale, showTitle) else box.wheelColumn(element, scale),
            art = art,
            axis = axis,
            itemsBefore = element.float("itemsBeforeCenter")?.roundToInt() ?: side,
            itemsAfter = element.float("itemsAfterCenter")?.roundToInt() ?: side,
            focusedScale = scale,
            showTitle = showTitle,
            itemSize = focusedItemSize(element, scale),
            artTint = element.themeTint(IMAGE_TINT_PREFIX),
            focusedArtTint = element.selectedThemeTint(IMAGE_TINT_PREFIX),
            unfocusedArtSaturation = element.unfocusedLevel("unfocusedItemSaturation"),
            unfocusedArtDimming = element.unfocusedLevel("unfocusedItemDimming"),
            itemFit = art?.let { element.itemFit() },
            itemPlate = art == null,
            maxItemCount = element.float("maxItemCount")?.takeIf { horizontal && !type.endsWith("Wheel") },
        )
        return if (horizontal) shelf.focusedAt(element.carouselFocus(box, scale, DEFAULT_CAROUSEL_ITEM_HEIGHT)) else shelf
    }

    /**
     * A vertical carousel's items sit in one column of its box: placed by its item (or, for a
     * wheel, wheel) alignment, then moved by `horizontalOffset` of the box width. Jarn's shelf
     * centers its column, so the box narrows to that column with room for the focus float.
     */
    private fun ThemeRect.wheelColumn(element: EsdeElementAcrossSystems, scale: Float): ThemeRect {
        val itemWidth = element.pair("itemSize")?.first?.takeIf { it > 0f } ?: DefaultCarouselBox.height
        val alignment = element.props[if (element.props["type"]?.trim()?.endsWith("Wheel") == true) "wheelHorizontalAlignment" else "itemHorizontalAlignment"]
        val itemLeft = when (alignOf(alignment ?: "center")) {
            ThemeAlign.Start -> left()
            ThemeAlign.End -> left() + width - itemWidth
            ThemeAlign.Center -> left() + (width - itemWidth) / 2f
        } + (element.float("horizontalOffset") ?: 0f) * width
        val columnWidth = itemWidth * scale + 2f * WHEEL_FOCUS_ROOM
        val columnCenter = itemLeft + itemWidth / 2f
        if (columnWidth >= width) return this
        return ThemeRect(columnCenter - columnWidth / 2f, top(), columnWidth, height)
    }

    /** ES-DE's itemSize is an unfocused item; Jarn's is the centered one, so it grows by the item scale. */
    private fun focusedItemSize(element: EsdeElementAcrossSystems, scale: Float): ThemeSize? {
        val (width, height) = element.pair("itemSize") ?: return null
        if (width <= 0f || height <= 0f) return null
        return ThemeSize(width * scale, height * scale)
    }

    /** A shelf box reaching past the screen (CoinOPS's wide wheel) is cut back to the screen. */
    private fun ThemePrimary.keptOnScreen(view: EsdeView, key: EsdeElementKey, report: EsdeReportBuilder): ThemePrimary {
        if (this !is ThemePrimary.Shelf) return this
        val left = box.left().coerceAtLeast(0f)
        val top = box.top().coerceAtLeast(0f)
        val right = (box.left() + box.width).coerceAtMost(1f)
        val bottom = (box.top() + box.height).coerceAtMost(1f)
        if (left == box.left() && top == box.top() && right == box.left() + box.width && bottom == box.top() + box.height) return this
        if (right - left < MIN_PRIMARY_HEIGHT || bottom - top < MIN_PRIMARY_HEIGHT) return this
        report.adjusted(view, key, EsdeTranslationNote.KeptOnScreen)
        val width = right - left
        val height = bottom - top
        return movedTo(ThemeRect(left + box.originX * width, top + box.originY * height, width, height, box.originX, box.originY))
    }

    /**
     * ES-DE's carousel box only has to hold its items; Jarn's shelf also needs room for the focus
     * float and any captions. Grows the box around its middle to fit the focused item at ES-DE's size.
     */
    private fun ThemeRect.tallEnoughFor(element: EsdeElementAcrossSystems, scale: Float, captions: Boolean): ThemeRect {
        val itemHeight = element.pair("itemSize")?.second?.takeIf { it > 0f } ?: DEFAULT_CAROUSEL_ITEM_HEIGHT
        val needed = itemHeight * scale + SHELF_FOCUS_ROOM + if (captions) SHELF_CAPTION_ROOM else 0f
        if (height >= needed) return this
        val top = top() - (needed - height) / 2f
        return copy(y = top + originY * needed, height = needed)
    }

    private fun gridOf(
        element: EsdeElementAcrossSystems,
        view: EsdeView,
        aspect: Float,
        report: EsdeReportBuilder,
        artwork: Boolean,
    ): ThemePrimary.Grid {
        val box = element.rect(DefaultBox.width to DefaultBox.height).rect.withDefaultPos(element, DefaultBox)
        val (itemWidth, itemHeight) = element.pair("itemSize") ?: (DEFAULT_GRID_ITEM_WIDTH to DEFAULT_GRID_ITEM_HEIGHT)
        val spacing = element.pair("itemSpacing")?.first ?: DEFAULT_GRID_SPACING
        val columns = (box.width / (itemWidth + spacing).coerceAtLeast(0.01f)).roundToInt()
        return ThemePrimary.Grid(
            box = box,
            art = primaryArt(element, view, report, artwork),
            columns = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS),
            itemAspect = if (itemHeight > 0f) itemWidth * aspect / itemHeight else 1f,
            spacing = (spacing / box.width).coerceIn(0f, 1f),
            artTint = element.themeTint(IMAGE_TINT_PREFIX),
            focusedArtTint = element.selectedThemeTint(IMAGE_TINT_PREFIX),
            unfocusedArtSaturation = element.unfocusedLevel("unfocusedItemSaturation"),
            unfocusedArtDimming = element.unfocusedLevel("unfocusedItemDimming"),
            itemFit = element.itemFit(),
            wholeRows = true,
        )
    }

    private fun textListOf(element: EsdeElementAcrossSystems): ThemePrimary.List {
        val box = element.rect(DefaultBox.width to DefaultBox.height).rect.withDefaultPos(element, DefaultBox)
        val lineHeight = (element.float("fontSize") ?: DEFAULT_LIST_FONT_SIZE) *
            (element.float("lineSpacing") ?: DEFAULT_LIST_LINE_SPACING)
        val readableRows = (box.height * ESDE_REFERENCE_STAGE_DP / MIN_LIST_ROW_DP).toInt()
        return ThemePrimary.List(
            box = box,
            rows = minOf(linesThatFit(box.height, lineHeight), readableRows).coerceIn(MIN_ROWS, MAX_ROWS),
            align = alignOf(element.props["horizontalAlignment"]),
            rowStyle = rowStyleOf(element, box),
        )
    }

    /** A thin column whose theme font is smaller than Jarn's row text steps down a size, so names fit as in ES-DE. */
    private fun rowStyleOf(element: EsdeElementAcrossSystems, box: ThemeRect): ThemeTextRole? {
        val fontDp = (element.float("fontSize") ?: DEFAULT_LIST_FONT_SIZE) * ESDE_REFERENCE_STAGE_DP
        return ThemeTextRole.CaptionStrong.takeIf { box.width < THIN_LIST_WIDTH && fontDp < roleFontDp(ThemeTextRole.Label) }
    }

    /** An unfocused item's saturation or dimming, 0 to 1; null when it leaves the item as it is. */
    private fun EsdeElementAcrossSystems.unfocusedLevel(property: String): Float? =
        float(property)?.coerceIn(0f, 1f)?.takeIf { it < 1f }

    /** A primary with no pos or size takes ES-DE's default placement for its type. */
    private fun ThemeRect.withDefaultPos(element: EsdeElementAcrossSystems, default: ThemeRect): ThemeRect =
        if (element.props["pos"] == null && element.props["size"] == null) default else this

    /**
     * Games show their imageType; systems show a static image, which per system means the
     * system's logo, or its art when the carousel shows artwork beside a logo of its own.
     */
    private fun primaryArt(element: EsdeElementAcrossSystems, view: EsdeView, report: EsdeReportBuilder, artwork: Boolean): ThemePicture? {
        mediaKindsOf(element.props["imageType"]).firstOrNull { it != null }?.let { return ThemePicture.GameMedia(it) }
        val path = element.props["staticImage"]?.ifBlank { null } ?: return null
        if (element.varies("staticImage")) {
            report.adjusted(view, element.key, EsdeTranslationNote.PerSystemFileAsSystemArt)
            return ThemePicture.SystemArt(if (artwork) SystemArtKind.Art else SystemArtKind.Logo)
        }
        return report.asset(themeFilePath(path))
    }

    /**
     * Keeps the top [band] of the Systems view free; full-width backdrops may still sit behind it,
     * but frames over smaller art ([overlayFrameIds]) move with what they frame.
     * When anything starts inside the band, the whole layout moves down as one, squeezed from the
     * screen into the room under the band, so pieces keep their order and never start to overlap.
     */
    private fun ViewSpec.clearOfBand(band: Float, report: EsdeReportBuilder): ViewSpec {
        val placed = layers.filterNot { it.isBackdrop() }.map { it.rect } + primary.box
        if (placed.none { it.top() < band - FIT_SLACK }) return this
        report.adjusted(EsdeView.System, null, EsdeTranslationNote.MovedBelowHeaderBand)
        val factor = 1f - band
        fun ThemeRect.belowBand(): ThemeRect {
            val newHeight = height * factor
            return copy(y = band + top().coerceAtLeast(0f) * factor + originY * newHeight, height = newHeight)
        }
        val frames = layers.overlayFrameIds()
        return copy(
            primary = primary.withBox(primary.box.belowBand()),
            layers = layers.map { layer -> if (layer.staysPut(frames)) layer else layer.withRect(layer.rect.belowBand()).withFittedRole() },
        )
    }

    private fun ThemeLayer.staysPut(frames: Set<String>): Boolean = isBackdrop() && id !in frames

    private fun ThemePrimary.withBox(box: ThemeRect): ThemePrimary = when (this) {
        is ThemePrimary.Shelf -> copy(box = box)
        is ThemePrimary.Grid -> copy(box = box)
        is ThemePrimary.List -> copy(box = box)
    }
}

/**
 * Parses [themeDir] for [systems] and translates it, with a second, narrow parse when the theme
 * declares a narrow aspect ratio. Blocking file IO; call off the main thread.
 */
fun EsdeThemeParser.translate(
    themeDir: File,
    systems: List<EsdeSystemRef>,
    selection: EsdeThemeSelection,
    options: EsdeTranslateOptions,
    plainCheck: EsdePlainImageCheck = EsdePlainImageCheck.sampled(themeDir),
): EsdeTranslation {
    val model = parse(themeDir, systems, selection)
    return EsdeThemeTranslator.translate(model, options, narrowModelOf(themeDir, systems, model), plainCheck)
}

/** [model] parsed again with the theme's narrow aspect ratio, or null when it declares none other. */
fun EsdeThemeParser.narrowModelOf(themeDir: File, systems: List<EsdeSystemRef>, model: EsdeThemeModel): EsdeThemeModel? {
    if (model.isLegacy) return null
    val narrowRatio = narrowAspectRatioOf(model.capabilities)?.takeUnless { it == model.selection.aspectRatio }
    return narrowRatio?.let { parse(themeDir, systems, model.selection.copy(aspectRatio = it)) }
}
