package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.stack
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** How far a fixed label may sit from the value it names and still join its row. */
private const val LABEL_GAP = 0.03f

/** An icon box this much wider than a square icon is a `maxSize` box, not the icon's own shape. */
private const val ICON_WIDE = 1.5f

/** Frames bigger than this are art or panels, not the plate around one value. */
private const val FRAME_MAX_AREA = 0.06f

/** A clock or status bar's slider may be this big; its size is often left to the picture and guessed. */
private const val CHROME_FRAME_MAX_AREA = 0.1f

/** ES-DE elements showing the time or the device's state, which Jarn's own top bar shows instead. */
internal val ESDE_CHROME_TYPES = setOf("clock", "systemstatus")

/** Text fainter than this, drawn big, is decoration (a large faded year) rather than a detail. */
private const val DECOR_TEXT_OPACITY = 0.8f

private val DECOR_TEXT_ROLES = setOf(ThemeTextRole.Display, ThemeTextRole.Title, ThemeTextRole.Heading)
private val DIVIDER_WORDS = setOf("line", "divider", "separator", "sep")

/** ES-DE elements that show info: when Jarn leaves one out, the frame drawn around it has nothing to frame. */
internal val ESDE_INFO_TYPES = setOf("text", "datetime", "rating", "clock", "systemstatus", "gamelistinfo", "badges")

/**
 * A fixed label beside a value ("x" before "1-4", "Players:" before the count) joins the value's
 * row: it takes the value's top and height, so a stack draws them on one line, and only as much
 * width as its words need, with the value starting after it instead of under it. When the next
 * value on the row leaves no room for both, the value is what the player needs, so the label goes.
 */
internal fun List<ThemeLayer>.withLabelsBesideValues(view: EsdeView, report: EsdeReportBuilder): List<ThemeLayer> {
    val out = toMutableList()
    val dropped = HashSet<String>()
    filterIsInstance<ThemeLayer.Text>().filter { it.content is ThemeText.Static && !it.inSlot }.forEach { label ->
        val text = (label.content as ThemeText.Static).text.trim()
        val value = out.filter { it.isValue() && it !is ThemeLayer.Rating && !it.inSlot && it.rect.sharesRowWith(label.rect) }
            .filter { gapBetween(it.rect, label.rect) <= LABEL_GAP && label.rect.left() <= it.rect.left() }
            .minByOrNull { abs(it.rect.left() - label.rect.left()) } ?: return@forEach
        val words = wordsWidth(text.length, label.style)
        val labelLeft = when (label.align) {
            ThemeAlign.Start -> label.rect.left()
            ThemeAlign.End -> label.rect.left() + label.rect.width - words
            ThemeAlign.Center -> label.rect.left() + (label.rect.width - words) / 2f
        }
        val valueRight = value.rect.left() + value.rect.width
        val roomRight = out.filter { it.isValue() && it.id != value.id && it.rect.sharesRowWith(value.rect) && it.rect.left() >= valueRight - LABEL_GAP }
            .minOfOrNull { it.rect.left() } ?: 1f
        if (labelLeft + words + wordsWidth(MIN_VALUE_GLYPHS, value.textRole) > roomRight) {
            report.dropped(view, label.elementKey(), EsdeTranslationNote.TextTooSmall)
            dropped += label.id
            return@forEach
        }
        val valueLeft = max(value.rect.left(), labelLeft + words)
        if (labelLeft < 0f || valueLeft >= valueRight) return@forEach
        val joined = label.copy(rect = label.rect.placed(labelLeft, value.rect.top(), words, value.rect.height))
        out[out.indexOfFirst { it.id == label.id }] = joined
        out[out.indexOfFirst { it.id == value.id }] =
            value.withRect(value.rect.placed(valueLeft, value.rect.top(), valueRight - valueLeft, value.rect.height))
    }
    return out.filterNot { it.id in dropped }
}

