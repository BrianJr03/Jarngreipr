package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.GameTextField
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.SystemTextField
import jr.brian.core.model.theme.THEME_NARROW_ASPECT
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemePrimaryPatch
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeViewPatch
import jr.brian.core.model.theme.ThemeVisibleWhen
import jr.brian.core.model.theme.ViewSpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val SAME_ROW = 0.005f
private const val MAX_STACK_GAP = 0.03f
/** Rows may reach this far into the next one and still stack; the stack then cuts them to fit. */
private const val MAX_STACK_OVERLAP = 0.08f
private const val MAX_ROW_GAP = 0.1f
private const val MIN_STACK_ROWS = 2
private const val PAIR_OVERLAP = 0.5f
private const val LABEL_COLON = ":"
private const val MIN_STEM = 3
/** Trailing words that say what part of a pair an element is, not what it shows. */
private val ROLE_WORDS = setOf("label", "data", "value", "text", "number", "num", "icon")
private const val WIDE_SCREEN_ASPECT = 16f / 9f
private const val NARROW_SCREEN_ASPECT = 1240f / 1080f

/** The declared aspect ratio closest to the 16:9 top screen, what ES-DE's automatic choice would pick there. */
fun wideAspectRatioOf(capabilities: EsdeThemeCapabilities): String? =
    capabilities.aspectRatios.minByOrNull { abs(aspectOf(it) - WIDE_SCREEN_ASPECT) }

/**
 * The theme's declared aspect ratio Jarn uses for narrow screens: the landscape ratio below
 * [THEME_NARROW_ASPECT] closest to the 1240:1080 bottom screen. Null when the theme has none.
 */
fun narrowAspectRatioOf(capabilities: EsdeThemeCapabilities): String? =
    capabilities.aspectRatios.filter { aspectOf(it) in 1f..<THEME_NARROW_ASPECT }
        .minByOrNull { abs(aspectOf(it) - NARROW_SCREEN_ASPECT) }

/**
 * Text, dates and ratings in rows that sit right under each other and share a column become one
 * stack, so an empty row (no rating, no developer) gives its room to the next instead of a hole.
 */
internal fun List<ThemeLayer>.stacked(view: EsdeView, report: EsdeReportBuilder): List<ThemeLayer> {
    val candidates = filter { it.isStackable() }.sortedBy { it.rect.top() }
    val stackOf = HashMap<String, String>()
    val heightCap = HashMap<String, Float>()
    var group = mutableListOf<ThemeLayer>()
    fun close() {
        val rows = group.map { it.rect.top() }.fold(mutableListOf<Float>()) { tops, top ->
            if (tops.none { abs(it - top) <= SAME_ROW }) tops += top
            tops
        }
        if (rows.size >= MIN_STACK_ROWS) {
            group.forEach { member ->
                stackOf[member.id] = "stack-${group.first().id}"
                rows.filter { it > member.rect.top() + SAME_ROW }.minOrNull()?.let { heightCap[member.id] = it - member.rect.top() }
            }
        }
        group = mutableListOf()
    }
    candidates.forEach { layer ->
        if (group.isNotEmpty() && !group.canTake(layer)) close()
        group += layer
    }
    close()
    if (stackOf.isNotEmpty()) report.adjusted(view, null, EsdeTranslationNote.StackedDetails)
    return map { layer -> stackOf[layer.id]?.let { layer.inStack(it, heightCap[layer.id]) } ?: layer }
}

private fun ThemeLayer.isStackable(): Boolean =
    (this is ThemeLayer.Text || this is ThemeLayer.Date || this is ThemeLayer.Rating) && !inSlot

private fun List<ThemeLayer>.canTake(layer: ThemeLayer): Boolean {
    val lastTop = maxOf { it.rect.top() }
    val lastRow = filter { abs(it.rect.top() - lastTop) <= SAME_ROW }
    val left = minOf { it.rect.left() }
    val right = maxOf { it.rect.left() + it.rect.width }
    val horizontalGap = max(left, layer.rect.left()) - min(right, layer.rect.left() + layer.rect.width)
    if (abs(layer.rect.top() - lastTop) <= SAME_ROW) return horizontalGap <= MAX_ROW_GAP
    if (horizontalGap >= 0f) return false
    val gap = layer.rect.top() - lastRow.maxOf { it.rect.top() + it.rect.height }
    return gap in -MAX_STACK_OVERLAP..(if (layer.isDescription()) MAX_ROW_GAP else MAX_STACK_GAP)
}

/** A description under a column of details closes the stack, so grown rows push it down instead of covering it. */
private fun ThemeLayer.isDescription(): Boolean =
    this is ThemeLayer.Text && content == ThemeText.Game(GameTextField.Description)

/**
 * Stack members sit at the top of their rect, so the room they don't use flows to the rows below.
 * A member that reaches into the next row is cut to end where it starts ([maxHeight]), with its
 * text stepping down to a role that still fits, so rows never draw over each other.
 */
