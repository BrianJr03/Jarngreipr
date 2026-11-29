package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.GameTextField
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.SystemTextField
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeCorner
import jr.brian.core.model.theme.ThemeDateField
import jr.brian.core.model.theme.ThemeDateFormat
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.ThemeVisibleWhen
import kotlin.math.abs
import kotlin.math.roundToInt

/** ES-DE's default zIndex per element type; primaries draw at 50. */
internal const val ESDE_PRIMARY_Z = 50f
private val DEFAULT_Z = mapOf("image" to 30f, "video" to 30f, "text" to 40f, "datetime" to 40f, "rating" to 45f)
private const val OTHER_DEFAULT_Z = 35f
private val LAYER_TYPES = setOf("image", "video", "text", "rating", "datetime")
private const val DEFAULT_FONT_SIZE = 0.045f
private const val DEFAULT_LINE_SPACING = 1.5f
private const val GUESSED_SIDE = 0.2f
private const val GUESSED_TEXT_WIDTH = 0.4f
private const val BACKGROUND_AREA = 0.6f
private const val SECONDS_TO_MS = 1000f
private const val LINE_FIT_SLACK = 0.01f
private const val FULL_SCREEN_SIZE = "1 1"
private const val FULL_TURN = 360f
private const val ROTATION_SLACK = 0.5f
private const val ORIGIN_START = 0.25f
private const val ORIGIN_END = 0.75f
/** Words in a per-system picture's name or path that mark the theme's own decoration, not system art. */
private val DECOR_WORDS = listOf("controller", "handheld", "outline", "console", "cabinet", "device", "hardware")

