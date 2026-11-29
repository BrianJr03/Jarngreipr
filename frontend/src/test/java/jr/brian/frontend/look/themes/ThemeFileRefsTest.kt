package jr.brian.frontend.look.themes

import jr.brian.core.model.MediaKind
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeSystemArt
import jr.brian.core.model.theme.ThemeViewPatch
import jr.brian.core.model.theme.ThemeViews
import jr.brian.core.model.theme.ViewSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeFileRefsTest {
    private val assets = mapOf("art/snes.svg" to ThemeAssetKind.Image, "art/bg.png" to ThemeAssetKind.Image)

    @Test
    fun `system art keeps only files that passed`() {
        val spec = testSpec().copy(
            systemArt = mapOf(
                "snes" to ThemeSystemArt(logo = "art/snes.svg", background = "art/missing.png"),
                "nes" to ThemeSystemArt(logo = "../escape.png"),
                "n64" to ThemeSystemArt(background = "art/bg.png"),
            ),
        )
        val checked = checkFileRefs(spec, assets)
        assertEquals(
            mapOf("snes" to ThemeSystemArt(logo = "art/snes.svg"), "n64" to ThemeSystemArt(background = "art/bg.png")),
            checked.spec.systemArt,
        )
        assertEquals(2, checked.dropped)
    }

    @Test
    fun `picture and video fallbacks drop bad files one by one`() {
        val rect = ThemeRect(0f, 0f, 1f, 1f)
        val good = ThemePicture.File("art/bg.png")
        val bad = ThemePicture.File("art/nope.png")
        val media = ThemePicture.GameMedia(MediaKind.Fanart)
        val view = ViewSpec(
            primary = ThemePrimary.Grid(rect),
            layers = listOf(
                ThemeLayer.Picture(id = "p", rect = rect, source = media, fallbacks = listOf(bad, good)),
                ThemeLayer.Video(id = "v", rect = rect, fallbacks = listOf(good, bad)),
            ),
        )
        val checked = checkFileRefs(testSpec().copy(views = ThemeViews(games = view)), assets)
        val layers = checked.spec.views.games!!.layers
        assertEquals(listOf(good), (layers[0] as ThemeLayer.Picture).fallbacks)
        assertEquals(listOf(good), (layers[1] as ThemeLayer.Video).fallbacks)
        assertEquals(2, checked.dropped)
    }

    @Test
    fun `a picture's per-system files keep only those that passed`() {
        val rect = ThemeRect(0f, 0f, 1f, 1f)
        val layer = ThemeLayer.Picture(
            id = "p", rect = rect, source = ThemePicture.File("art/bg.png"),
            perSystem = mapOf("snes" to "art/snes.svg", "nes" to "art/missing.png"),
        )
        val view = ViewSpec(primary = ThemePrimary.Grid(rect), layers = listOf(layer))
        val checked = checkFileRefs(testSpec().copy(views = ThemeViews(games = view)), assets)

        assertEquals(mapOf("snes" to "art/snes.svg"), (checked.spec.views.games!!.layers.single() as ThemeLayer.Picture).perSystem)
        assertEquals(1, checked.dropped)
        assertEquals(setOf("art/bg.png", "art/snes.svg", "art/missing.png"), themeFilePaths(testSpec().copy(views = ThemeViews(games = view))))
    }

    @Test
    fun `narrow layers follow the same rules and hide when nothing is left`() {
        val rect = ThemeRect(0f, 0f, 1f, 1f)
        val good = ThemePicture.File("art/bg.png")
        val view = ViewSpec(
            primary = ThemePrimary.Grid(rect),
            layers = listOf(ThemeLayer.Picture(id = "art", rect = rect, source = good)),
            narrow = ThemeViewPatch(
                layers = listOf(
                    ThemeLayer.Picture(id = "art", rect = rect, source = ThemePicture.File("art/missing.png")),
                    ThemeLayer.Picture(id = "escape", rect = rect, source = ThemePicture.File("../outside.png")),
                    ThemeLayer.Picture(id = "kept", rect = rect, source = ThemePicture.File("../x.png"), fallbacks = listOf(good)),
                    ThemeLayer.Video(id = "clip", rect = rect, fallback = ThemePicture.File("art/nope.png")),
                ),
                hide = listOf("old"),
            ),
        )

        val checked = checkFileRefs(testSpec().copy(views = ThemeViews(games = view)), assets)

        val narrow = checked.spec.views.games!!.narrow!!
        assertEquals(listOf("kept", "clip"), narrow.layers.map { it.id })
        assertEquals(good, (narrow.layers[0] as ThemeLayer.Picture).source)
        assertEquals(null, (narrow.layers[1] as ThemeLayer.Video).fallback)
        assertEquals(listOf("old", "art", "escape"), narrow.hide)
        assertEquals(4, checked.dropped)
    }
}