/**
 * ES-DE fits an icon into its `maxSize` box from the box's origin, so a square icon in a wide box
 * sits at the origin's side. Jarn would center it, onto the value beside it; the box narrows to
 * the square icon at the same side instead. [aspect] is the theme's width over height.
 */
internal fun List<ThemeLayer>.withIconsAtTheirSpot(aspect: Float): List<ThemeLayer> = map { layer ->
    if (layer !is ThemeLayer.Picture || layer.fit != ThemeFit.Fit || !layer.isDecor() || "icon" !in layer.id.lowercase()) return@map layer
    val square = layer.rect.height / aspect
    if (layer.rect.width <= square * ICON_WIDE) return@map layer
    val left = layer.rect.left() + layer.rect.originX * (layer.rect.width - square)
    layer.copy(rect = layer.rect.placed(left, layer.rect.top(), square, layer.rect.height))
}

/**
 * Icons whose value is in a stack ride in it, so they stay beside their value when the rows move
 * and hide with it. Partners are found in [unstacked], the layers as placed before stacking: the
 * value the icon shows with (its `visibleWhen` field) first, else its partner by name or row. The
 * icon lines up with its value's first line, so it rides with that row and not a neighbor's.
 */
internal fun List<ThemeLayer>.withRidersInStacks(unstacked: List<ThemeLayer>): List<ThemeLayer> {
    val byId = associateBy { it.id }
    return map { layer ->
        if (layer !is ThemeLayer.Picture || layer.stack != null || !layer.isDecor()) return@map layer
        val partner = (layer.shownWithIn(unstacked) ?: layer.decorPartnerIn(unstacked))?.let { byId[it.id] } ?: return@map layer
        val stack = partner.stack ?: return@map layer
        val line = min(partner.rect.height, MIN_TEXT_ROOM)
        val top = partner.rect.top() + (line - layer.rect.height) / 2f
        layer.copy(stack = stack, z = partner.z, rect = layer.rect.placed(layer.rect.left(), top, layer.rect.width, layer.rect.height))
    }
}

/** The value this icon's `visibleWhen` waits for, nearest on its own row first. */
private fun ThemeLayer.shownWithIn(layers: List<ThemeLayer>): ThemeLayer? {
    val rule = visibleWhen ?: return null
    val matching = layers.filter { value ->
        when (value) {
            is ThemeLayer.Text -> rule.hasText != null && (value.content as? ThemeText.Game)?.field == rule.hasText
            is ThemeLayer.Date -> rule.hasDate != null && value.field == rule.hasDate
            else -> false
        }
    }
    return matching.minByOrNull { abs(it.rect.top() + it.rect.height / 2f - (rect.top() + rect.height / 2f)) + gapBetween(it.rect, rect).coerceAtLeast(0f) }
}

/** Divider lines laid between a stack's rows would cross them once the rows move, so they go. */
internal fun List<ThemeLayer>.withoutDividersInStacks(view: EsdeView, report: EsdeReportBuilder): List<ThemeLayer> {
    val stacks = stackBounds().values
    if (stacks.isEmpty()) return this
    val dividers = filter { layer ->
        layer.isDividerName() && !layer.isBackdrop() && layer.stack == null &&
            (layer is ThemeLayer.Panel || (layer is ThemeLayer.Picture && layer.source is ThemePicture.File)) &&
            stacks.any { it.overlapsBox(layer.rect) }
    }
    if (dividers.isEmpty()) return this
    dividers.forEach { report.dropped(view, it.elementKey(), EsdeTranslationNote.DividerInDetails) }
    val ids = dividers.mapTo(HashSet()) { it.id }
    return filterNot { it.id in ids }
}

private fun ThemeLayer.isDividerName(): Boolean =
    id.substringAfter('-').lowercase().split('-', '_', '.').any { it.trimEnd { c -> c.isDigit() } in DIVIDER_WORDS }

