package jr.brian.jarnfe.canvas

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Drives the art tile's swap with stand-in images that load when the test says so. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CanvasLayeredArtTest {
    @get:Rule
    val rule = createComposeRule()

    private var path by mutableStateOf<String?>(null)
    private val loads = mutableMapOf<String, () -> Unit>()
    private val failures = mutableMapOf<String, () -> Unit>()

    private fun show(first: String?) {
        path = first
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(200.dp, 100.dp)) {
                    CanvasLayeredArt(
                        path = path,
                        title = TITLE,
                        scale = ContentScale.Fit,
                        imageModifier = Modifier,
                        placeholder = { Box(Modifier.testTag(PLACEHOLDER)) },
                        image = { artPath, modifier, onLoaded, onFailed ->
                            loads[artPath] = onLoaded
                            failures[artPath] = onFailed
                            Box(modifier.testTag(tag(artPath)))
                        },
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun load(artPath: String) {
        rule.runOnIdle { loads.getValue(artPath)() }
        rule.waitForIdle()
    }

    private fun fail(artPath: String) {
        rule.runOnIdle { failures.getValue(artPath)() }
        rule.waitForIdle()
    }

    private fun showNext(next: String?) {
        rule.runOnIdle { path = next }
        rule.waitForIdle()
    }

    private fun assertShown(vararg paths: String) {
        listOf(LOGO, MARQUEE, OTHER).forEach { artPath ->
            rule.onAllNodesWithTag(tag(artPath)).assertCountEquals(if (artPath in paths) 1 else 0)
        }
    }

    @Test
    fun `the system logo stays until the marquee loads, then only the marquee is left`() {
        show(LOGO)
        load(LOGO)
        assertShown(LOGO)
        showNext(MARQUEE)
        assertShown(LOGO, MARQUEE)
        load(MARQUEE)
        assertShown(MARQUEE)
    }

    @Test
    fun `an image passed over before it loaded never takes the logo's place`() {
        show(LOGO)
        load(LOGO)
        showNext(OTHER)
        showNext(MARQUEE)
        assertShown(LOGO, MARQUEE)
        load(MARQUEE)
        assertShown(MARQUEE)
    }

    @Test
    fun `a marquee that fails shows the placeholder alone`() {
        show(LOGO)
        load(LOGO)
        showNext(MARQUEE)
        fail(MARQUEE)
        assertShown()
        rule.onNodeWithTag(PLACEHOLDER).assertExists()
    }

    @Test
    fun `no art shows the placeholder`() {
        show(null)
        assertShown()
        rule.onNodeWithTag(PLACEHOLDER).assertExists()
    }

    private companion object {
        const val TITLE = "Mario Kart 8"
        const val PLACEHOLDER = "placeholder"
        const val LOGO = "/systems/ps2/logo.svg"
        const val MARQUEE = "/games/mk8/marquee.png"
        const val OTHER = "/games/gta/marquee.png"

        fun tag(artPath: String) = "art:$artPath"
    }
}
