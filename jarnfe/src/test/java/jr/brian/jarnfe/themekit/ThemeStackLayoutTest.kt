package jr.brian.jarnfe.themekit

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ViewSpec
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeStackLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    private fun stacked(id: String, y: Float) = ThemeLayer.Text(
        id = id,
        rect = ThemeRect(0.5f, y, 0.4f, 0.2f),
        z = 2,
        content = ThemeText.Static(id),
        stack = "info",
    )

    @Test
    fun `a stacked layer with nothing to show leaves no hole`() {
        val view = ViewSpec(
            primary = ThemePrimary.Grid(ThemeRect(0f, 0f, 0.4f, 1f)),
            layers = listOf(stacked("title", 0.1f), stacked("rating", 0.35f), stacked("description", 0.6f)),
        )
        rule.setContent {
            Box(Modifier.size(400.dp)) {
                JarnThemeLayout(view = view, primary = {}, layer = { placed ->
                    if (placed.layer.id != "rating") {
                        Box(Modifier.fillMaxWidth().height(30.dp).testTag(placed.layer.id))
                    }
                }, insets = ThemeInsets())
            }
        }
        val title = rule.onNodeWithTag("title").getBoundsInRoot()
        val description = rule.onNodeWithTag("description").getBoundsInRoot()
        assertEquals(40.dp, title.top)
        assertEquals(title.bottom + 20.dp, description.top)
    }

    private fun icon(id: String, y: Float) = ThemeLayer.Picture(
        id = id,
        rect = ThemeRect(0.45f, y, 0.04f, 0.04f),
        z = 2,
        source = ThemePicture.File("icon.svg"),
        stack = "info",
    )

    @Test
    fun `an icon in a stack moves with its row and hides with it`() {
        val view = ViewSpec(
            primary = ThemePrimary.Grid(ThemeRect(0f, 0f, 0.4f, 1f)),
            layers = listOf(
                stacked("title", 0.1f),
                stacked("rating", 0.35f),
                icon("rating-icon", 0.36f),
                stacked("description", 0.6f),
                icon("description-icon", 0.62f),
            ),
        )
        rule.setContent {
            Box(Modifier.size(400.dp)) {
                JarnThemeLayout(view = view, primary = {}, layer = { placed ->
                    when {
                        placed.layer is ThemeLayer.Picture -> Box(Modifier.fillMaxSize().testTag(placed.layer.id))
                        placed.layer.id != "rating" -> Box(Modifier.fillMaxWidth().height(30.dp).testTag(placed.layer.id))
                    }
                }, insets = ThemeInsets())
            }
        }
        val description = rule.onNodeWithTag("description").getBoundsInRoot()
        val icon = rule.onNodeWithTag("description-icon").getBoundsInRoot()
        assertEquals(description.top + 8.dp, icon.top)
        assertEquals(description.left - (description.right - description.left) / 8, icon.left)
        rule.onNodeWithTag("rating-icon").assertIsNotDisplayed()
    }

    @Test
    fun `a row starting past the stack's bottom is left out and a long one shortens to the room left`() {
        val heights = listOf(40, 40, 100, 30)
        val rooms = mutableListOf<Int>()
        val tops = stackRowTops(
            listOf(StackSpan(0, 30), StackSpan(30, 30), StackSpan(60, 100), StackSpan(160, 30)),
            height = 120,
            minRow = 24,
        ) { index, room ->
            rooms += room
            minOf(heights[index], room)
        }
        assertEquals(listOf(0, 40, 80, null), tops)
        assertEquals(listOf(120, 80, 40), rooms)
    }

    @Test
    fun `a one-line row starting near the bottom still gets a whole line`() {
        val tops = stackRowTops(listOf(StackSpan(0, 90), StackSpan(90, 30)), height = 100, minRow = 24) { _, room -> minOf(90, room) }
        assertEquals(listOf(0, 90), tops)
    }
}
