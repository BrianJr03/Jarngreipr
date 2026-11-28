package jr.brian.frontend.look.esde

import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColorRole
import jr.brian.core.model.theme.ThemeColors
import jr.brian.core.model.theme.ThemeEdge
import jr.brian.core.model.theme.ThemeFade
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.model.theme.ThemeTintColors
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.ui.theme.JARN_READABLE_CONTRAST
import jr.brian.core.ui.theme.jarnBlend
import jr.brian.core.ui.theme.jarnContrastRatio
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val HEX_RGB = 6
private const val HEX_RGBA = 8
private const val CHANNEL_MAX = 255f
private const val WHITE_CHANNEL = 0.98f
private const val ACCENT_CHROMA = 0.25f
private const val BG_LIGHTNESS = 0.15f
private const val FADE_MIN_ALPHA_STEP = 0.1f
private const val FULL_FADE = 1f
private const val PLAIN_OPAQUE_SHARE = 0.9f
private const val PLAIN_CLOSE_SHARE = 0.95f
private const val PLAIN_CHANNEL_SPREAD = 24
private const val OPAQUE_ALPHA = 0x80

/** An ES-DE `color`, with its alpha, as 0 to 1 channels. */
internal data class EsdeTint(val red: Float, val green: Float, val blue: Float, val alpha: Float) {
    val isWhite: Boolean get() = red >= WHITE_CHANNEL && green >= WHITE_CHANNEL && blue >= WHITE_CHANNEL && alpha >= WHITE_CHANNEL
    private val chroma: Float get() = max(red, max(green, blue)) - min(red, min(green, blue))
    private val lightness: Float get() = max(red, max(green, blue))

    /** The Jarn role closest in spirit: a colorful tint is the accent, a near-black one the background. */
    val role: ThemeColorRole
        get() = when {
            chroma >= ACCENT_CHROMA -> ThemeColorRole.Accent
            lightness <= BG_LIGHTNESS -> ThemeColorRole.Bg
            else -> ThemeColorRole.Surface
        }
}

internal fun parseEsdeTint(value: String?): EsdeTint? {
    val hex = value?.trim()?.removePrefix("#") ?: return null
    if (hex.length != HEX_RGB && hex.length != HEX_RGBA) return null
    val bits = hex.toLongOrNull(16) ?: return null
    val rgba = if (hex.length == HEX_RGB) (bits shl 8) or 0xFF else bits
    fun channel(shift: Int) = ((rgba ushr shift) and 0xFF) / CHANNEL_MAX
    return EsdeTint(channel(24), channel(16), channel(8), channel(0))
}

/**
 * ES-DE multiplies an image by its `color`, fading to `colorEnd` along `gradientType`. The
 * stronger end picks the role; a fall in alpha becomes a [ThemeFade] toward the fainter edge.
 */
internal data class EsdeImageTint(val color: EsdeTint, val end: EsdeTint?, val vertical: Boolean) {
    val strong: EsdeTint get() = end?.takeIf { it.alpha > color.alpha } ?: color
    val alpha: Float get() = strong.alpha

    val fade: ThemeFade?
        get() {
            val endAlpha = end?.alpha ?: return null
            if (abs(endAlpha - color.alpha) < FADE_MIN_ALPHA_STEP) return null
            val edge = when {
                vertical && endAlpha < color.alpha -> ThemeEdge.Bottom
                vertical -> ThemeEdge.Top
                endAlpha < color.alpha -> ThemeEdge.End
                else -> ThemeEdge.Start
            }
            return ThemeFade(edge, FULL_FADE)
        }

    /** Jarn's tint: an end only when it differs from the start. */
    fun toThemeTint(): ThemeTint = ThemeTint(
        color = color.toThemeColor(),
        end = end?.takeIf { it != color }?.toThemeColor(),
        axis = if (vertical) ThemeAxis.Vertical else ThemeAxis.Horizontal,
    )

