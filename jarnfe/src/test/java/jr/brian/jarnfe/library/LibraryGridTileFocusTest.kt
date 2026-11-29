package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themekit.LocalThemeArtFocus
import jr.brian.jarnfe.themekit.LocalThemeArtLook
import jr.brian.jarnfe.themekit.ThemeArtLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #614: grid tiles dim around the focused one as a shelf's neighbors do, and a theme's levels take the whole tile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryGridTileFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private var tile: Modifier? = null
    private var focus: (() -> Float)? = null
    private var artLook: ThemeArtLook? = null

    private fun show(selected: () -> Boolean, dimNeighbors: Boolean, look: ThemeArtLook? = null) {
        rule.setContent {
            JarnTheme {
                CompositionLocalProvider(LocalThemeArtLook provides look) {
                    LibraryGridTileFocus(selected(), dimNeighbors) { modifier ->
                        tile = modifier
                        focus = LocalThemeArtFocus.current
                        artLook = LocalThemeArtLook.current
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `a tile eases between a neighbor's dim and full focus`() {
        var selected by mutableStateOf(false)
        show({ selected }, dimNeighbors = true)
        assertNotEquals(Modifier, tile)
        assertEquals(0f, focus!!(), 0f)

        selected = true
        rule.waitForIdle()
        assertEquals(1f, focus!!(), 0f)

        selected = false
        rule.waitForIdle()
        assertEquals(0f, focus!!(), 0f)
    }

    @Test
    fun `with the border on and no theme look a tile draws as it is`() {
        show({ false }, dimNeighbors = false)

        assertEquals(Modifier, tile)
        assertNull(focus)
    }

    @Test
    fun `a theme's dimming takes the whole tile and its art keeps only the tint`() {
        val tint = ThemeTint(ThemeColor(0xFF303030.toInt()))
        show({ false }, dimNeighbors = true, look = ThemeArtLook(tint = tint, unfocusedSaturation = 0f, unfocusedDimming = 0.5f))

        assertNotEquals(Modifier, tile)
        assertEquals(ThemeArtLook(tint = tint), artLook)
    }

    @Test
    fun `a neighbor's alpha matches the shelf's and the focused tile is whole`() {
        assertEquals(SHELF_NEIGHBOR_ALPHA, gridTileAlpha(0f), 0f)
        assertEquals(1f, gridTileAlpha(1f), 0f)
        assertEquals(1f, gridTileAlpha(2f), 0f)
    }
}
