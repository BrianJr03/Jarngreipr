package jr.brian.jarnfe.library

import jr.brian.core.model.MediaKind
import jr.brian.core.model.theme.GameTextField
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.SystemTextField
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeColorRole
import jr.brian.core.model.theme.ThemeCorner
import jr.brian.core.model.theme.ThemeDateField
import jr.brian.core.model.theme.ThemeEdge
import jr.brian.core.model.theme.ThemeFade
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemePrimaryPatch
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeShelfSpine
import jr.brian.core.model.theme.ThemeSize
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.ThemeViewPatch
import jr.brian.core.model.theme.ThemeVisibleWhen
import jr.brian.core.model.theme.ViewSpec

/*
 * The layout templates: three from Talanah's #558 spec, then Stacks, Lanes and Card file. Text rects are sized so one line of their
 * role, on its readable plate, fits the Thor's Library stage (805px tall at 369 dpi), and
 * everything stays above y = 0.90 so a full screen layout clears the hint bar too. Systems views
 * keep the top LIBRARY_HEADER_BAND clear for the Continue playing strip, so nothing below starts
 * above SYSTEMS_TOP.
 */

private const val SYSTEMS_TOP = LIBRARY_HEADER_BAND + 0.01f

private val BigShelfSystemsBox = ThemeRect(0.04f, 0.44f, 0.92f, 0.46f)
private val BigShelfSystemsPlate = ThemeRect(0f, 0.42f, 1f, 0.58f)
private val BigShelfGamesBox = ThemeRect(0.04f, 0.26f, 0.92f, 0.64f)
private val BigShelfGamesPlate = ThemeRect(0f, 0.24f, 1f, 0.76f)

/**
 * The centered cover's box: as tall as the Thor's games shelf has room for under its focus edges,
 * and wide enough for square and landscape covers while two neighbors each side still fit.
 */
private val BigShelfGamesItem = ThemeSize(0.21f, 0.53f)

private val CoverGridGamesBox = ThemeRect(0.03f, 0.06f, 0.62f, 0.84f)
private val CoverGridGamesRail = ThemeRect(0.67f, 0.06f, 0.30f, 0.84f)

/**
 * Cover grid's games video is 16:9 on the Thor's games area (1920 by 860px): narrower than the
 * details under it on the top screen so they still fit above y = 0.90, and as wide as them on the
 * bottom screen, where the same height gives a wider rail.
 */
private val CoverGridVideoWide = ThemeRect(0.70f, 0.07f, 0.24f, 0.295f)
private val CoverGridVideoNarrow = ThemeRect(0.685f, 0.07f, 0.27f, 0.22f)
private const val COVER_DETAIL_X = 0.685f
private const val COVER_DETAIL_WIDTH = 0.27f
private const val COVER_DETAIL_GAP = 0.0025f
private const val COVER_TITLE_HEIGHT = 0.173f
private const val COVER_META_HEIGHT = 0.075f
private const val COVER_DESCRIPTION_LINES = 4
private const val COVER_DESCRIPTION_HEIGHT = 0.2775f
private val CoverGridSystemsBox = ThemeRect(0.03f, SYSTEMS_TOP, 0.62f, 0.90f - SYSTEMS_TOP)
private val CoverGridSystemsRail = ThemeRect(0.67f, SYSTEMS_TOP, 0.30f, 0.90f - SYSTEMS_TOP)
private val ListArtGamesBox = ThemeRect(0.04f, 0.08f, 0.40f, 0.80f)
private val ListArtGamesPlate = ThemeRect(0.02f, 0.05f, 0.44f, 0.86f)
private val ListArtSystemsBox = ThemeRect(0.04f, SYSTEMS_TOP + 0.02f, 0.40f, 0.89f - SYSTEMS_TOP - 0.02f)
private val ListArtSystemsPlate = ThemeRect(0.02f, SYSTEMS_TOP, 0.44f, 0.91f - SYSTEMS_TOP)
private val FullScreen = ThemeRect(0f, 0f, 1f, 1f)

private const val BIG_SHELF_PLATE_OPACITY = 0.7f
private const val COVER_RAIL_OPACITY = 0.92f
private const val LIST_PLATE_OPACITY = 0.85f
private const val LIST_GAME_BACKDROP_OPACITY = 0.35f
private const val LIST_SYSTEM_BACKDROP_OPACITY = 0.5f
private const val BIG_SHELF_VIDEO_DELAY_MS = 800