private fun ThemeLayer.inStack(name: String, maxHeight: Float?): ThemeLayer {
    val rect = maxHeight?.takeIf { it < rect.height }?.let { rect.copy(y = rect.top() + rect.originY * it, height = it) } ?: rect
    return when (this) {
        is ThemeLayer.Text -> copy(rect = rect, stack = name, verticalAlign = ThemeAlign.Start, style = fittedRole(style, rect.height))
        is ThemeLayer.Date -> copy(rect = rect, stack = name, verticalAlign = ThemeAlign.Start, style = fittedRole(style, rect.height))
        is ThemeLayer.Rating -> copy(rect = rect, stack = name)
        else -> this
    }
}

/**
 * Fixed text is often a label for a value next to it ("Favorites:" before a yes/no). When that
 * value was left out the label goes too: its partner by name ("fave2" and "fave1", "playTime" and
 * "playTimeNumber") is among [leftOut], or, for text ending in a colon, nothing else sits on its row.
 */
internal fun List<ThemeLayer>.withoutOrphanLabels(
    view: EsdeView,
    leftOut: List<EsdeElementKey>,
    report: EsdeReportBuilder,
): List<ThemeLayer> {
    val values = filter { it.isValue() }
    val orphans = filterIsInstance<ThemeLayer.Text>().filter { label ->
        val text = (label.content as? ThemeText.Static)?.text?.trim() ?: return@filter false
        val name = label.id.substringAfter('-')
        val partnerLeftOut = leftOut.any { it.name != name && namesPair(it.name, name) } && values.none { namesPair(it.id.substringAfter('-'), name) }
        partnerLeftOut || (text.endsWith(LABEL_COLON) && values.none { it.rect.sharesRowWith(label.rect) })
    }
    if (orphans.isEmpty()) return this
    orphans.forEach { report.dropped(view, EsdeElementKey("text", it.id.substringAfter('-')), EsdeTranslationNote.LabelWithoutValue) }
    val ids = orphans.mapTo(HashSet()) { it.id }
    return filterNot { it.id in ids }
}

/**
 * Same name once trailing digits go, or one name extending the other; or, with a trailing role
 * word ("label", "data", "icon") gone too, the same name or one ending with the other as a word:
 * "playtime-label" and "playtime-data" pair, and so do "players-icon" and "game-players".
 */
internal fun namesPair(a: String, b: String): Boolean {
    val stemA = a.lowercase().trimEnd { it.isDigit() }
    val stemB = b.lowercase().trimEnd { it.isDigit() }
    if (stemA.length < MIN_STEM || stemB.length < MIN_STEM) return false
    if (stemA == stemB || stemA.startsWith(stemB) || stemB.startsWith(stemA)) return true
    val wordA = stemA.withoutRoleWord()
    val wordB = stemB.withoutRoleWord()
    if (wordA.length < MIN_STEM || wordB.length < MIN_STEM) return false
    return wordA == wordB || wordA.endsWithWord(wordB) || wordB.endsWithWord(wordA)
}

private fun String.withoutRoleWord(): String {
    val last = split('-', '_').last()
    return if (last != this && last in ROLE_WORDS) dropLast(last.length + 1) else this
}

/** "game-players" ends with the word "players". */
private fun String.endsWithWord(word: String): Boolean = endsWith("-$word") || endsWith("_$word")

internal fun ThemeRect.sharesRowWith(other: ThemeRect): Boolean {
    val center = top() + height / 2f
    val otherCenter = other.top() + other.height / 2f
    return abs(center - otherCenter) <= max(height, other.height) / 2f
}

/**
 * ES-DE themes often put a system's logo and its name in the same spot and rely on the missing
 * logo file to show the name. Jarn shows the logo when the system has one and the name otherwise.
 */
internal fun List<ThemeLayer>.logoOrName(view: EsdeView, report: EsdeReportBuilder): List<ThemeLayer> {
    val logos = filterIsInstance<ThemeLayer.Picture>().filter { it.source == ThemePicture.SystemArt(SystemArtKind.Logo) }
    val names = filterIsInstance<ThemeLayer.Text>().filter { it.isSystemName() }
    val pairs = logos.mapNotNull { logo -> names.firstOrNull { it.rect.overlapShare(logo.rect) >= PAIR_OVERLAP }?.let { logo.id to it.id } }
    if (pairs.isEmpty()) return this
    report.adjusted(view, null, EsdeTranslationNote.NameWhenNoLogo)
    val logoIds = pairs.map { it.first }.toSet()
    val nameIds = pairs.map { it.second }.toSet()
    return map { layer ->
        when (layer.id) {
            in logoIds -> (layer as ThemeLayer.Picture).copy(visibleWhen = layer.visibleWhen.withLogo(missing = false))
            in nameIds -> (layer as ThemeLayer.Text).copy(visibleWhen = layer.visibleWhen.withLogo(missing = true))
            else -> layer
        }
    }
}

