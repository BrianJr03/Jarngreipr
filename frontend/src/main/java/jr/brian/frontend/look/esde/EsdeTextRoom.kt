package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.ThemeVisibleWhen
import jr.brian.core.model.theme.ViewSpec
import kotlin.math.max
import kotlin.math.min

private const val BACKDROP_WIDTH = 0.95f
private const val ROOM_SLACK = 0.0005f

/** A rough average glyph width of Jarn's UI font, in ems, for sizing fixed text. */
private const val GLYPH_EM = 0.55f

/** Glyph advances in ems for [textWidth], from Jarn's UI font (Roboto). */
private const val CAPITAL_EM = 0.66f
private const val SMALL_EM = 0.54f
private const val THIN_EM = 0.25f
private const val SLIM_EM = 0.34f
private const val BROAD_EM = 0.88f
private const val WIDE_EM = 0.76f
private const val THIN_GLYPHS = "ijlI.,:;'!|"
private const val SLIM_GLYPHS = "frt()-/\""
private const val BROAD_GLYPHS = "mMW"
private const val WIDE_GLYPHS = "w%@"

/** Headroom on [textWidth], so a fixed label is never measured a hair short and cut. */
private const val TEXT_WIDTH_HEADROOM = 1.03f

/** Pictures at most this big are icons and other small decor rather than art. */
private const val DECOR_MAX_AREA = 0.01f

/** Text growing for room keeps clear of pictures up to this big; bigger art may sit under text. */
private const val ROOM_PICTURE_MAX_AREA = 0.05f

/** How far an icon or label may sit from the value it marks, as a fraction of the screen width. */
private const val PARTNER_GAP = 0.03f

private val VALUE_TYPES = setOf("text", "datetime", "rating")

internal fun ThemeLayer.isBackdrop(): Boolean =
    (this is ThemeLayer.Picture || this is ThemeLayer.Panel || this is ThemeLayer.Video) && rect.width >= BACKDROP_WIDTH

internal fun ThemeLayer.withRect(rect: ThemeRect): ThemeLayer = when (this) {
    is ThemeLayer.Picture -> copy(rect = rect)
    is ThemeLayer.Text -> copy(rect = rect)
    is ThemeLayer.Rating -> copy(rect = rect)
    is ThemeLayer.Date -> copy(rect = rect)
    is ThemeLayer.Panel -> copy(rect = rect)
    is ThemeLayer.Video -> copy(rect = rect)
}

/** Text steps down to a role whose line, on its plate, fits its rect, and keeps only the lines that fit. */
internal fun ThemeLayer.withFittedRole(): ThemeLayer = when (this) {
    is ThemeLayer.Text -> fittedRole(style, rect.height).let { role ->
        copy(style = role, maxLines = min(maxLines, roleLinesThatFit(role, rect.height)).coerceAtLeast(1))
    }
    is ThemeLayer.Date -> copy(style = fittedRole(style, rect.height))
    else -> this
}

internal fun ThemeLayer.elementKey() = EsdeElementKey(id.substringBefore('-'), id.substringAfter('-'))

/**
 * Text, dates and rating stars the layout left too little room for would draw cut off. Fixed text too narrow
 * for its words widens away from its alignment; anything shorter than one line on its plate
 * grows to one line, around its spot or else down or up from it. Room is taken only where it
 * covers no other text or small picture, or from taller text next to it that keeps a line
 * (a stack flows its rows, so its members always grow taller). Text with nowhere to grow is
 * dropped and reported.
 */
