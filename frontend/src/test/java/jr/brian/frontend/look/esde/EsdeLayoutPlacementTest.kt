package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.GameTextField
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeDateField
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.ui.theme.JarnLooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val EPSILON = 0.001f

/** Jarn's text roles' line heights in dp, smallest first, to check a layer's room against. */
private val LINE_DP = mapOf("Caption" to 16f, "CaptionStrong" to 16f, "Label" to 18f, "LabelStrong" to 18f, "Body" to 22f)

/**
 * #593: the placement and readability gaps left after #588, written from scratch (no theme XML
 * is copied): a wheel moved down the side by its offset, labels too narrow for their words,
 * text too short for its plate, icons beside a value, and a logo above the header band.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeLayoutPlacementTest {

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

    @Test
    fun `a left aligned wheel moved by its offset runs down the right side`() {
        val result = translate(
            """
            <view name="gamelist">
              <carousel name="wheel"><pos>0 0</pos><size>1.4 1</size><type>verticalWheel</type><imageType>marquee</imageType>
                <itemSize>0.2 0.1</itemSize><itemScale>1.2</itemScale><wheelHorizontalAlignment>left</wheelHorizontalAlignment>
                <horizontalOffset>0.5</horizontalOffset></carousel>
            </view>
            """,
        )
        val shelf = result.spec.views.games!!.primary as ThemePrimary.Shelf
        assertEquals(ThemeAxis.Vertical, shelf.axis)
        // Left edge 0, moved by half of 1.4: the items start at 0.7 and are 0.2 wide.
        assertEquals(0.8f, shelf.box.left() + shelf.box.width / 2f, EPSILON)
        assertTrue(shelf.box.width < 0.4f)
        assertTrue(shelf.box.width >= 0.24f)
        assertTrue(shelf.box.left() + shelf.box.width <= 1f + EPSILON)
    }

    @Test
    fun `a label too narrow for its words widens where it is free, and a value beside it stops at it`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.5</size></textlist>
              <text name="released"><pos>0.8 0.7</pos><size>0.08 0.06</size><horizontalAlignment>right</horizontalAlignment><text>Released on:</text></text>
              <datetime name="releasedDate"><pos>0.9 0.7</pos><size>0.09 0.06</size><metadata>releasedate</metadata></datetime>
              <text name="played"><pos>0.6 0.8</pos><size>0.08 0.06</size><horizontalAlignment>right</horizontalAlignment><text>Played last:</text></text>
              <text name="players"><pos>0.52 0.8</pos><size>0.09 0.06</size><metadata>players</metadata></text>
              <datetime name="playedDate"><pos>0.7 0.8</pos><size>0.09 0.06</size><metadata>lastplayed</metadata></datetime>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        val released = games.layer("text-released").rect
        assertEquals(0.88f, released.left() + released.width, EPSILON)
        assertTrue(released.width > 0.08f)
        val played = games.layer("text-played").rect
        assertTrue(games.layer("text-players").rect.let { it.left() + it.width } <= played.left() + EPSILON)
        assertTrue(played.left() + played.width <= games.layer("datetime-playedDate").rect.left() + EPSILON)
        assertTrue("released" in result.changed(EsdeTranslationNote.TextRoomGrown))
    }

    @Test
    fun `text never has less room than one line of its role on its plate`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.3</pos><size>1 0.5</size></carousel>
              <text name="count"><pos>0.5 0.82</pos><origin>0.5 0</origin><size>0.3 0.05</size><systemdata>gamecount</systemdata><fontSize>0.04</fontSize></text>
            </view>
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.1</pos><size>0.45 0.5</size></textlist>
              <text name="title"><pos>0.01 0.72</pos><size>0.43 0.06</size><metadata>name</metadata><fontSize>0.05</fontSize></text>
              <rating name="stars"><pos>0.6 0.75</pos><size>0.1 0.03</size></rating>
              <text name="blurb"><pos>0.01 0.78</pos><size>0.43 0.12</size><metadata>description</metadata><fontSize>0.02</fontSize></text>
            </view>
            """,
        )
        val texts = listOfNotNull(result.spec.views.systems, result.spec.views.games).flatMap { it.layers }.filterIsInstance<ThemeLayer.Text>()
        assertEquals(setOf("text-count", "text-title", "text-blurb"), texts.map { it.id }.toSet())
        texts.forEach { text ->
            val roomDp = text.rect.height * ESDE_REFERENCE_STAGE_DP
            assertTrue("${text.id} has $roomDp dp", roomDp + EPSILON >= LINE_DP.getValue(text.style.name) * text.maxLines + TEXT_PLATE_HEIGHT_DP)
        }
        val title = result.spec.views.games!!.layer("text-title").rect
        val blurb = result.spec.views.games!!.layer("text-blurb").rect
        assertTrue(blurb.top() + EPSILON >= title.top() + title.height)
        assertTrue("blurb" in result.changed(EsdeTranslationNote.TextRoomShared))
    }

    @Test
    fun `icons and labels beside a value show only with it, and an icon whose value is left out goes`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.5</pos><size>0.3 0.4</size></textlist>
              <image name="year"><pos>0.4 0.2</pos><origin>0.5 0.5</origin><maxSize>0.03 0.03</maxSize><path>./calendar.svg</path></image>
              <datetime name="year"><pos>0.42 0.18</pos><size>0.2 0.04</size><metadata>releasedate</metadata></datetime>
              <image name="pad"><pos>0.4 0.3</pos><origin>0.5 0.5</origin><maxSize>0.04 0.06</maxSize><path>./pad.png</path></image>
              <text name="count1"><pos>0.43 0.28</pos><size>0.2 0.06</size><metadata>players</metadata></text>
              <text name="count2"><pos>0.65 0.28</pos><size>0.05 0.06</size><text>x</text></text>
              <image name="heart"><pos>0.4 0.4</pos><origin>0.5 0.5</origin><maxSize>0.03 0.03</maxSize><path>./heart.svg</path></image>
              <text name="heart"><pos>0.42 0.38</pos><size>0.2 0.04</size><metadata>favorite</metadata></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        assertEquals(ThemeDateField.ReleaseDate, games.layer("image-year").visibleWhen?.hasDate)
        assertEquals(GameTextField.Players, games.layer("image-pad").visibleWhen?.hasText)
        assertEquals(GameTextField.Players, games.layer("text-count2").visibleWhen?.hasText)
        assertNull(games.layer("text-count1").visibleWhen)
        assertTrue(games.layers.none { it.id == "image-heart" })
        assertEquals(listOf("heart"), result.left(EsdeTranslationNote.IconWithoutValue))
        assertTrue(result.changed(EsdeTranslationNote.ShownWithItsValue).containsAll(listOf("year", "pad", "count2")))
    }

    @Test
    fun `a logo inside the header band moves down with what sits under it, keeping its order`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0.5 0.3</pos><origin>0.5 0</origin><size>0.98 0.6</size></carousel>
              <image name="logo"><pos>0.5 0.1</pos><origin>0.5 0</origin><maxSize>0.3 0.1</maxSize><path>./logos/${'$'}{system.theme}.svg</path></image>
              <text name="count"><pos>0.5 0.228</pos><origin>0.5 0.5</origin><systemdata>gamecount</systemdata><fontSize>0.03</fontSize></text>
            </view>
            """,
        )
        val systems = result.spec.views.systems!!
        val logo = systems.layer("image-logo").rect
        val count = systems.layer("text-count").rect
        assertTrue(logo.top() >= options.systemsTopClear - EPSILON)
        assertTrue(logo.top() + logo.height <= count.top() + EPSILON)
        assertTrue(count.top() + count.height <= systems.primary.box.top() + EPSILON)
        assertTrue(EsdeTranslationNote.MovedBelowHeaderBand in result.report.adjusted.map { it.note })
    }
}
