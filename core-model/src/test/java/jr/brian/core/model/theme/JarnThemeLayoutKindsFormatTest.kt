package jr.brian.core.model.theme

import jr.brian.core.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the lanes and drum lists and the shelf's spine, and the schema each is written with. */
class JarnThemeLayoutKindsFormatTest {

    private val colors = ThemeColors(
        bg = ThemeColor(0xFF000000.toInt()),
        surface = ThemeColor(0xFF111111.toInt()),
        raised = ThemeColor(0xFF222222.toInt()),
        textHigh = ThemeColor(0xFFFFFFFF.toInt()),
        textMid = ThemeColor(0xFFDDDDDD.toInt()),
        textLow = ThemeColor(0xFFBBBBBB.toInt()),
        accent = ThemeColor(0xFF4F8CFF.toInt()),
        danger = ThemeColor(0xFFFF5555.toInt()),
        success = ThemeColor(0xFF55FF88.toInt()),
    )
    private val box = ThemeRect(0.05f, 0.1f, 0.9f, 0.8f)

    private fun spec(systems: ThemePrimary, games: ThemePrimary? = null) = JarnThemeSpec(
        meta = ThemeMeta(name = "Kinds"),
        tokens = ThemeTokens(colors),
        views = ThemeViews(systems = ViewSpec(systems), games = games?.let { ViewSpec(it) }),
    )

    private fun decoded(text: String): JarnThemeSpec {
        val result = JarnThemeFormat.decode(text)
        assertTrue("Expected Decoded, got $result", result is JarnThemeDecodeResult.Decoded)
        return (result as JarnThemeDecodeResult.Decoded).spec
    }

    @Test
    fun `lanes round trips and is written as schema 2`() {
        val lanes = ThemePrimary.Lanes(box, ThemePicture.GameMedia(MediaKind.Cover), 0.5f, 0.08f, 0.7f, showStrip = false, showLeftOff = false)
        val text = JarnThemeFormat.encode(spec(lanes))

        assertTrue(text.startsWith("""{"schema":2,"""))
        assertEquals(spec(lanes).copy(schema = 2), decoded(text))
    }

    @Test
    fun `drum round trips and is written as schema 2`() {
        val drum = ThemePrimary.Drum(box, behindCount = 4, letterTabs = false, itemAspect = 1.6f)
        val text = JarnThemeFormat.encode(spec(ThemePrimary.Grid(box), drum))

        assertTrue(text.startsWith("""{"schema":2,"""))
        assertEquals(spec(ThemePrimary.Grid(box), drum).copy(schema = 2), decoded(text))
    }

    @Test
    fun `a spine shelf round trips and stays schema 1, since older builds draw it as a plain shelf`() {
        val shelf = ThemePrimary.Shelf(box, spine = ThemeShelfSpine(restWidth = 0.2f, lean = 0f, letterTabs = false))
        val text = JarnThemeFormat.encode(spec(shelf))

        assertTrue(text.startsWith("""{"schema":1,"""))
        assertEquals(spec(shelf), decoded(text))
    }

    @Test
    fun `themes without the new lists are still written as schema 1`() {
        val text = JarnThemeFormat.encode(spec(ThemePrimary.Shelf(box), ThemePrimary.List(box)).copy(schema = 2))

        assertTrue(text.startsWith("""{"schema":1,"""))
    }

    @Test
    fun `schema 2 files decode the new lists with their pinned names`() {
        val text = """
            {"schema":2,"meta":{"name":"Pinned"},"tokens":{"colors":{"bg":"#000000","surface":"#111111","raised":"#222222",
            "textHigh":"#FFFFFF","textMid":"#DDDDDD","textLow":"#BBBBBB","accent":"#4F8CFF","danger":"#FF5555","success":"#55FF88"}},
            "views":{"systems":{"primary":{"type":"lanes","box":{"x":0.0,"y":0.0,"width":1.0,"height":1.0},
            "openHeight":0.5,"closedHeight":0.05,"itemAspect":1.0,"showStrip":false,"showLeftOff":false}},
            "games":{"primary":{"type":"drum","box":{"x":0.0,"y":0.0,"width":1.0,"height":1.0},
            "behindCount":3,"letterTabs":false,"itemAspect":0.7}}}}
        """.trimIndent().replace("\n", "")
        val spec = decoded(text)
        val full = ThemeRect(0f, 0f, 1f, 1f)

        assertEquals(2, spec.schema)
        assertEquals(ThemePrimary.Lanes(full, null, 0.5f, 0.05f, 1f, showStrip = false, showLeftOff = false), spec.views.systems?.primary)
        assertEquals(ThemePrimary.Drum(full, behindCount = 3, letterTabs = false, itemAspect = 0.7f), spec.views.games?.primary)
    }

    @Test
    fun `a shelf without a spine reads as today's shelf`() {
        val text = """{"type":"shelf","box":{"x":0.0,"y":0.0,"width":1.0,"height":1.0}}"""
        val shelf = JarnThemeFormat.json.decodeFromString(ThemePrimary.serializer(), text) as ThemePrimary.Shelf

        assertNull(shelf.spine)
        assertEquals(ThemePrimary.Shelf(ThemeRect(0f, 0f, 1f, 1f)), shelf)
    }

    @Test
    fun `an empty spine takes the defaults`() {
        val text = """{"type":"shelf","box":{"x":0.0,"y":0.0,"width":1.0,"height":1.0},"spine":{}}"""
        val shelf = JarnThemeFormat.json.decodeFromString(ThemePrimary.serializer(), text) as ThemePrimary.Shelf

        assertEquals(ThemeShelfSpine(), shelf.spine)
    }

    @Test
    fun `box and art changes keep each list's kind`() {
        val moved = ThemeRect(0.1f, 0.2f, 0.3f, 0.4f)
        val art = ThemePicture.GameMedia(MediaKind.Fanart)
        val lists = listOf(ThemePrimary.Lanes(box), ThemePrimary.Drum(box), ThemePrimary.Shelf(box, spine = ThemeShelfSpine()))

        lists.forEach { list ->
            val changed = list.withBox(moved).withArt(art)
            assertEquals(list::class, changed::class)
            assertEquals(moved, changed.box)
            assertEquals(art, changed.art)
        }
        assertEquals(ThemeShelfSpine(), (lists[2].withBox(moved) as ThemePrimary.Shelf).spine)
    }

    @Test
    fun `a narrow patch moves the new lists and changes their item shape`() {
        val narrowBox = ThemeRect(0f, 0f, 1f, 0.5f)
        val patch = ThemeViewPatch(ThemePrimaryPatch(box = narrowBox, itemAspect = 1.2f, columns = 9))

        val lanes = ViewSpec(ThemePrimary.Lanes(box), narrow = patch).narrowView().primary
        val drum = ViewSpec(ThemePrimary.Drum(box), narrow = patch).narrowView().primary

        assertEquals(ThemePrimary.Lanes(narrowBox, itemAspect = 1.2f), lanes)
        assertEquals(ThemePrimary.Drum(narrowBox, itemAspect = 1.2f), drum)
    }
}