/** Rows that fit the Thor stage at two lines each; a taller screen gives each row more room. */
private const val LIST_GAME_ROWS = 5
private const val LIST_SYSTEM_ROWS = 4

/** Big shelf's plate fades up into the art above it instead of ending on a hard line. */
private val BigShelfFade = ThemeFade(ThemeEdge.Top, length = 0.3f)

/** Big shelf shows a system's logo where its name goes, and the name only when there is no logo. */
private val HasLogo = ThemeVisibleWhen(hasSystemArt = SystemArtKind.Logo)

/** On a narrow screen a shelf shows one neighbor each side, so the centered card keeps its size. */
private val ShelfOneNeighbor = ThemeViewPatch(ThemePrimaryPatch(itemsBefore = 1, itemsAfter = 1))

internal val BigShelfSystems = ViewSpec(
    primary = ThemePrimary.Shelf(box = BigShelfSystemsBox, focusedScale = 1.35f, showTitle = false),
    layers = listOf(
        picture("background", FullScreen, z = -3, SystemArtKind.Background, ThemeFit.Crop),
        plate("plate", BigShelfSystemsPlate, ThemeColorRole.Bg, BIG_SHELF_PLATE_OPACITY, ThemeCorner.None, BigShelfFade),
        ThemeLayer.Picture(
            id = "logo",
            rect = ThemeRect(0.05f, SYSTEMS_TOP, 0.40f, 0.125f),
            z = 1,
            visibleWhen = HasLogo,
            source = ThemePicture.SystemArt(SystemArtKind.Logo),
        ),
        text("title", ThemeRect(0.05f, SYSTEMS_TOP, 0.55f, 0.125f), systemText(SystemTextField.Title), ThemeTextRole.Title)
            .copy(visibleWhen = HasLogo.copy(missing = true)),
        text(
            "count",
            ThemeRect(0.05f, 0.34f, 0.40f, 0.075f),
            systemText(SystemTextField.GameCount),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
        ),
    ),
    narrow = ShelfOneNeighbor,
)

internal val BigShelfGames = ViewSpec(
    primary = ThemePrimary.Shelf(
        box = BigShelfGamesBox,
        art = ThemePicture.GameMedia(MediaKind.Cover),
        focusedScale = 1.3f,
        showTitle = false,
        itemSize = BigShelfGamesItem,
    ),
    layers = listOf(
        ThemeLayer.Video(
            id = "video",
            rect = ThemeRect(0f, 0f, 1f, 0.40f),
            z = -3,
            delayMs = BIG_SHELF_VIDEO_DELAY_MS,
            fallback = ThemePicture.GameMedia(MediaKind.Fanart),
        ),
        plate("plate", BigShelfGamesPlate, ThemeColorRole.Bg, BIG_SHELF_PLATE_OPACITY, ThemeCorner.None, BigShelfFade),
        text("title", ThemeRect(0.05f, 0.04f, 0.60f, 0.125f), gameText(GameTextField.Title), ThemeTextRole.Title),
        ThemeLayer.Rating(id = "rating", rect = ThemeRect(0.05f, 0.17f, 0.14f, 0.075f), z = 2),
        year("year", ThemeRect(0.20f, 0.17f, 0.10f, 0.075f)),
        text(
            "genre",
            ThemeRect(0.31f, 0.17f, 0.30f, 0.075f),
            gameText(GameTextField.Genre),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
        ),
    ),
    narrow = ShelfOneNeighbor,
)

internal val CoverGridGames = ViewSpec(
    primary = ThemePrimary.Grid(
        box = CoverGridGamesBox,
        art = ThemePicture.GameMedia(MediaKind.Cover),
        columns = 4,
        itemAspect = 0.70f,
        spacing = 0.012f,
        showTitle = false,
    ),
    layers = listOf(plate("rail", CoverGridGamesRail, ThemeColorRole.Surface, COVER_RAIL_OPACITY, ThemeCorner.Lg)) +
        coverGridGameDetails(CoverGridVideoWide),
    narrow = ThemeViewPatch(ThemePrimaryPatch(columns = 3), layers = coverGridGameDetails(CoverGridVideoNarrow)),
)

