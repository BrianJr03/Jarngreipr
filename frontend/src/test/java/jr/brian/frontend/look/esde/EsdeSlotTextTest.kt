package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeTextRole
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

/**
 * #611: text set into the slots of one theme picture (a details panel) keeps the theme's place,
 * alignment and color and draws bare, and a clock slider with no clock goes. Written from scratch
 * (no theme XML is copied). Slot text shorter than a line grows to one, and its panel fills its box.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeSlotTextTest {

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

    private fun ViewSpec.layer(id: String) = layers.first { it.id == id }

    @Test
    fun `details on a panel of slots keep the theme's place and color, with no plate and no stack`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.3 0.7</size></textlist>
                <image name="slots"><pos>0.4 0.5</pos><size>0.25 0.3</size><path>./slots.png</path><metadataElement>true</metadataElement><zIndex>5</zIndex></image>
              <datetime name="released"><pos>0.42 0.5</pos><size>0.45 0.06</size><metadata>releasedate</metadata><fontSize>0.026</fontSize><verticalAlignment>top</verticalAlignment><color>403a46</color></datetime>
              <text name="players"><pos>0.42 0.56</pos><size>0.45 0.06</size><metadata>players</metadata><fontSize>0.026</fontSize><verticalAlignment>top</verticalAlignment><color>403a46</color></text>
              <text name="developer"><pos>0.42 0.62</pos><size>0.2 0.06</size><metadata>developer</metadata><fontSize>0.026</fontSize><verticalAlignment>top</verticalAlignment></text>
            </view>
            """,
        ).spec.views.games!!
        val released = games.layer("datetime-released") as ThemeLayer.Date
        assertEquals(ThemeColor.parse("#403A46"), released.slotColor)
        assertEquals(ThemeAlign.Start, released.verticalAlign)
        assertNull(released.stack)
        val players = games.layer("text-players") as ThemeLayer.Text
        assertEquals(0.56f, players.rect.top(), EPSILON)
        assertEquals(0.45f, players.rect.width, EPSILON)
        assertNull(players.stack)
        assertEquals(ThemeColor.parse("#000000"), (games.layer("text-developer") as ThemeLayer.Text).slotColor)
    }

    @Test
    fun `a label and its value on one small picture both keep their slot`() {
        val systems = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.6</pos><size>1 0.3</size></carousel>
              <image name="counter"><pos>0.4 0.3</pos><size>0.24 0.07</size><path>./counter.png</path></image>
              <text name="label"><pos>0.42 0.31</pos><size>0.1 0.05</size><text>Total Games:</text><color>e0e0e0</color></text>
              <text name="count"><pos>0.53 0.31</pos><size>0.1 0.05</size><systemdata>gamecount</systemdata><color>403a46</color></text>
            </view>
            """,
        ).spec.views.systems!!
        val count = systems.layer("text-count") as ThemeLayer.Text
        assertEquals(ThemeColor.parse("#403A46"), count.slotColor)
        assertEquals(0.1f, count.rect.width, EPSILON)
        assertEquals(ThemeColor.parse("#E0E0E0"), (systems.layer("text-label") as ThemeLayer.Text).slotColor)
    }

    @Test
    fun `slot text shorter than a line grows to one line around its middle, and its panel fills its box`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.3 0.7</size></textlist>
              <image name="slots"><pos>0.5 0.5</pos><size>0.4 0</size><path>./slots.png</path><metadataElement>true</metadataElement><zIndex>5</zIndex></image>
              <text name="developer"><pos>0.52 0.52</pos><size>0.3 0.018</size><metadata>developer</metadata><fontSize>0.018</fontSize><color>bbbbbb</color></text>
              <text name="publisher"><pos>0.52 0.56</pos><size>0.3 0.018</size><metadata>publisher</metadata><fontSize>0.018</fontSize><color>bbbbbb</color></text>
            </view>
            """,
        ).spec.views.games!!
        val line = roleLineDp(ThemeTextRole.Caption) / ESDE_REFERENCE_STAGE_DP
        val developer = games.layer("text-developer")
        assertTrue(developer.inSlot)
        assertEquals(line, developer.rect.height, EPSILON)
        assertEquals(0.52f + 0.009f, developer.rect.top() + developer.rect.height / 2f, EPSILON)
        assertEquals(ThemeFit.Fill, (games.layer("image-slots") as ThemeLayer.Picture).fit)
    }

    @Test
    fun `text on art or on a plain list keeps its plate`() {
        val games = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.1</pos><size>0.3 0.7</size></textlist>
              <image name="fanart"><pos>0 0</pos><size>1 1</size><imageType>fanart</imageType></image>
              <text name="players"><pos>0.42 0.56</pos><size>0.2 0.06</size><metadata>players</metadata><color>403a46</color></text>
            </view>
            """,
        ).spec.views.games!!
        assertNull((games.layer("text-players") as ThemeLayer.Text).slotColor)
    }

    @Test
    fun `a clock slider whose size the theme leaves to its picture goes with the clock`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.3</pos><size>0.3 0.5</size></textlist>
              <image name="slider"><pos>1 0.04</pos><origin>1 0</origin><size>0.315 0</size><path>./slider.png</path></image>
              <clock name="clock"><pos>0.735 0.064</pos></clock>
            </view>
            """,
        )
        assertTrue(result.spec.views.games!!.layers.none { it.id == "image-slider" })
        assertTrue(result.report.notUsed.any { it.element?.name == "slider" && it.note == EsdeTranslationNote.FrameWithoutValue })
    }
}