internal fun ViewSpec.withReadableText(view: EsdeView, report: EsdeReportBuilder, bottom: Float = 1f): ViewSpec {
    val out = layers.toMutableList()
    val area = TextArea(primary.box, bottom)
    var changed = false
    layers.filter { (it.isDetail() || it is ThemeLayer.Rating) && !it.inSlot }.forEach { layer ->
        val index = out.indexOfFirst { it.id == layer.id }
        val original = out[index]
        val others = out.filterIndexed { i, _ -> i != index }
        val room = original.wideEnough(others, area)?.tallEnough(others, area)
        when {
            room == null -> {
                report.dropped(view, original.elementKey(), EsdeTranslationNote.TextTooSmall)
                out.removeAt(index)
            }
            room.layer.rect != original.rect -> {
                report.adjusted(view, original.elementKey(), EsdeTranslationNote.TextRoomGrown)
                out[index] = room.layer.withFittedRole()
                room.yielded.forEach { given ->
                    report.adjusted(view, given.elementKey(), EsdeTranslationNote.TextRoomShared)
                    out[out.indexOfFirst { it.id == given.id }] = given
                }
            }
            else -> return@forEach
        }
        changed = true
    }
    return if (changed) copy(layers = out) else this
}

internal fun ThemeLayer.isDetail(): Boolean = this is ThemeLayer.Text || this is ThemeLayer.Date

/** Where text may grow: above [bottom], and preferably off the [primary] list. */
private class TextArea(val primary: ThemeRect, val bottom: Float)

/** Fixed text as wide as its words need, or null when no direction has room. */
private fun ThemeLayer.wideEnough(others: List<ThemeLayer>, area: TextArea): ThemeLayer? {
    val text = ((this as? ThemeLayer.Text)?.content as? ThemeText.Static)?.text?.trim() ?: return this
    val needed = textWidth(text, textRole)
    if (rect.width + ROOM_SLACK >= needed) return this
    val left = rect.left()
    val right = left + rect.width
    val tries = when (textAlign) {
        ThemeAlign.End -> listOf(right - needed, left + (rect.width - needed) / 2f, left)
        ThemeAlign.Center -> listOf(left + (rect.width - needed) / 2f, right - needed, left)
        ThemeAlign.Start -> listOf(left, left + (rect.width - needed) / 2f, right - needed)
    }
    return tries.map { rect.placed(it, rect.top(), needed, rect.height) }
        .firstOrNull { it.fitsIn(area) && others.none { other -> other.blocksRoom(it) } }
        ?.let { withRect(it) }
}

/** How wide [glyphs] characters of [role] are on their plate, as a fraction of the screen width. */
internal fun wordsWidth(glyphs: Int, role: ThemeTextRole): Float =
    (glyphs * GLYPH_EM * roleFontDp(role) + TEXT_PLATE_WIDTH_DP) / ESDE_REFERENCE_STAGE_WIDTH_DP

/**
 * How wide [text] of [role] draws on its plate, as a fraction of the screen width, from the
 * advances of Jarn's UI font glyph by glyph, at least one letter wide, with a little headroom.
 */
internal fun textWidth(text: String, role: ThemeTextRole): Float {
    val ems = max(text.sumOf { glyphEm(it).toDouble() }.toFloat(), SMALL_EM) * TEXT_WIDTH_HEADROOM
    return (ems * roleFontDp(role) + TEXT_PLATE_WIDTH_DP) / ESDE_REFERENCE_STAGE_WIDTH_DP
}

private fun glyphEm(glyph: Char): Float = when {
    glyph in BROAD_GLYPHS -> BROAD_EM
    glyph in WIDE_GLYPHS -> WIDE_EM
    glyph in THIN_GLYPHS || glyph.isWhitespace() -> THIN_EM
    glyph in SLIM_GLYPHS -> SLIM_EM
    glyph.isUpperCase() -> CAPITAL_EM
    else -> SMALL_EM
}

/** A layer with room to read, and the neighbors that gave it some. */
private class TextRoom(val layer: ThemeLayer, val yielded: List<ThemeLayer> = emptyList())

