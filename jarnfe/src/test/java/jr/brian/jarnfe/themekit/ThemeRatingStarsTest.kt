package jr.brian.jarnfe.themekit

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeRect
import jr.brian.jarnfe.library.JarnGameMetadata
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.ratingText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #612: a rating as the library hands it over ("80%") draws real stars. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeRatingStarsTest {
    @get:Rule
    val rule = createComposeRule()

    private val layer = ThemeLayer.Rating(id = "rating", rect = ThemeRect(0.1f, 0.1f, 0.4f, 0.1f))
    private val focus = FocusedItem.Game(
        JarnLibraryGame(id = "a", systemId = "snes", title = "Chrono Trigger", metadata = JarnGameMetadata(rating = ratingText(0.8f))),
    )

    @Test
    fun `a library rating draws stars with a real size`() {
        rule.setContent {
            Box(Modifier.size(200.dp, 40.dp)) { ThemeRatingLayer(layer, focus) }
        }
        assertStarsDrawn()
    }

    @Test
    fun `a stacked library rating draws stars with a real size`() {
        rule.setContent {
            CompositionLocalProvider(LocalThemeStacked provides true) {
                Box(Modifier.size(200.dp, 40.dp)) { ThemeRatingLayer(layer, focus) }
            }
        }
        assertStarsDrawn()
    }

    private fun assertStarsDrawn() {
        val bounds = rule.onNodeWithTag(THEME_RATING_STARS_TAG).getBoundsInRoot()
        val height = bounds.bottom - bounds.top
        val width = bounds.right - bounds.left
        assertTrue("stars are $height high", height > 0.dp)
        assertTrue("stars are $width wide", width > height)
    }
}