private fun ThemeLayer.Text.isSystemName(): Boolean =
    content == ThemeText.System(SystemTextField.Title) || content == ThemeText.Game(GameTextField.SystemTitle)

private fun ThemeVisibleWhen?.withLogo(missing: Boolean): ThemeVisibleWhen =
    (this ?: ThemeVisibleWhen()).copy(hasSystemArt = SystemArtKind.Logo, missing = missing)

/** How much of the smaller rect the two share, 0 to 1. */
private fun ThemeRect.overlapShare(other: ThemeRect): Float {
    val width = min(left() + this.width, other.left() + other.width) - max(left(), other.left())
    val height = min(top() + this.height, other.top() + other.height) - max(top(), other.top())
    if (width <= 0f || height <= 0f) return 0f
    return width * height / min(this.width * this.height, other.width * other.height)
}

/**
 * The [narrow] translation as a patch on [wide]: changed primary settings, changed or new layers,
 * and hidden layers. Null when nothing differs. A narrow layout that swaps the list type keeps the
 * wide one and patches only the layers.
 */
internal fun narrowPatch(wide: ViewSpec, narrow: ViewSpec, view: EsdeView, report: EsdeReportBuilder): ThemeViewPatch? {
    val primary = primaryPatch(wide.primary, narrow.primary)
    if (wide.primary::class != narrow.primary::class) report.adjusted(view, null, EsdeTranslationNote.NarrowListTypeKept)
    val wideById = wide.layers.associateBy { it.id }
    val layers = narrow.layers.fittedToNarrow(wide.layers).filter { wideById[it.id] != it }
    val narrowIds = narrow.layers.mapTo(HashSet()) { it.id }
    val hide = wide.layers.map { it.id }.filter { it !in narrowIds }
    if (primary == null && layers.isEmpty() && hide.isEmpty()) return null
    report.adjusted(view, null, EsdeTranslationNote.NarrowScreenLayout)
    return ThemeViewPatch(primary = primary, layers = layers, hide = hide)
}

private fun primaryPatch(wide: ThemePrimary, narrow: ThemePrimary): ThemePrimaryPatch? {
    fun <T> changed(a: T, b: T): T? = b.takeIf { it != a }
    val patch = when {
        wide is ThemePrimary.Shelf && narrow is ThemePrimary.Shelf -> ThemePrimaryPatch(
            box = changed(wide.box, narrow.box),
            itemsBefore = changed(wide.itemsBefore, narrow.itemsBefore),
            itemsAfter = changed(wide.itemsAfter, narrow.itemsAfter),
            focusedScale = changed(wide.focusedScale, narrow.focusedScale),
            showTitle = changed(wide.showTitle, narrow.showTitle),
            focusX = changed(wide.focusX, narrow.focusX),
            focusY = changed(wide.focusY, narrow.focusY),
            maxItemCount = changed(wide.maxItemCount, narrow.maxItemCount),
        )
        wide is ThemePrimary.Grid && narrow is ThemePrimary.Grid -> ThemePrimaryPatch(
            box = changed(wide.box, narrow.box),
            columns = changed(wide.columns, narrow.columns),
            itemAspect = changed(wide.itemAspect, narrow.itemAspect),
            spacing = changed(wide.spacing, narrow.spacing),
            showTitle = changed(wide.showTitle, narrow.showTitle),
        )
        wide is ThemePrimary.List && narrow is ThemePrimary.List -> ThemePrimaryPatch(
            box = changed(wide.box, narrow.box),
            rows = changed(wide.rows, narrow.rows),
        )
        else -> ThemePrimaryPatch()
    }
    return patch.takeUnless { it == ThemePrimaryPatch() }
}

internal fun ThemeRect.left(): Float = x - originX * width

/**
 * Ids of full-width pictures drawn over smaller art (a cabinet over its video, a TV over its
 * screen). When the layout is squeezed these move and scale with the rest, so what shows through
 * their holes stays in them.
 */
internal fun List<ThemeLayer>.overlayFrameIds(): Set<String> = filter { it is ThemeLayer.Picture && it.isBackdrop() }
    .filter { frame -> isOverlayFrame(frame, this, { it.z.toFloat() }) { part, over -> part.isFramedBy(over) } }
    .mapTo(HashSet()) { it.id }

internal fun ThemeLayer.isFramedBy(frame: ThemeLayer): Boolean {
    if (isBackdrop() || isStackable() || this is ThemeLayer.Panel) return false
    val centerX = rect.left() + rect.width / 2f
    val centerY = rect.top() + rect.height / 2f
    val frameLeft = frame.rect.left()
    val frameTop = frame.rect.top()
    return centerX in frameLeft..frameLeft + frame.rect.width && centerY in frameTop..frameTop + frame.rect.height
}
