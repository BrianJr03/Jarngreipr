package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A spine's case band with no logo shows the system's short name, inside the band. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryStacksBandTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `no logo shows the short name inside the band`() {
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(22.dp, 200.dp)) { StacksCaseBandStrip(StacksCaseBand(jarnSystemCase("ps2"), logoPath = null)) }
            }
        }
        val name = rule.onNodeWithText("PS2").getUnclippedBoundsInRoot()
        assertTrue("name ends at ${name.bottom}", name.bottom.value <= STACKS_CASE_BAND_DP)
    }

    @Test
    fun `PS3 shows its short name even when it has a logo`() {
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(22.dp, 200.dp)) {
                    StacksCaseBandStrip(StacksCaseBand(jarnSystemCase("ps3"), logoPath = "/sdcard/ES-DE/logos/ps3.png"))
                }
            }
        }
        rule.onNodeWithText("PS3").assertExists()
    }
}