    companion object {
        /**
         * The element's tint, or null when it has none or only ES-DE's white, which leaves the image
         * as it is. [prefix] reads a carousel's or grid's `imageColor`, `imageColorEnd` and `imageGradientType`.
         */
        fun of(props: Map<String, String>, prefix: String = ""): EsdeImageTint? {
            val color = parseEsdeTint(props[tintKey(prefix, "color")])
            val end = parseEsdeTint(props[tintKey(prefix, "colorEnd")])
            if (color == null && end == null) return null
            val start = color ?: WHITE_TINT
            if (start.isWhite && (end == null || end.isWhite)) return null
            val vertical = props[tintKey(prefix, "gradientType")]?.trim()?.lowercase() == "vertical"
            return EsdeImageTint(start, end, vertical)
        }
    }
}

private val WHITE_TINT = EsdeTint(1f, 1f, 1f, 1f)
private val WHITE_COLOR = ThemeColor(0xFFFFFFFF.toInt())

private fun tintKey(prefix: String, name: String) = if (prefix.isEmpty()) name else prefix + name.replaceFirstChar(Char::uppercaseChar)

/**
 * The element's tint as Jarn's, with each system's own colors where they differ. A system the
 * theme doesn't tint keeps its picture white. Null when no system tints it.
 */
internal fun EsdeElementAcrossSystems.themeTint(prefix: String = ""): ThemeTint? {
    val perSystem = bySystem.map { (system, props) -> system.name to EsdeImageTint.of(props, prefix)?.toThemeTint() }
    val shared = perSystem.firstNotNullOfOrNull { it.second } ?: return null
    val sharedColors = ThemeTintColors(shared.color, shared.end)
    val own = perSystem
        .associate { (name, tint) -> name to (tint?.let { ThemeTintColors(it.color, it.end) } ?: ThemeTintColors(WHITE_COLOR)) }
        .filterValues { it != sharedColors }
    return shared.copy(systems = own)
}

private fun EsdeTint.toThemeColor(): ThemeColor {
    fun channel(value: Float) = (value * CHANNEL_MAX).roundToInt().coerceIn(0, CHANNEL_MAX.toInt())
    return ThemeColor((channel(alpha) shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue))
}

/**
 * Tells a plain fill (one flat color, which themes tint into a background or a band) from real art.
 * Null when it can't tell, for example an SVG or a missing file.
 */
fun interface EsdePlainImageCheck {
    fun isPlain(path: String): Boolean?

    /** The file's average opaque color as ARGB, or null when it can't tell. */
    fun tone(path: String): Int? = null

    /** The file's own width over height, or null when it can't tell. */
    fun aspect(path: String): Float? = null

    companion object {
        val Unknown = EsdePlainImageCheck { null }

        /** Reads the file's pixels from [themeDir] through [sampler]; each path is read once. */
        fun sampled(themeDir: File, sampler: EsdeColorSampler = AndroidEsdeColorSampler): EsdePlainImageCheck {
            val root = themeDir.canonicalFile
            val cache = HashMap<String, IntArray?>()
            val aspects = HashMap<String, Float?>()
            fun inTheme(path: String): File? = File(root, path).canonicalFile.takeIf { it.isFile && it.toPath().startsWith(root.toPath()) }
            fun pixels(path: String): IntArray? = cache.getOrPut(path) {
                val file = inTheme(path)?.takeUnless { it.extension.equals("svg", ignoreCase = true) }
                if (file == null) null else runCatching { sampler.pixels(file) }.getOrNull()
            }
            return object : EsdePlainImageCheck {
                override fun isPlain(path: String): Boolean? = pixels(path)?.let(::isNearUniform)
                override fun tone(path: String): Int? = pixels(path)?.let(::averageOpaque)
                override fun aspect(path: String): Float? = aspects.getOrPut(path) {
                    inTheme(path)?.let { runCatching { sampler.aspect(it) }.getOrNull() }
                }
            }
        }
    }
}

/** The average of the mostly opaque pixels, as opaque ARGB; null when there are none. */
internal fun averageOpaque(pixels: IntArray): Int? {
    val opaque = pixels.filter { (it ushr 24) >= OPAQUE_ALPHA }
    if (opaque.isEmpty()) return null
    fun mean(shift: Int) = opaque.sumOf { (it ushr shift) and 0xFF } / opaque.size
    return (0xFF shl 24) or (mean(16) shl 16) or (mean(8) shl 8) or mean(0)
}