/** Translates one ES-DE secondary element into a Jarn layer, or reports why it can't. */
internal class EsdeLayerTranslator(
    private val view: EsdeView,
    private val primaryZ: Float,
    private val aspect: Float,
    private val report: EsdeReportBuilder,
    private val fills: EsdeTintedFills = EsdeTintedFills(EsdePlainImageCheck.Unknown, emptySet()),
    private val viewElements: List<EsdeElementAcrossSystems> = emptyList(),
) {

    fun translate(element: EsdeElementAcrossSystems): ThemeLayer? {
        if (element.key.type !in LAYER_TYPES) return notUsed(element, EsdeTranslationNote.UnsupportedElement)
        if (element.props.values.all { it.isBlank() }) return notUsed(element, EsdeTranslationNote.NothingReadable)
        if (element.bool("visible") == false) return notUsed(element, EsdeTranslationNote.Hidden)
        if (element.isRotated()) return notUsed(element, EsdeTranslationNote.Rotated)
        if (element.isFocusSelector()) return notUsed(element, EsdeTranslationNote.SelectorDrawnByJarn)
        val layer = when (element.key.type) {
            "image" -> image(element)
            "video" -> video(element)
            "text" -> text(element)
            "rating" -> rating(element)
            else -> date(element)
        } ?: return null
        report.collectColors(view, element)
        if (!element.onEverySystem) report.adjusted(view, element.key, EsdeTranslationNote.ShownOnSomeSystems)
        report.translated(view, element.key)
        return layer
    }

    private fun notUsed(element: EsdeElementAcrossSystems, note: EsdeTranslationNote): ThemeLayer? {
        report.notUsed(view, element.key, note)
        return null
    }

    private fun EsdeElementAcrossSystems.common(rect: EsdeRect): Common {
        if (rect.guessed) report.adjusted(view, key, EsdeTranslationNote.SizeGuessed)
        return Common(
            id = "${key.type}-${key.name}",
            rect = rect.rect,
            z = (zIndex() - primaryZ).roundToInt(),
            opacity = (float("opacity") ?: 1f).coerceIn(0f, 1f),
            visibleWhen = systemNames.takeUnless { onEverySystem }?.let { ThemeVisibleWhen(systems = it) },
        )
    }

    private fun squareSide(): Pair<Float, Float> = GUESSED_SIDE / aspect to GUESSED_SIDE

    /** The theme file's own shape in screen fractions, for a side the theme leaves at zero. */
    private fun fileShapeOf(element: EsdeElementAcrossSystems): Float? {
        if (mediaKindsOf(element.props["imageType"]).isNotEmpty()) return null
        return listOf("path", "default").firstNotNullOfOrNull { property ->
            element.props[property]?.ifBlank { null }?.let { fills.aspect(themeFilePath(it)) }
        }?.let { it / aspect }
    }

    private fun image(element: EsdeElementAcrossSystems): ThemeLayer? {
        val rect = element.rect(squareSide(), fileShapeOf(element))
        tintedFill(element, rect)?.let { return it }
        val perSystem = perSystemFilesOf(element, rect.rect)
        val chain = pictureChainOf(element, rect.rect, perSystem) ?: return null
        if (element.bool("tile") == true) report.adjusted(view, element.key, EsdeTranslationNote.TileAsCrop)
        val common = element.common(rect)
        return ThemeLayer.Picture(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity,
            visibleWhen = common.visibleWhen,
            source = chain.first(),
            fit = fitOf(element),
            corner = cornerOf(element.float("cornerRadius")),
            fallbacks = chain.drop(1),
            tint = element.themeTint(),
            perSystem = perSystem,
        )
    }

    /**
     * The theme's own file for each system, by system id, for a per-system picture that isn't the
     * system's logo or background: a cabinet, a controller, a cartridge. Jarn's art can't stand in
     * for those, so the import copies them (#613).
     */
    private fun perSystemFilesOf(element: EsdeElementAcrossSystems, rect: ThemeRect): Map<String, String> {
        if (mediaKindsOf(element.props["imageType"]).isNotEmpty() || !element.varies("path")) return emptyMap()
        val path = element.props["path"]?.ifBlank { null } ?: return emptyMap()
        val kind = systemArtFor(element, path, rect)
        if (kind == SystemArtKind.Logo || kind == SystemArtKind.Background) return emptyMap()
        return element.bySystem.mapNotNull { (system, props) -> props["path"]?.ifBlank { null }?.let { system.name to themeFilePath(it) } }.toMap()
    }

    /**
     * A plain theme file tinted one color on every system draws as a panel in the nearest Jarn
     * color, so it follows Jarn's palette. Real art, media and per-system colors keep the picture
     * and its tint, unless Jarn can't draw the file (an SVG that fails the safety check): then the
     * panel stands in so the shape's color isn't lost.
     */
    private fun tintedFill(element: EsdeElementAcrossSystems, rect: EsdeRect): ThemeLayer? {
        val tint = EsdeImageTint.of(element.props) ?: return null
        val path = element.props["path"]?.ifBlank { null } ?: return null
        val file = themeFilePath(path)
        if (mediaKindsOf(element.props["imageType"]).isNotEmpty() || element.varies("path")) return null
        if ((element.varies("color") || element.varies("colorEnd")) && fills.isDrawable(file)) return null
        if (!fills.isPlain(file)) return null
        report.adjusted(view, element.key, EsdeTranslationNote.TintedFillAsPanel)
        val common = element.common(rect)
        return ThemeLayer.Panel(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity * tint.alpha,
            visibleWhen = common.visibleWhen,
            color = tint.strong.role,
            corner = cornerOf(element.float("cornerRadius")),
            fade = tint.fade,
        )
    }

    /**
     * Source first, then fallbacks: the imageType chain (the focused game's media, in ES-DE's
     * order) or else the static `path`, then the `default` image. With none of those, one of the
     * [perSystem] files stands in. Null after reporting why.
     */
    private fun pictureChainOf(element: EsdeElementAcrossSystems, rect: ThemeRect, perSystem: Map<String, String>): List<ThemePicture>? {
        val media = mediaChainOf(element)
        val primary = media.ifEmpty { listOfNotNull(staticPicture(element, "path", rect)) }
        val chain = (primary + listOfNotNull(staticPicture(element, "default", rect))).distinct()
        if (chain.isNotEmpty()) return chain
        perSystem.values.firstOrNull()?.let { return listOf(ThemePicture.File(it)) }
        val note = when {
            mediaKindsOf(element.props["imageType"]).isNotEmpty() -> EsdeTranslationNote.UnsupportedMedia
            element.varies("path") -> EsdeTranslationNote.DiffersPerSystem
            else -> EsdeTranslationNote.UnsupportedElement
        }
        report.notUsed(view, element.key, note)
        return null
    }

    /** The imageType kinds Jarn tracks, in ES-DE's order. */
    private fun mediaChainOf(element: EsdeElementAcrossSystems): List<ThemePicture> {
        val kinds = mediaKindsOf(element.props["imageType"])
        val known = kinds.filterNotNull()
        if (known.isNotEmpty() && kinds.first() == null) {
            report.adjusted(view, element.key, EsdeTranslationNote.MediaKindSkipped)
        }
        return known.map { ThemePicture.GameMedia(it) }
    }

    /**
     * A file in the theme. One that changes per system becomes Jarn's own system art, except a
     * large overlay drawn over other parts (a cabinet frame) or a per-system decoration (controller
     * outlines, handhelds), which Jarn's art can't stand in for: those leave the slot to the
     * element's static `default`.
     */
    private fun staticPicture(element: EsdeElementAcrossSystems, property: String, rect: ThemeRect): ThemePicture? {
        val path = element.props[property]?.ifBlank { null } ?: return null
        if (element.varies(property)) {
            val kind = systemArtFor(element, path, rect)
            if (kind == null) {
                if (element.props["default"]?.isNotBlank() == true) report.adjusted(view, element.key, EsdeTranslationNote.PerSystemOverlayAsDefault)
                return null
            }
            report.adjusted(view, element.key, EsdeTranslationNote.PerSystemFileAsSystemArt)
            return ThemePicture.SystemArt(kind)
        }
        return report.asset(themeFilePath(path))
    }

    /**
     * Logos by name, backgrounds by name or as a full-screen picture under everything smaller
     * (whatever its path says, so a `console-bg` room stays the background); null for an overlay or
     * decoration.
     */
    private fun systemArtFor(element: EsdeElementAcrossSystems, path: String, rect: ThemeRect): SystemArtKind? {
        val name = element.key.name.lowercase()
        val large = rect.width * rect.height >= BACKGROUND_AREA
        return when {
            "logo" in name || "logo" in path.lowercase() -> SystemArtKind.Logo
            ("background" in name || "backdrop" in name) && "overlay" !in name -> SystemArtKind.Background
            large && isUnderEverythingSmaller(element) -> SystemArtKind.Background
            DECOR_WORDS.any { it in name || it in path.lowercase() } -> null
            large -> null
            else -> SystemArtKind.Art
        }
    }

    private fun isUnderEverythingSmaller(element: EsdeElementAcrossSystems): Boolean {
        val z = element.zIndex()
        return viewElements.none { other ->
            other.key != element.key && other.key.type in LAYER_TYPES && other.bool("visible") != false &&
                other.zIndex() < z && other.props["size"]?.trim() != FULL_SCREEN_SIZE
        }
    }

    private fun fitOf(element: EsdeElementAcrossSystems): ThemeFit = when {
        element.bool("tile") == true || element.pair("cropSize") != null -> ThemeFit.Crop
        element.pair("maxSize") != null -> ThemeFit.Fit
        element.pair("size")?.let { (w, h) -> w > 0f && h > 0f } == true -> ThemeFit.Fill
        else -> ThemeFit.Fit
    }

    private fun video(element: EsdeElementAcrossSystems): ThemeLayer? {
        val rect = element.rect(squareSide())
        if (element.isThemeLoop()) return themeLoopStill(element, rect)
        val common = element.common(rect)
        val chain = (mediaChainOf(element) + listOfNotNull(staticPicture(element, "defaultImage", rect.rect))).distinct()
        return ThemeLayer.Video(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity,
            visibleWhen = common.visibleWhen,
            delayMs = ((element.float("delay") ?: 0f) * SECONDS_TO_MS).roundToInt().coerceAtLeast(0),
            audio = element.bool("audio") ?: false,
            fallback = chain.firstOrNull(),
            fallbacks = chain.drop(1),
            fit = fitOf(element),
        )
    }

    /** A video with its own file and no game media is the theme's moving decoration, not the game's video. */
    private fun EsdeElementAcrossSystems.isThemeLoop(): Boolean =
        !props["path"].isNullOrBlank() && props["imageType"].isNullOrBlank()

    /** The theme's loop shows as its still `defaultImage`, or is left out when it has none. */
    private fun themeLoopStill(element: EsdeElementAcrossSystems, rect: EsdeRect): ThemeLayer? {
        val still = staticPicture(element, "defaultImage", rect.rect) ?: return notUsed(element, EsdeTranslationNote.ThemeVideoNotPlayed)
        report.adjusted(view, element.key, EsdeTranslationNote.ThemeVideoAsStill)
        val common = element.common(rect)
        return ThemeLayer.Picture(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity,
            visibleWhen = common.visibleWhen,
            source = still,
            fit = fitOf(element),
        )
    }

    private fun text(element: EsdeElementAcrossSystems): ThemeLayer? {
        element.props["metadata"]?.trim()?.lowercase()?.let { field ->
            when (field) {
                "rating" -> return rating(element)
                "releasedate", "lastplayed" -> return date(element)
            }
        }
        val content = textContent(element) ?: return null
        if (element.props["fontPath"] != null) report.adjusted(view, element.key, EsdeTranslationNote.FontNotUsed)
        val fontSize = element.float("fontSize") ?: DEFAULT_FONT_SIZE
        val lineHeight = fontSize * (element.float("lineSpacing") ?: DEFAULT_LINE_SPACING)
        val rect = element.rect(GUESSED_TEXT_WIDTH to lineHeight)
        val common = element.common(rect)
        val style = textRoleFor(fontSize, common.rect.height)
        return ThemeLayer.Text(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity,
            visibleWhen = common.visibleWhen,
            content = content,
            style = style,
            align = textAlignOf(element, rect),
            maxLines = minOf(linesThatFit(common.rect.height, lineHeight), roleLinesThatFit(style, common.rect.height)).coerceAtLeast(1),
        )
    }

    private fun textContent(element: EsdeElementAcrossSystems): ThemeText? {
        element.props["metadata"]?.let { field ->
            return gameFieldOf(field)?.let { ThemeText.Game(it) } ?: notUsedText(element, EsdeTranslationNote.UnsupportedField)
        }
        element.props["systemdata"]?.let { field ->
            return systemFieldOf(field)?.let { ThemeText.System(it) } ?: notUsedText(element, EsdeTranslationNote.UnsupportedField)
        }
        val text = element.props["text"]?.ifBlank { null } ?: return notUsedText(element, EsdeTranslationNote.UnsupportedElement)
        if (!element.varies("text")) return ThemeText.Static(text)
        val isSystemName = element.bySystem.all { (system, props) ->
            props["text"] == system.fullName || props["text"] == system.name
        }
        if (isSystemName) return ThemeText.System(SystemTextField.Title)
        return notUsedText(element, EsdeTranslationNote.DiffersPerSystem)
    }

    private fun notUsedText(element: EsdeElementAcrossSystems, note: EsdeTranslationNote): ThemeText? {
        report.notUsed(view, element.key, note)
        return null
    }

    private fun rating(element: EsdeElementAcrossSystems): ThemeLayer {
        val rect = element.rect(GUESSED_SIDE to GUESSED_SIDE / (2 * aspect))
        val common = element.common(rect)
        return ThemeLayer.Rating(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity,
            visibleWhen = common.visibleWhen,
        )
    }

    private fun date(element: EsdeElementAcrossSystems): ThemeLayer? {
        val field = when (element.props["metadata"]?.trim()?.lowercase()) {
            "lastplayed" -> ThemeDateField.LastPlayed
            "releasedate", null -> ThemeDateField.ReleaseDate
            else -> {
                report.notUsed(view, element.key, EsdeTranslationNote.UnsupportedField)
                return null
            }
        }
        val fontSize = element.float("fontSize") ?: DEFAULT_FONT_SIZE
        val rect = element.rect(GUESSED_TEXT_WIDTH to fontSize * DEFAULT_LINE_SPACING)
        val common = element.common(rect)
        return ThemeLayer.Date(
            id = common.id,
            rect = common.rect,
            z = common.z,
            opacity = common.opacity,
            visibleWhen = common.visibleWhen,
            field = field,
            format = dateFormatOf(element, field),
            style = textRoleFor(fontSize, common.rect.height),
            align = textAlignOf(element, rect),
        )
    }

    private fun dateFormatOf(element: EsdeElementAcrossSystems, field: ThemeDateField): ThemeDateFormat {
        val format = element.props["format"]?.trim()
        return when {
            element.bool("displayRelative") == true -> ThemeDateFormat.Relative
            format == "%Y" -> ThemeDateFormat.Year
            format != null -> ThemeDateFormat.Short
            field == ThemeDateField.LastPlayed -> ThemeDateFormat.Relative
            else -> ThemeDateFormat.Short
        }
    }

    /**
     * The theme's alignment when it set a width. With the width left open ES-DE sizes the text to
     * its words, leaving its alignment nothing to act on, so the side the origin anchors decides:
     * the words grow away from it.
     */
    private fun textAlignOf(element: EsdeElementAcrossSystems, rect: EsdeRect): ThemeAlign {
        val widthSet = (element.pair("size") ?: element.pair("maxSize"))?.first?.let { it > 0f } == true
        if (widthSet) return element.props["horizontalAlignment"]?.let { alignOf(it) } ?: ThemeAlign.Start
        return when {
            rect.rect.originX >= ORIGIN_END -> ThemeAlign.End
            rect.rect.originX > ORIGIN_START -> ThemeAlign.Center
            else -> ThemeAlign.Start
        }
    }

    private data class Common(
        val id: String,
        val rect: ThemeRect,
        val z: Int,
        val opacity: Float,
        val visibleWhen: ThemeVisibleWhen?,
    )
}

