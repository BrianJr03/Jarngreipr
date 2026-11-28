package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.narrowView
import jr.brian.core.model.theme.stack
import jr.brian.core.ui.theme.JarnLooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val EPSILON = 0.001f

/**
 * #610: detail text that fits its row, written from scratch (no theme XML is copied). Values grow
 * into free room on their row and stop at the next value, the description joins the stack, icons
 * ride with their value, dividers and empty frames go, labels join their value's row, rating
 * stars get room, text keeps off Jarn's bigger focused card, and narrow lists widen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeDetailRoomTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val nes = EsdeSystemRef(name = "nes", fullName = "Nintendo Entertainment System")
    private val options = EsdeTranslateOptions(JarnLooks.Default.colors.toThemeColors(), "Fixture", 0.2f)

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
        fixture.capabilities()
    }

    private fun translate(body: String): EsdeTranslation {
        fixture.theme(body = body)
        return EsdeThemeTranslator.translate(EsdeThemeParser().parse(fixture.root, listOf(nes)), options)
    }

    private fun EsdeTranslation.changed(note: EsdeTranslationNote) = report.adjusted.filter { it.note == note }.mapNotNull { it.element?.name }
    private fun EsdeTranslation.left(note: EsdeTranslationNote) = report.notUsed.filter { it.note == note }.mapNotNull { it.element?.name }
    private fun ViewSpec.layer(id: String) = layers.first { it.id == id }
    private fun ViewSpec.right(id: String) = layer(id).rect.let { it.left() + it.width }

    @Test
    fun `a value grows along its row to the next value, and one reaching into the next value is cut`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.4</size></textlist>
              <text name="developer"><pos>0.5 0.6</pos><size>0.1 0.03</size><metadata>developer</metadata></text>
              <datetime name="released"><pos>0.8 0.6</pos><size>0.15 0.03</size><metadata>releasedate</metadata></datetime>
              <text name="publisher"><pos>0.5 0.7</pos><size>0.1 0.03</size><metadata>publisher</metadata></text>
              <text name="genre"><pos>0.05 0.8</pos><size>0.4 0.03</size><metadata>genre</metadata></text>
              <datetime name="year"><pos>0.3 0.8</pos><size>0.1 0.03</size><metadata>releasedate</metadata></datetime>
              <text name="players"><pos>0.62 0.85</pos><size>0.02 0.03</size><metadata>players</metadata></text>
              <text name="plays"><pos>0.64 0.85</pos><size>0.2 0.03</size><metadata>playcount</metadata></text>
            </view>
            """,
        ).spec.views.games!!
        assertEquals(0.795f, games.right("text-developer"), EPSILON)
        assertTrue(games.right("text-publisher") > 0.65f)
        assertTrue(games.right("text-publisher") <= 0.9f + EPSILON)
        assertTrue(games.right("text-genre") <= 0.3f)
        assertEquals(0.64f, games.right("text-players"), 0.006f)
        assertTrue(games.layer("text-players").rect.width >= 0.05f)
    }

    @Test
    fun `the description closes the stack, icons ride in it, and dividers between its rows go`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.55 0.1</pos><size>0.4 0.7</size></textlist>
              <text name="title"><pos>0.05 0.2</pos><size>0.4 0.03</size><metadata>name</metadata></text>
              <image name="developer-icon"><pos>0.05 0.25</pos><maxSize>0.03 0.03</maxSize><path>./dev.svg</path></image>
              <text name="developer"><pos>0.08 0.25</pos><size>0.3 0.03</size><metadata>developer</metadata></text>
              <image name="line1"><pos>0.05 0.29</pos><size>0.4 0.004</size><path>./line.svg</path></image>
              <rating name="stars"><pos>0.05 0.3</pos><size>0.15 0.02</size></rating>
              <text name="description"><pos>0.05 0.38</pos><size>0.4 0.15</size><metadata>description</metadata></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        val stack = games.layer("text-title").stack
        assertNotNull(stack)
        assertEquals(stack, games.layer("text-description").stack)
        assertEquals(stack, games.layer("image-developer-icon").stack)
        assertTrue(games.layers.none { it.id == "image-line1" })
        assertEquals(listOf("line1"), result.left(EsdeTranslationNote.DividerInDetails))
        val icon = games.layer("image-developer-icon").rect
        assertTrue(icon.left() + icon.width <= games.layer("text-developer").rect.left() + EPSILON)
        assertTrue(games.layer("rating-stars").rect.height + EPSILON >= MIN_TEXT_ROOM)
    }

    @Test
    fun `a fixed label joins its value's row instead of making a row of its own`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.55 0.1</pos><size>0.4 0.7</size></textlist>
              <datetime name="released"><pos>0.2 0.2</pos><size>0.2 0.04</size><metadata>releasedate</metadata></datetime>
              <text name="count1"><pos>0.21 0.25</pos><metadata>players</metadata><fontSize>0.05</fontSize></text>
              <text name="count2"><pos>0.2 0.255</pos><text>x</text><fontSize>0.03</fontSize></text>
            </view>
            """,
        ).spec.views.games!!
        val label = games.layer("text-count2").rect
        val value = games.layer("text-count1").rect
        assertEquals(value.top(), label.top(), EPSILON)
        assertEquals(value.height, label.height, EPSILON)
        assertTrue(label.left() + label.width <= value.left() + EPSILON)
    }

    @Test
    fun `a frame around info Jarn leaves out goes with its icon, and an icon named for a left out value goes too`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.6</size></textlist>
              <image name="clock-frame"><pos>0.8 0.02</pos><size>0.18 0.06</size><path>./frame.png</path></image>
              <image name="watch"><pos>0.81 0.03</pos><size>0.02 0.03</size><path>./watch.svg</path></image>
              <clock name="clock"><pos>0.84 0.03</pos><size>0.12 0.04</size></clock>
              <image name="players-frame"><pos>0.5 0.8</pos><size>0.2 0.06</size><path>./frame.png</path></image>
              <text name="players"><pos>0.52 0.81</pos><size>0.15 0.04</size><metadata>players</metadata></text>
              <image name="playtime-icon"><pos>0.68 0.82</pos><size>0.02 0.03</size><path>./time.svg</path></image>
              <text name="playtime"><pos>0.71 0.81</pos><size>0.1 0.04</size><metadata>playtime</metadata></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        assertTrue(games.layers.none { it.id == "image-clock-frame" || it.id == "image-watch" })
        assertEquals(listOf("clock-frame"), result.left(EsdeTranslationNote.FrameWithoutValue))
        assertTrue(games.layers.any { it.id == "image-players-frame" })
        assertTrue(games.layers.none { it.id == "image-playtime-icon" })
        assertTrue("playtime-icon" in result.left(EsdeTranslationNote.IconWithoutValue))
    }

    @Test
    fun `text on Jarn's bigger focused card moves off it and pushes the details beyond it along`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.5</size><itemSize>0.3 0.3</itemSize><itemScale>1.2</itemScale></carousel>
              <text name="count"><pos>0.5 0.45</pos><origin>0.5 0</origin><size>0.3 0.04</size><systemdata>gamecount</systemdata></text>
              <text name="name"><pos>0.5 0.3</pos><origin>0.5 0</origin><size>0.3 0.04</size><systemdata>name</systemdata></text>
            </view>
            """,
        )
        val systems = result.spec.views.systems!!
        val shelf = systems.primary as ThemePrimary.Shelf
        val focusedTop = shelf.box.top() + shelf.box.height / 2f - shelf.itemSize!!.height / 2f
        val count = systems.layer("text-count").rect
        val name = systems.layer("text-name").rect
        assertTrue(count.top() + count.height < focusedTop)
        assertTrue(name.top() + name.height <= count.top() + EPSILON)
        assertTrue(name.top() >= options.systemsTopClear - EPSILON)
        assertTrue(result.changed(EsdeTranslationNote.KeptClearOfFocus).containsAll(listOf("count", "name")))
    }

    @Test
    fun `big faded text over a stack draws behind it and keeps its size`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.7</size></textlist>
              <datetime name="year"><pos>0.95 0.4</pos><origin>1 0</origin><size>0.4 0.2</size><metadata>releasedate</metadata><fontSize>0.15</fontSize><opacity>0.4</opacity></datetime>
              <text name="title"><pos>0.6 0.45</pos><size>0.3 0.04</size><metadata>name</metadata></text>
              <text name="developer"><pos>0.6 0.5</pos><size>0.3 0.04</size><metadata>developer</metadata></text>
            </view>
            """,
        ).spec.views.games!!
        val year = games.layer("datetime-year")
        assertTrue(year.z < games.layer("text-title").z)
        assertEquals(0.4f, year.rect.width, EPSILON)
    }

    @Test
    fun `a text list widens into free room beside it on narrow screens only`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.6 0.1</pos><size>0.3 0.7</size></textlist>
              <image name="art"><pos>0.05 0.2</pos><size>0.4 0.4</size><imageType>screenshot</imageType></image>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        assertEquals(0.3f, games.primary.box.width, EPSILON)
        val narrow = games.narrowView().primary.box
        assertTrue(narrow.left() < 0.6f && narrow.left() >= 0.45f)
        assertTrue(narrow.left() + narrow.width > 0.9f)
        assertTrue(EsdeTranslationNote.NarrowListWidened in result.report.adjusted.map { it.note })
    }

    @Test
    fun `an icon in a wide maxSize box keeps to its origin's side`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.7</size></textlist>
              <image name="players-icon"><pos>0.6 0.8</pos><origin>0 0.5</origin><maxSize>0.12 0.03</maxSize><path>./pad.svg</path></image>
              <text name="players"><pos>0.62 0.8</pos><origin>0 0.5</origin><size>0.1 0.04</size><metadata>players</metadata></text>
            </view>
            """,
        ).spec.views.games!!
        val icon = games.layer("image-players-icon").rect
        assertEquals(0.6f, icon.left(), EPSILON)
        assertTrue(icon.left() + icon.width <= 0.62f + EPSILON)
    }
}