/** The rail's video and, stacked under it, the title, rating and year, and description. */
private fun coverGridGameDetails(video: ThemeRect): List<ThemeLayer> {
    val titleTop = video.y + video.height + COVER_DETAIL_GAP
    val metaTop = titleTop + COVER_TITLE_HEIGHT + COVER_DETAIL_GAP
    val descriptionTop = metaTop + COVER_META_HEIGHT + COVER_DETAIL_GAP
    return listOf(
        ThemeLayer.Video(
            id = "video",
            rect = video,
            z = 1,
            fallback = ThemePicture.GameMedia(MediaKind.Fanart),
            corner = ThemeCorner.Md,
            fallbacks = listOf(ThemePicture.GameMedia(MediaKind.Screenshot), ThemePicture.GameMedia(MediaKind.Titlescreen)),
        ),
        text(
            "title",
            ThemeRect(COVER_DETAIL_X, titleTop, COVER_DETAIL_WIDTH, COVER_TITLE_HEIGHT),
            gameText(GameTextField.Title),
            ThemeTextRole.Heading,
            maxLines = 2,
            stack = INFO_STACK,
        ),
        ThemeLayer.Rating(id = "rating", rect = ThemeRect(COVER_DETAIL_X, metaTop, 0.13f, COVER_META_HEIGHT), z = 2, stack = INFO_STACK),
        year("year", ThemeRect(0.83f, metaTop, 0.12f, COVER_META_HEIGHT), ThemeAlign.End, INFO_STACK),
        text(
            "description",
            ThemeRect(COVER_DETAIL_X, descriptionTop, COVER_DETAIL_WIDTH, COVER_DESCRIPTION_HEIGHT),
            gameText(GameTextField.Description),
            ThemeTextRole.Body,
            ThemeColorRole.TextMid,
            maxLines = COVER_DESCRIPTION_LINES,
            stack = INFO_STACK,
        ),
    )
}

internal val CoverGridSystems = ViewSpec(
    primary = ThemePrimary.Grid(box = CoverGridSystemsBox, columns = 3, itemAspect = 1.6f, showTitle = true),
    layers = listOf(
        plate("rail", CoverGridSystemsRail, ThemeColorRole.Surface, COVER_RAIL_OPACITY, ThemeCorner.Lg),
        picture(
            "art",
            ThemeRect(0.685f, SYSTEMS_TOP + 0.02f, 0.27f, 0.20f),
            z = 1,
            SystemArtKind.Background,
            ThemeFit.Crop,
            ThemeCorner.Md,
        ),
        text(
            "title",
            ThemeRect(0.685f, 0.44f, 0.27f, 0.175f),
            systemText(SystemTextField.Title),
            ThemeTextRole.Heading,
            maxLines = 2,
            stack = INFO_STACK,
        ),
        text(
            "count",
            ThemeRect(0.685f, 0.62f, 0.27f, 0.075f),
            systemText(SystemTextField.GameCount),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
            stack = INFO_STACK,
        ),
        text(
            "playtime",
            ThemeRect(0.685f, 0.70f, 0.27f, 0.07f),
            systemText(SystemTextField.Playtime),
            ThemeTextRole.Caption,
            ThemeColorRole.TextLow,
            stack = INFO_STACK,
        ),
    ),
    narrow = ThemeViewPatch(ThemePrimaryPatch(columns = 2, itemAspect = 1.4f)),
)

internal val ListArtGames = ViewSpec(
    primary = ThemePrimary.List(box = ListArtGamesBox, rows = LIST_GAME_ROWS, secondary = gameText(GameTextField.Genre)),
    layers = listOf(
        ThemeLayer.Picture(
            id = "backdrop",
            rect = FullScreen,
            z = -3,
            opacity = LIST_GAME_BACKDROP_OPACITY,
            source = ThemePicture.GameMedia(MediaKind.Fanart),
            fit = ThemeFit.Crop,
        ),
        plate("plate", ListArtGamesPlate, ThemeColorRole.Bg, LIST_PLATE_OPACITY, ThemeCorner.Lg),
        ThemeLayer.Picture(
            id = "miximage",
            rect = ThemeRect(0.50f, 0.08f, 0.46f, 0.38f),
            z = 1,
            source = ThemePicture.GameMedia(MediaKind.Miximage),
            fallbacks = listOf(ThemePicture.GameMedia(MediaKind.Screenshot), ThemePicture.GameMedia(MediaKind.Fanart)),
        ),
        text(
            "title",
            ThemeRect(0.50f, 0.47f, 0.46f, 0.175f),
            gameText(GameTextField.Title),
            ThemeTextRole.Heading,
            maxLines = 2,
            stack = INFO_STACK,
        ),
        ThemeLayer.Rating(id = "rating", rect = ThemeRect(0.50f, 0.65f, 0.14f, 0.06f), z = 2, stack = INFO_STACK),
        text(
            "description",
            ThemeRect(0.50f, 0.72f, 0.46f, 0.18f),
            gameText(GameTextField.Description),
            ThemeTextRole.Body,
            ThemeColorRole.TextMid,
            maxLines = 2,
            stack = INFO_STACK,
        ),
    ),
)