/**
 * A plate or picture framing info Jarn leaves out (a clock, a status bar, play time) would draw
 * empty, so it goes, with the icons and labels inside it. One that still frames a shown value stays.
 * A clock or status bar's frame may be bigger ([chrome]), as those often sit in a wide slider.
 */
internal fun List<ThemeLayer>.withoutEmptyFrames(
    view: EsdeView,
    leftOut: List<ThemeRect>,
    report: EsdeReportBuilder,
    chrome: List<ThemeRect> = emptyList(),
): List<ThemeLayer> {
    if (leftOut.isEmpty()) return this
    val values = filter { it.isValue() }
    val frames = filter { frame ->
        val framesLeftOut = (frame.isFrame() && leftOut.any { frame.rect.holdsMiddleOf(it) }) ||
            (frame.isFrame(CHROME_FRAME_MAX_AREA) && chrome.any { frame.rect.holdsMiddleOf(it) })
        framesLeftOut && values.none { frame.rect.holdsMiddleOf(it.rect) }
    }
    if (frames.isEmpty()) return this
    val inside = filter { layer ->
        layer !in frames && (layer.isDecor() || layer is ThemeLayer.Panel) && frames.any { it.rect.holdsMiddleOf(layer.rect) } &&
            layer.rect.area() < frames.maxOf { it.rect.area() }
    }
    frames.forEach { report.dropped(view, it.elementKey(), EsdeTranslationNote.FrameWithoutValue) }
    val ids = (frames + inside).mapTo(HashSet()) { it.id }
    return filterNot { it.id in ids }
}

private fun ThemeLayer.isFrame(maxArea: Float = FRAME_MAX_AREA): Boolean =
    !isBackdrop() && rect.area() <= maxArea &&
        (this is ThemeLayer.Panel || (this is ThemeLayer.Picture && source is ThemePicture.File))

private fun ThemeRect.holdsMiddleOf(other: ThemeRect): Boolean {
    val x = other.left() + other.width / 2f
    val y = other.top() + other.height / 2f
    return x >= left() && x <= left() + width && y >= top() && y <= top() + height
}

/** Big faded text (a large year) laid over a stack draws behind it, as a backdrop for the details. */
internal fun List<ThemeLayer>.withDecorTextBehindStacks(): List<ThemeLayer> {
    val stacks = filter { it.stack != null }.groupBy { it.stack!! }.values
    if (stacks.isEmpty()) return this
    return map { layer ->
        if (layer.stack != null || !layer.isDecorText()) return@map layer
        val below = stacks.filter { members -> members.any { it.rect.overlapsBox(layer.rect) } }.minOfOrNull { members -> members.minOf { it.z } }
        if (below == null || layer.z < below) return@map layer
        when (layer) {
            is ThemeLayer.Text -> layer.copy(z = below - 1)
            is ThemeLayer.Date -> layer.copy(z = below - 1)
            else -> layer
        }
    }
}

/** Big faded text drawn as decoration behind the details, not a detail of its own. */
internal fun ThemeLayer.isDecorText(): Boolean = isDetail() && opacity < DECOR_TEXT_OPACITY && textRole in DECOR_TEXT_ROLES

/** Each stack's rows as one rect, by stack name. Pictures riding along don't count. */
internal fun List<ThemeLayer>.stackBounds(): Map<String, ThemeRect> =
    filter { it.stack != null && it !is ThemeLayer.Picture }.groupBy { it.stack!! }.mapValues { (_, members) ->
        members.map { it.rect }.reduce { a, b -> a.union(b) }
    }

internal fun ThemeRect.union(other: ThemeRect): ThemeRect {
    val left = min(left(), other.left())
    val top = min(top(), other.top())
    val right = max(left() + width, other.left() + other.width)
    val bottom = max(top() + height, other.top() + other.height)
    return ThemeRect(left, top, right - left, bottom - top)
}
