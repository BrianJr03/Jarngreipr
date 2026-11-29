package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.stack
import jr.brian.core.ui.theme.JarnLooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

private const val EPSILON = 0.001f

/**
 * #610 follow-ups from the second design review, written from scratch (no theme XML is copied): a
 * short value pushes its neighbor along instead of ending in "...", values stop at fixed labels on
 * their row, focus clearance covers fixed labels and keeps text out from under art drawn over it,
 * icons ride with the value they wait for, labels for left-out values go, and a stack's last row
 * keeps the room below it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeDetailFollowupTest {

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
    fun `a year with no room pushes the next value along instead of being cut`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.5</pos><size>0.4 0.4</size></textlist>
              <datetime name="year"><pos>0.01 0.2</pos><size>0.048 0.04</size><metadata>releasedate</metadata><format>%Y</format></datetime>
              <text name="developer"><pos>0.063 0.2</pos><size>0.5 0.04</size><metadata>developer</metadata></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        val year = games.layer("datetime-year").rect
        assertTrue(year.width + EPSILON >= wordsWidth(MIN_VALUE_GLYPHS, games.layer("datetime-year").textRole))
        assertTrue(year.left() + year.width <= games.layer("text-developer").rect.left() + EPSILON)
        assertEquals(0.563f, games.right("text-developer"), EPSILON)
        assertTrue("developer" in result.changed(EsdeTranslationNote.TextRoomShared))
    }

    @Test
    fun `a value reaching under a fixed label on its row stops at the label`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.4</size></textlist>
              <text name="publisher"><pos>0.6 0.8</pos><size>0.25 0.04</size><metadata>publisher</metadata></text>
              <text name="lastPlayed"><pos>0.85 0.8</pos><origin>1 0</origin><size>0.12 0.04</size><horizontalAlignment>right</horizontalAlignment><text>Last Played:</text></text>
              <datetime name="lastPlayedDate"><pos>0.86 0.8</pos><size>0.12 0.04</size><metadata>lastplayed</metadata></datetime>
            </view>
            """,
        ).spec.views.games!!
        val label = games.layer("text-lastPlayed").rect
        assertTrue(games.right("text-publisher") <= label.left() + EPSILON)
    }

    @Test
    fun `a fixed label on the focused card moves off it, and one with no room goes`() {
        val result = translate(
            """
            <view name="gamelist">
              <carousel name="games"><pos>0 0</pos><size>1 0.6</size><itemSize>0.2 0.3</itemSize><itemScale>1.2</itemScale><horizontalOffset>-0.25</horizontalOffset></carousel>
              <text name="start"><pos>0.25 0.45</pos><origin>0.5 0</origin><size>0.1 0.05</size><text>Start</text></text>
              <text name="tab"><pos>0.25 0.03</pos><origin>0.5 0</origin><size>0.2 0.05</size><text>Games</text></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        assertTrue(games.layer("text-start").rect.top() > 0.45f)
        assertTrue("start" in result.changed(EsdeTranslationNote.KeptClearOfFocus))
        assertTrue(games.layers.none { it.id == "text-tab" })
        assertEquals(listOf("tab"), result.left(EsdeTranslationNote.LabelUnderFocus))
    }

    @Test
    fun `text kept clear of the focused card never moves under art drawn over it`() {
        val result = translate(
            """
            <view name="gamelist">
              <carousel name="games"><pos>0 0.3</pos><size>1 0.6</size><itemSize>0.2 0.4</itemSize><itemScale>1.3</itemScale></carousel>
              <image name="marquee"><pos>0.4 0.02</pos><size>0.2 0.18</size><imageType>marquee</imageType><zIndex>60</zIndex></image>
              <datetime name="released"><pos>0.42 0.21</pos><size>0.2 0.06</size><metadata>releasedate</metadata></datetime>
              <text name="players"><pos>0.45 0.3</pos><size>0.2 0.06</size><metadata>players</metadata></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        val marquee = games.layer("image-marquee").rect
        listOf("datetime-released", "text-players").forEach { id ->
            assertTrue(id, !games.layer(id).rect.overlapsBox(marquee))
        }
    }

    @Test
    fun `an icon rides with the value it waits for, not the row it happens to sit nearest`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.55 0.1</pos><size>0.4 0.7</size></textlist>
              <text name="title"><pos>0.03 0.2</pos><size>0.4 0.04</size><metadata>name</metadata></text>
              <datetime name="releasedatedate"><pos>0.05 0.25</pos><size>0.05 0.03</size><metadata>releasedate</metadata></datetime>
              <text name="developer"><pos>0.11 0.265</pos><size>0.3 0.03</size><metadata>developer</metadata></text>
              <image name="date-icon"><pos>0.03 0.255</pos><size>0.015 0.024</size><path>./date.svg</path></image>
              <text name="description"><pos>0.03 0.34</pos><size>0.4 0.1</size><metadata>description</metadata></text>
            </view>
            """,
        ).spec.views.games!!
        val icon = games.layer("image-date-icon")
        val date = games.layer("datetime-releasedatedate")
        assertEquals(date.stack, icon.stack)
        fun middle(rect: ThemeRect) = rect.top() + rect.height / 2f
        val iconMiddle = middle(icon.rect)
        val developer = games.layer("text-developer").rect
        assertTrue(abs(iconMiddle - middle(date.rect)) < abs(iconMiddle - middle(developer)))
    }

    @Test
    fun `a label whose value Jarn leaves out goes, even when only their role words differ`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.4 0.4</size></textlist>
              <text name="list-players-label"><pos>0.5 0.6</pos><size>0.1 0.05</size><text>Players</text></text>
              <text name="list-players-data"><pos>0.62 0.6</pos><size>0.1 0.05</size><metadata>players</metadata></text>
              <text name="list-playtime-label"><pos>0.5 0.7</pos><size>0.1 0.05</size><text>Play Time</text></text>
              <text name="list-playtime-data"><pos>0.62 0.7</pos><size>0.1 0.05</size><metadata>playtime</metadata></text>
            </view>
            """,
        )
        val games = result.spec.views.games!!
        assertTrue(games.layers.none { it.id == "text-list-playtime-label" })
        assertTrue("list-playtime-label" in result.left(EsdeTranslationNote.LabelWithoutValue))
        assertTrue(games.layers.any { it.id == "text-list-players-label" })
    }

    @Test
    fun `a stack's last row reaches down to what is below it`() {
        val games = translate(
            """
            <view name="gamelist">
              <carousel name="games"><pos>0 0.6</pos><size>1 0.3</size><itemSize>0.15 0.2</itemSize></carousel>
              <text name="title"><pos>0.03 0.1</pos><size>0.5 0.03</size><metadata>name</metadata></text>
              <text name="developer"><pos>0.03 0.14</pos><size>0.5 0.03</size><metadata>developer</metadata></text>
              <text name="description"><pos>0.03 0.18</pos><size>0.5 0.2</size><metadata>description</metadata><fontSize>0.025</fontSize></text>
              <image name="badge"><pos>0.03 0.5</pos><size>0.2 0.1</size><path>./badge.png</path></image>
            </view>
            """,
        ).spec.views.games!!
        val description = games.layer("text-description")
        assertTrue(description.stack != null)
        val badge = games.layer("image-badge").rect
        assertTrue(description.rect.top() + description.rect.height > badge.top() - 0.02f)
        assertTrue(description.rect.top() + description.rect.height <= badge.top() + EPSILON)
    }
}