internal val ListArtSystems = ViewSpec(
    primary = ThemePrimary.List(box = ListArtSystemsBox, rows = LIST_SYSTEM_ROWS, secondary = systemText(SystemTextField.GameCount)),
    layers = listOf(
        ThemeLayer.Picture(
            id = "backdrop",
            rect = FullScreen,
            z = -3,
            opacity = LIST_SYSTEM_BACKDROP_OPACITY,
            source = ThemePicture.SystemArt(SystemArtKind.Background),
            fit = ThemeFit.Crop,
        ),
        plate("plate", ListArtSystemsPlate, ThemeColorRole.Bg, LIST_PLATE_OPACITY, ThemeCorner.Lg),
        picture("logo", ThemeRect(0.52f, SYSTEMS_TOP + 0.02f, 0.42f, 0.24f), z = 1, SystemArtKind.Logo, ThemeFit.Fit),
        text(
            "favorites",
            ThemeRect(0.52f, 0.50f, 0.42f, 0.075f),
            systemText(SystemTextField.FavoriteCount),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
            stack = INFO_STACK,
        ),
        text(
            "playtime",
            ThemeRect(0.52f, 0.59f, 0.42f, 0.075f),
            systemText(SystemTextField.Playtime),
            ThemeTextRole.Label,
            ThemeColorRole.TextLow,
            stack = INFO_STACK,
        ),
    ),
)

private val StacksSystemsBox = ThemeRect(0.03f, 0.40f, 0.94f, 0.50f)
/** As low as it can run and still clear the hint bar full screen (0.91 of 1080px). */
private val StacksGamesBox = ThemeRect(0.03f, 0.26f, 0.94f, 0.65f)
private val StacksGamesItem = ThemeSize(0.21f, 0.53f)
private val LanesSystemsBox = ThemeRect(0.03f, SYSTEMS_TOP, 0.94f, 0.90f - SYSTEMS_TOP)
private val LanesGamesBox = ThemeRect(0.03f, 0.06f, 0.94f, 0.84f)
private val CardFileGamesBox = ThemeRect(0.03f, 0.06f, 0.62f, 0.84f)
private val CardFileSystemsBox = ThemeRect(0.03f, SYSTEMS_TOP, 0.62f, 0.90f - SYSTEMS_TOP)
private const val CARD_FILE_DETAIL_X = 0.685f
private const val CARD_FILE_DETAIL_WIDTH = 0.27f

/** Systems stand as spines with their logos; tabs mark letters only where there are many items. */
internal val StacksSystems = ViewSpec(
    primary = ThemePrimary.Shelf(
        box = StacksSystemsBox,
        showTitle = false,
        spine = ThemeShelfSpine(letterTabs = false),
    ),
    layers = listOf(
        text("title", ThemeRect(0.05f, SYSTEMS_TOP, 0.55f, 0.125f), systemText(SystemTextField.Title), ThemeTextRole.Title),
        text(
            "count",
            ThemeRect(0.05f, 0.30f, 0.40f, 0.075f),
            systemText(SystemTextField.GameCount),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
        ),
    ),
    narrow = ShelfOneNeighbor,
)

internal val StacksGames = ViewSpec(
    primary = ThemePrimary.Shelf(
        box = StacksGamesBox,
        art = ThemePicture.GameMedia(MediaKind.Cover),
        showTitle = false,
        itemSize = StacksGamesItem,
        spine = ThemeShelfSpine(),
    ),
    layers = listOf(
        text("title", ThemeRect(0.05f, 0.04f, 0.60f, 0.125f), gameText(GameTextField.Title), ThemeTextRole.Title),
        year("year", ThemeRect(0.05f, 0.17f, 0.10f, 0.075f)),
        text(
            "genre",
            ThemeRect(0.16f, 0.17f, 0.30f, 0.075f),
            gameText(GameTextField.Genre),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
        ),
    ),
    narrow = ShelfOneNeighbor,
)