/** One line on its plate tall at least, or null when it has nowhere to grow. */
private fun ThemeLayer.tallEnough(others: List<ThemeLayer>, area: TextArea): TextRoom? {
    if (rect.height + ROOM_SLACK >= MIN_TEXT_ROOM) return TextRoom(this)
    val top = rect.top()
    val around = top + rect.originY * (rect.height - MIN_TEXT_ROOM)
    val all = listOf(around, top, top + rect.height - MIN_TEXT_ROOM).map { rect.placed(rect.left(), it, rect.width, MIN_TEXT_ROOM) }
    if (stackName != null) return TextRoom(withRect(all.first()))
    val tries = all.filter { it.fitsIn(area) }
    val clear = tries.filter { grown -> others.none { it.blocksRoom(grown) } }
    (clear.firstOrNull { !it.overlapsBox(area.primary) } ?: clear.firstOrNull())?.let { return TextRoom(withRect(it)) }
    tries.firstNotNullOfOrNull { grown -> roomGivenBy(others, grown) }?.let { return it }
    return tries.firstOrNull { grown -> others.none { it.isDetail() && it.rect.overlapsBox(grown) } }?.let { TextRoom(withRect(it)) }
}

/**
 * [grown], when everything in its way is text outside a stack that only the growing reaches (the
 * text didn't sit inside it to begin with) and that can step aside and keep a line.
 */
private fun ThemeLayer.roomGivenBy(others: List<ThemeLayer>, grown: ThemeRect): TextRoom? {
    val yielded = others.filter { it.blocksRoom(grown) }.map { blocker ->
        val text = (blocker as? ThemeLayer.Text)?.takeIf { it.stack == null && verticalOverlap(it.rect, rect) <= rect.height / 2f }
        text?.steppedAsideFrom(grown) ?: return null
    }
    return TextRoom(withRect(grown), yielded)
}

/** This text cut to start under [taken] (or end above it), or null when less than a line would be left. */
private fun ThemeLayer.Text.steppedAsideFrom(taken: ThemeRect): ThemeLayer? {
    val top = rect.top()
    val bottom = top + rect.height
    val cut = if (taken.top() <= top) {
        val newTop = taken.top() + taken.height
        rect.placed(rect.left(), newTop, rect.width, bottom - newTop)
    } else {
        rect.placed(rect.left(), top, rect.width, taken.top() - top)
    }
    return if (cut.height >= MIN_TEXT_ROOM) withRect(cut).withFittedRole() else null
}

internal val ThemeLayer.textRole: ThemeTextRole
    get() = when (this) {
        is ThemeLayer.Text -> style
        is ThemeLayer.Date -> style
        else -> ThemeTextRole.Caption
    }

internal val ThemeLayer.textAlign: ThemeAlign
    get() = when (this) {
        is ThemeLayer.Text -> align
        is ThemeLayer.Date -> align
        else -> ThemeAlign.Start
    }

private val ThemeLayer.stackName: String?
    get() = when (this) {
        is ThemeLayer.Text -> stack
        is ThemeLayer.Date -> stack
        is ThemeLayer.Rating -> stack
        else -> null
    }

private fun ThemeLayer.blocksRoom(rect: ThemeRect): Boolean {
    val counts = isDetail() || this is ThemeLayer.Rating ||
        ((this is ThemeLayer.Picture || this is ThemeLayer.Video) && !isBackdrop() && this.rect.area() <= ROOM_PICTURE_MAX_AREA)
    return counts && this.rect.overlapsBox(rect)
}

internal fun ThemeRect.area(): Float = width * height

private fun ThemeRect.fitsIn(area: TextArea): Boolean =
    left() >= -ROOM_SLACK && top() >= -ROOM_SLACK && left() + width <= 1f + ROOM_SLACK && top() + height <= area.bottom + ROOM_SLACK

internal fun verticalOverlap(a: ThemeRect, b: ThemeRect): Float =
    (min(a.top() + a.height, b.top() + b.height) - max(a.top(), b.top())).coerceAtLeast(0f)

