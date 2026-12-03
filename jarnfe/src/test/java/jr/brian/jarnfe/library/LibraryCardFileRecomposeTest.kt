package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Turning the drum must not recompose every card: each step brings one card into the pool and moves
 * the front between two, so 30 steps stay far below the 14 cards times 30 a full recompose costs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryCardFileRecomposeTest {
    @get:Rule
    val rule = createComposeRule()

    private val titles = (0 until 200).map { "Game %03d".format(it) }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `30 steps recompose only the cards that change`() {
        var bodies = 0
        val content = LibraryCardFileContent<String>(
            itemKey = { it },
            itemTitle = { it },
            onOpen = {},
            body = { _, _, _ -> SideEffect { bodies++ } },
        )
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(900.dp, 400.dp)) {
                    LibraryCardFile(items = titles, content = content, focusedKey = null, onFocused = {})
                }
            }
        }
        val drum = rule.onNodeWithContentDescription(titles[0])
        drum.requestFocus()
        rule.waitForIdle()
        bodies = 0
        repeat(STEPS) {
            rule.onNodeWithContentDescription(titles[it]).performKeyInput { pressKey(Key.DirectionDown) }
            rule.waitForIdle()
        }
        rule.onNodeWithContentDescription(titles[STEPS]).assertExists()
        println("card file: $bodies card body compositions over $STEPS steps")
        assertTrue("$bodies card body compositions over $STEPS steps", bodies <= STEPS * MAX_PER_STEP)
    }

    private companion object {
        const val STEPS = 30
        const val MAX_PER_STEP = 3
    }
}