/** Lanes holds the whole library in one view, so both views are the same lanes. */
internal val LanesSystems = ViewSpec(primary = ThemePrimary.Lanes(box = LanesSystemsBox))

internal val LanesGames = ViewSpec(primary = ThemePrimary.Lanes(box = LanesGamesBox, art = ThemePicture.GameMedia(MediaKind.Cover)))

internal val CardFileSystems = ViewSpec(
    primary = ThemePrimary.Drum(box = CardFileSystemsBox, letterTabs = false, itemAspect = 1.6f),
    layers = listOf(
        text(
            "title",
            ThemeRect(CARD_FILE_DETAIL_X, SYSTEMS_TOP + 0.02f, CARD_FILE_DETAIL_WIDTH, 0.175f),
            systemText(SystemTextField.Title),
            ThemeTextRole.Heading,
            maxLines = 2,
            stack = INFO_STACK,
        ),
        text(
            "count",
            ThemeRect(CARD_FILE_DETAIL_X, 0.44f, CARD_FILE_DETAIL_WIDTH, 0.075f),
            systemText(SystemTextField.GameCount),
            ThemeTextRole.Label,
            ThemeColorRole.TextMid,
            stack = INFO_STACK,
        ),
    ),
)

internal val CardFileGames = ViewSpec(
    primary = ThemePrimary.Drum(box = CardFileGamesBox, art = ThemePicture.GameMedia(MediaKind.Cover), itemAspect = 0.70f),
    layers = listOf(
        text(
            "title",
            ThemeRect(CARD_FILE_DETAIL_X, 0.08f, CARD_FILE_DETAIL_WIDTH, 0.175f),
            gameText(GameTextField.Title),
            ThemeTextRole.Heading,
            maxLines = 2,
            stack = INFO_STACK,
        ),
        ThemeLayer.Rating(id = "rating", rect = ThemeRect(CARD_FILE_DETAIL_X, 0.27f, 0.13f, 0.075f), z = 2, stack = INFO_STACK),
        year("year", ThemeRect(0.84f, 0.27f, 0.12f, 0.075f), ThemeAlign.End, INFO_STACK),
        text(
            "description",
            ThemeRect(CARD_FILE_DETAIL_X, 0.36f, CARD_FILE_DETAIL_WIDTH, 0.2775f),
            gameText(GameTextField.Description),
            ThemeTextRole.Body,
            ThemeColorRole.TextMid,
            maxLines = COVER_DESCRIPTION_LINES,
            stack = INFO_STACK,
        ),
    ),
)

private fun gameText(field: GameTextField) = ThemeText.Game(field)

private fun systemText(field: SystemTextField) = ThemeText.System(field)

private fun picture(
    id: String,
    rect: ThemeRect,
    z: Int,
    kind: SystemArtKind,
    fit: ThemeFit,
    corner: ThemeCorner = ThemeCorner.None,
) = ThemeLayer.Picture(id = id, rect = rect, z = z, source = ThemePicture.SystemArt(kind), fit = fit, corner = corner)

private fun plate(id: String, rect: ThemeRect, color: ThemeColorRole, opacity: Float, corner: ThemeCorner, fade: ThemeFade? = null) =
    ThemeLayer.Panel(id = id, rect = rect, z = -1, opacity = opacity, color = color, corner = corner, fade = fade)

/** Text and dates sit above the primary at z 2, as the spec draws them. */
private fun text(
    id: String,
    rect: ThemeRect,
    content: ThemeText,
    style: ThemeTextRole,
    color: ThemeColorRole = ThemeColorRole.TextHigh,
    maxLines: Int = 1,
    stack: String? = null,
) = ThemeLayer.Text(
    id = id,
    rect = rect,
    z = 2,
    content = content,
    style = style,
    color = color,
    maxLines = maxLines,
    verticalAlign = if (stack != null) ThemeAlign.Start else ThemeAlign.Center,
    stack = stack,
)

private fun year(id: String, rect: ThemeRect, align: ThemeAlign = ThemeAlign.Start, stack: String? = null) =
    ThemeLayer.Date(id = id, rect = rect, z = 2, field = ThemeDateField.ReleaseDate, align = align, stack = stack)

/** The rail and side details stack, so a missing rating, year or description leaves no hole. */
private const val INFO_STACK = "info"
