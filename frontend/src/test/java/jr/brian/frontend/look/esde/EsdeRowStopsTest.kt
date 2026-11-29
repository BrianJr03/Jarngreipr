package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.SystemTextField
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.ViewSpec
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

private const val EPSILON = 0.001f

/** The label width that showed "Released" whole on the Thor; a hair narrower cut it. */
private const val RELEASED_FITS_WIDTH = 0.08f

/**
 * #610 follow-ups: values clear the rating stars on their row, and stop at a fixed label's words
 * rather than its box. Written from scratch (no theme XML is copied).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeRowStopsTest {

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

    private fun games(body: String): ViewSpec {
        fixture.theme(body = "<view name=\"gamelist\"><textlist name=\"games\"><pos>0.05 0.1</pos><size>0.3 0.7</size></textlist>$body</view>")
        return EsdeThemeTranslator.translate(EsdeThemeParser().parse(fixture.root, listOf(nes)), options).spec.views.games!!
    }

    private fun ViewSpec.layer(id: String) = layers.first { it.id == id }

    @Test
    fun `a value starting over the rating stars moves to where they end, and the row above stays`() {
        val games = games(
            """
            <text name="developer"><pos>0.5 0.46</pos><size>0.3 0.03</size><metadata>developer</metadata></text>
            <rating name="stars"><pos>0.5 0.5</pos><size>0 0.03</size></rating>
            <text name="genre"><pos>0.56 0.5</pos><size>0.3 0.03</size><metadata>genre</metadata></text>
            """,
        )
        val stars = games.layer("rating-stars")
        val genre = games.layer("text-genre")
        val starsEnd = stars.rect.left() + (5 * (stars.rect.height * ESDE_REFERENCE_STAGE_DP - TEXT_PLATE_HEIGHT_DP) + TEXT_PLATE_WIDTH_DP) /
            ESDE_REFERENCE_STAGE_WIDTH_DP
        assertTrue("genre ${genre.rect.left()} starts over stars ending $starsEnd", genre.rect.left() >= starsEnd)
        assertTrue(genre.rect.left() + genre.rect.width >= 0.86f - EPSILON)
        assertEquals(0.5f, games.layer("text-developer").rect.left(), EPSILON)
    }

    @Test
    fun `a value beside a right aligned label stops at the label's words, not its box`() {
        val games = games(
            """
            <text name="publisher"><pos>0.5 0.6</pos><size>0.08 0.03</size><metadata>publisher</metadata></text>
            <text name="label"><pos>0.57 0.6</pos><size>0.15 0.03</size><text>Last Played:</text><horizontalAlignment>right</horizontalAlignment></text>
            <datetime name="played"><pos>0.725 0.6</pos><size>0.12 0.03</size><metadata>lastplayed</metadata></datetime>
            """,
        )
        val label = games.layer("text-label")
        val publisher = games.layer("text-publisher")
        val labelRight = label.rect.left() + label.rect.width
        val publisherRight = publisher.rect.left() + publisher.rect.width
        assertEquals(textWidth("Last Played:", ThemeTextRole.Caption), label.rect.width, EPSILON)
        assertEquals(label.rect.left(), publisherRight, EPSILON)
        assertTrue(publisherRight > labelRight - wordsWidth("Last Played:".length, ThemeTextRole.Caption))
    }

    @Test
    fun `a fixed label is never measured narrower than its words draw on the Thor`() {
        assertTrue(textWidth("Released", ThemeTextRole.Caption) >= RELEASED_FITS_WIDTH)
        assertTrue(textWidth(":", ThemeTextRole.Caption) >= textWidth("a", ThemeTextRole.Caption))
    }

    @Test
    fun `a game count without its word binds to the bare number`() {
        assertEquals(SystemTextField.GameCountNumber, systemFieldOf("gamecountGamesNoText"))
        assertEquals(SystemTextField.GameCount, systemFieldOf("gamecountGames"))
    }
}
