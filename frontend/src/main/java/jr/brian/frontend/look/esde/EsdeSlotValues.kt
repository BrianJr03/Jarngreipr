package jr.brian.frontend.look.esde

import androidx.compose.ui.graphics.toArgb
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeRect
import kotlin.math.min

/** A picture holding at least this many pieces of text is a panel with a slot for each. */
private const val SLOT_PANEL_MIN_TEXTS = 2

/** Pictures bigger than this are art the text sits on, not a panel drawn for it. */
private const val SLOT_PANEL_MAX_AREA = 0.2f

/** How far in from its aligned side a text's first glyph is taken to be. */
private const val GLYPH_INSET = 0.01f

/** ES-DE draws text black when the theme gives it no color. */
private val ESDE_DEFAULT_TEXT = ThemeColor(0xFF000000.toInt())

/**
 * Some themes draw one picture with a light slot for each detail (iiSU's details panel) or for a
 * label and its value, and set the text into those slots in their own color. Moving that text, or
 * plating it, leaves the slots empty and the text off them. Text over such a panel (a picture
 * marked `metadataElement`, or one holding several pieces of text) keeps the theme's place, its
 * vertical alignment and its color, and draws bare.
 */
internal fun List<ThemeLayer>.withTextInSlots(elements: List<EsdeElementAcrossSystems>): List<ThemeLayer> {
    val byId = elements.associateBy { "${it.key.type}-${it.key.name}" }
    val texts = filter { it.isDetail() }
    val panels = filterIsInstance<ThemeLayer.Picture>().filter { picture ->
        if (picture.source !is ThemePicture.File || picture.isBackdrop() || picture.rect.area() > SLOT_PANEL_MAX_AREA) return@filter false
        val held = texts.filter { it.z > picture.z && picture.rect.holdsStartOf(it) }
        held.any { it.isValue() } && (byId[picture.id]?.bool("metadataElement") == true || held.size >= SLOT_PANEL_MIN_TEXTS)
    }
    if (panels.isEmpty()) return this
    return map { layer ->
        if (!layer.isDetail() || panels.none { it.z < layer.z && it.rect.holdsStartOf(layer) }) return@map layer
        val element = byId[layer.id] ?: return@map layer
        val color = parseEsdeColor(element.props["color"])?.let { ThemeColor(it.toArgb()) } ?: ESDE_DEFAULT_TEXT
        val vertical = verticalAlignOf(element.props["verticalAlignment"])
        when (layer) {
            is ThemeLayer.Text -> layer.copy(slotColor = color, verticalAlign = vertical)
            is ThemeLayer.Date -> layer.copy(slotColor = color, verticalAlign = vertical)
            else -> layer
        }
    }
}

/**
 * Whether this rect holds where [text] starts drawing: its first glyph's side by its alignment
 * (a value's box is often much wider than its words), halfway down.
 */
private fun ThemeRect.holdsStartOf(text: ThemeLayer): Boolean {
    val box = text.rect
    val x = when (text.textAlign) {
        ThemeAlign.Start -> box.left() + min(GLYPH_INSET, box.width / 2f)
        ThemeAlign.End -> box.left() + box.width - min(GLYPH_INSET, box.width / 2f)
        ThemeAlign.Center -> box.left() + box.width / 2f
    }
    val y = box.top() + box.height / 2f
    return x >= left() && x <= left() + width && y >= top() && y <= top() + height
}

/** Text set into a theme picture's slot, which keeps its place. */
internal val ThemeLayer.inSlot: Boolean
    get() = (this as? ThemeLayer.Text)?.slotColor != null || (this as? ThemeLayer.Date)?.slotColor != null

/** ES-DE's `verticalAlignment` as Jarn's: top is the start, bottom the end. */
private fun verticalAlignOf(value: String?): ThemeAlign = when (value?.trim()?.lowercase()) {
    "top" -> ThemeAlign.Start
    "bottom" -> ThemeAlign.End
    else -> ThemeAlign.Center
}