/**
 * Almost every pixel opaque and within a small step of the average color. Real art (photos,
 * gradients, frames with a see-through hole, a starfield on transparency) fails one of the two.
 */
internal fun isNearUniform(pixels: IntArray): Boolean {
    if (pixels.isEmpty()) return false
    val opaque = pixels.filter { (it ushr 24) >= OPAQUE_ALPHA }
    if (opaque.size < pixels.size * PLAIN_OPAQUE_SHARE) return false
    fun mean(shift: Int) = opaque.sumOf { (it ushr shift) and 0xFF } / opaque.size
    val means = intArrayOf(mean(16), mean(8), mean(0))
    val close = opaque.count { pixel ->
        abs(((pixel ushr 16) and 0xFF) - means[0]) <= PLAIN_CHANNEL_SPREAD &&
            abs(((pixel ushr 8) and 0xFF) - means[1]) <= PLAIN_CHANNEL_SPREAD &&
            abs((pixel and 0xFF) - means[2]) <= PLAIN_CHANNEL_SPREAD
    }
    return close >= opaque.size * PLAIN_CLOSE_SHARE
}

/**
 * Which tinted theme files are plain fills. The pixels decide when they can be read; otherwise a
 * file the theme tints in two or more different colors counts as a fill, since art never is.
 */
internal class EsdeTintedFills(private val check: EsdePlainImageCheck, private val reused: Set<String>) {
    fun isPlain(path: String): Boolean = check.isPlain(path) ?: (path in reused)

    fun tone(path: String): Int? = check.tone(path)

    fun aspect(path: String): Float? = check.aspect(path)

    companion object {
        fun of(model: EsdeThemeModel, check: EsdePlainImageCheck): EsdeTintedFills {
            val reused = model.allElements()
                .filter { it.key.type == "image" && EsdeImageTint.of(it.props) != null }
                .mapNotNull { element -> element.props["path"]?.ifBlank { null }?.let { themeFilePath(it) to element.props["color"] + element.props["colorEnd"] } }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.distinct().size > 1 }
                .keys
            return EsdeTintedFills(check, reused)
        }
    }
}

/** An ES-DE image element with a tint that isn't ES-DE's white. */
internal fun EsdeElement.isTinted(): Boolean = key.type == "image" && EsdeImageTint.of(props) != null

/**
 * Accent fills behind or over the list, where Jarn's light item text and logos would be hard to
 * read, take the surface color instead. True in the second value when any changed.
 */
internal fun JarnThemeSpec.withReadableFills(): Pair<JarnThemeSpec, Boolean> {
    var changed = false
    fun ViewSpec.readable(): ViewSpec {
        fun List<ThemeLayer>.fixed() = map { layer ->
            if (layer is ThemeLayer.Panel && !tokens.colors.readsOver(layer) && layer.rect.overlaps(primary.box)) {
                changed = true
                layer.copy(color = ThemeColorRole.Surface)
            } else {
                layer
            }
        }
        return copy(layers = layers.fixed(), narrow = narrow?.let { it.copy(layers = it.layers.fixed()) })
    }
    val spec = copy(views = views.copy(systems = views.systems?.readable(), games = views.games?.readable()))
    return spec to changed
}

private fun ThemeColors.readsOver(panel: ThemeLayer.Panel): Boolean {
    if (panel.color != ThemeColorRole.Accent) return true
    val bgColor = Color(bg.argb)
    val fill = jarnBlend(Color(accent.argb).copy(alpha = panel.opacity.coerceIn(0f, 1f)), bgColor)
    return jarnContrastRatio(fill, Color(textHigh.argb)) >= JARN_READABLE_CONTRAST
}

private fun ThemeRect.overlaps(other: ThemeRect): Boolean {
    val width = min(left() + this.width, other.left() + other.width) - max(left(), other.left())
    val height = min(top() + this.height, other.top() + other.height) - max(top(), other.top())
    return width > 0f && height > 0f
}