/** The element's ES-DE zIndex, or its type's default. */
internal fun EsdeElementAcrossSystems.zIndex(): Float = esdeZIndex(key.type, props)

internal fun esdeZIndex(type: String, props: Map<String, String>): Float = props.float("zIndex") ?: DEFAULT_Z[type] ?: OTHER_DEFAULT_Z

/** Element types Jarn draws as layers. */
internal fun isEsdeLayerType(type: String): Boolean = type in LAYER_TYPES

/** Turned by anything but whole turns; Jarn draws layers upright. */
internal fun EsdeElementAcrossSystems.isRotated(): Boolean {
    val degrees = float("rotation") ?: return false
    return abs(degrees % FULL_TURN) > ROTATION_SLACK && abs(abs(degrees % FULL_TURN) - FULL_TURN) > ROTATION_SLACK
}

internal fun gameFieldOf(field: String): GameTextField? = when (field.trim().lowercase()) {
    "name" -> GameTextField.Title
    "description" -> GameTextField.Description
    "developer" -> GameTextField.Developer
    "publisher" -> GameTextField.Publisher
    "genre" -> GameTextField.Genre
    "players" -> GameTextField.Players
    "playcount" -> GameTextField.PlayCount
    "systemname", "systemfullname" -> GameTextField.SystemTitle
    else -> null
}