/** This rect's origin, moved to start at [left], [top] with the given size. */
internal fun ThemeRect.placed(left: Float, top: Float, width: Float, height: Float): ThemeRect =
    copy(x = left + originX * width, y = top + originY * height, width = width, height = height)

internal fun ThemeRect.overlapsBox(other: ThemeRect): Boolean =
    left() < other.left() + other.width && other.left() < left() + width &&
        top() < other.top() + other.height && other.top() < top() + height

/**
 * Small icons and fixed labels mark a value beside them: its partner by name ("released" and
 * "released", "players-icon" and "players") or the nearest value on the same row. They show only
 * when that value does, so an empty release date doesn't leave a calendar icon floating. An icon
 * whose partner Jarn left out goes too.
 */
internal fun List<ThemeLayer>.withDecorPartners(
    view: EsdeView,
    leftOut: List<EsdeElementKey>,
    report: EsdeReportBuilder,
): List<ThemeLayer> {
    val values = filter { it.isValue() }
    return mapNotNull { layer ->
        if (!layer.isDecor()) return@mapNotNull layer
        val name = layer.id.substringAfter('-')
        val partnerLeftOut = layer is ThemeLayer.Picture && leftOut.any { it.type in VALUE_TYPES && namesPair(it.name, name) }
        val partner = values.firstOrNull { it.id != layer.id && namesPair(it.id.substringAfter('-'), name) }
            ?: values.takeUnless { partnerLeftOut }?.let { layer.rowPartnerIn(it) }
        if (partner == null) {
            if (!partnerLeftOut) return@mapNotNull layer
            report.dropped(view, layer.elementKey(), EsdeTranslationNote.IconWithoutValue)
            return@mapNotNull null
        }
        val rule = layer.visibleWhen ?: ThemeVisibleWhen()
        if (rule.missing || rule.hasText != null || rule.hasDate != null) return@mapNotNull layer
        val shown = when (partner) {
            is ThemeLayer.Text -> (partner.content as? ThemeText.Game)?.let { rule.copy(hasText = it.field) }
            is ThemeLayer.Date -> rule.copy(hasDate = partner.field)
            else -> null
        } ?: return@mapNotNull layer
        report.adjusted(view, layer.elementKey(), EsdeTranslationNote.ShownWithItsValue)
        layer.withVisibleWhen(shown)
    }
}

/** The value this icon or label marks: its partner by name, else the nearest value on its row. */
internal fun ThemeLayer.decorPartnerIn(layers: List<ThemeLayer>): ThemeLayer? {
    val values = layers.filter { it.isValue() && it.id != id }
    val name = id.substringAfter('-')
    return values.firstOrNull { namesPair(it.id.substringAfter('-'), name) } ?: rowPartnerIn(values)
}

private fun ThemeLayer.rowPartnerIn(values: List<ThemeLayer>): ThemeLayer? =
    values.filter { it.rect.sharesRowWith(rect) && gapBetween(it.rect, rect) <= PARTNER_GAP }.minByOrNull { gapBetween(it.rect, rect) }

internal fun ThemeLayer.isValue(): Boolean =
    (this is ThemeLayer.Text && content !is ThemeText.Static) || this is ThemeLayer.Date || this is ThemeLayer.Rating

internal fun ThemeLayer.isDecor(): Boolean = when (this) {
    is ThemeLayer.Picture -> source !is ThemePicture.GameMedia && !isBackdrop() && rect.area() <= DECOR_MAX_AREA
    is ThemeLayer.Text -> content is ThemeText.Static
    else -> false
}

internal fun gapBetween(a: ThemeRect, b: ThemeRect): Float =
    max(a.left(), b.left()) - min(a.left() + a.width, b.left() + b.width)

internal fun ThemeLayer.withVisibleWhen(rule: ThemeVisibleWhen): ThemeLayer = when (this) {
    is ThemeLayer.Picture -> copy(visibleWhen = rule)
    is ThemeLayer.Text -> copy(visibleWhen = rule)
    else -> this
}