internal fun systemFieldOf(field: String): SystemTextField? = when (field.trim().lowercase()) {
    "name", "fullname" -> SystemTextField.Title
    "gamecount", "gamecountgames" -> SystemTextField.GameCount
    "gamecountgamesnotext" -> SystemTextField.GameCountNumber
    "gamecountfavorites", "gamecountfavoritesnotext" -> SystemTextField.FavoriteCount
    else -> null
}

/**
 * Jarn's roles, largest first, as font size and line height in dp. Captions and labels have
 * strong twins with the same metrics, so only the plain ones are picked.
 */
private val ROLE_METRICS = listOf(
    Triple(ThemeTextRole.Display, 56f, 58f),
    Triple(ThemeTextRole.Title, 32f, 34f),
    Triple(ThemeTextRole.Heading, 24f, 26f),
    Triple(ThemeTextRole.Body, 16f, 22f),
    Triple(ThemeTextRole.Label, 14f, 18f),
    Triple(ThemeTextRole.Caption, 12f, 16f),
)

/** The Thor's Library stage height in dp (805px at 369 dpi), the screen Jarn's own layouts are sized for. */
internal const val ESDE_REFERENCE_STAGE_DP = 349f

/** The same stage's width in dp (1920px at 369 dpi). */
internal const val ESDE_REFERENCE_STAGE_WIDTH_DP = 832f

/** The readable plate Jarn draws text on adds this much height (4dp above and below)... */
internal const val TEXT_PLATE_HEIGHT_DP = 8f

/** ...and this much width (8dp each side). */
internal const val TEXT_PLATE_WIDTH_DP = 16f

/** One line of the smallest role on its plate, as a fraction of the reference stage. */
internal const val MIN_TEXT_ROOM = (16f + TEXT_PLATE_HEIGHT_DP) / ESDE_REFERENCE_STAGE_DP

/**
 * ES-DE font sizes are fractions of the screen height. On the reference stage that is a size in
 * dp; this picks Jarn's nearest role, then steps down until one line fits [rectHeight].
 */
internal fun textRoleFor(fontSize: Float, rectHeight: Float): ThemeTextRole {
    val sizeDp = fontSize * ESDE_REFERENCE_STAGE_DP
    val nearest = ROLE_METRICS.indexOf(ROLE_METRICS.minBy { abs(it.second - sizeDp) })
    return fittedRole(ROLE_METRICS[nearest].first, rectHeight)
}

/** [role], or the next smaller role whose line on its plate fits [rectHeight] of the reference stage. */
internal fun fittedRole(role: ThemeTextRole, rectHeight: Float): ThemeTextRole {
    val roomDp = rectHeight * ESDE_REFERENCE_STAGE_DP - TEXT_PLATE_HEIGHT_DP
    val start = ROLE_METRICS.indexOfFirst { it.first == role }.takeIf { it >= 0 } ?: return role
    return ROLE_METRICS.drop(start).firstOrNull { it.third <= roomDp }?.first ?: ThemeTextRole.Caption
}

/** Whole lines of [role] that fit [rectHeight] of the reference stage on their plate, at least one. */
internal fun roleLinesThatFit(role: ThemeTextRole, rectHeight: Float): Int {
    val lineDp = metricsOf(role).third
    return ((rectHeight * ESDE_REFERENCE_STAGE_DP - TEXT_PLATE_HEIGHT_DP) / lineDp).toInt().coerceAtLeast(1)
}

/** The font size of [role] in dp; strong twins share their plain role's size. */
internal fun roleFontDp(role: ThemeTextRole): Float = metricsOf(role).second

/** The line height of [role] in dp. */
internal fun roleLineDp(role: ThemeTextRole): Float = metricsOf(role).third

private fun metricsOf(role: ThemeTextRole): Triple<ThemeTextRole, Float, Float> {
    val plain = when (role) {
        ThemeTextRole.LabelStrong -> ThemeTextRole.Label
        ThemeTextRole.CaptionStrong -> ThemeTextRole.Caption
        else -> role
    }
    return ROLE_METRICS.first { it.first == plain }
}

/** Whole lines of [lineHeight] in [height], forgiving float error just under a whole line. */
internal fun linesThatFit(height: Float, lineHeight: Float): Int = (height / lineHeight + LINE_FIT_SLACK).toInt()

internal fun cornerOf(radius: Float?): ThemeCorner = when {
    radius == null || radius <= 0f -> ThemeCorner.None
    radius < 0.005f -> ThemeCorner.Sm
    radius < 0.01f -> ThemeCorner.Md
    radius < 0.02f -> ThemeCorner.Lg
    else -> ThemeCorner.Xl
}
