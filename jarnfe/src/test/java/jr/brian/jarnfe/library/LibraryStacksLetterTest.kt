package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isUnspecified
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.core.ui.theme.JarnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Thor's game list area under its title: 1920 by 860 px at 369 dpi, in dp. */
private const val AREA_WIDTH = 832f
private const val AREA_HEIGHT = 373f

/** The Stacks games template box in that area. */
private const val BOX_LEFT = 0.03f
private const val BOX_TOP = 0.267f
private const val BOX_WIDTH = 0.94f
private const val BOX_HEIGHT = 0.643f
private const val END_INSET = 24f
private const val SLACK = 0.5f

/**
 * The big outlined letter shows whole: its text is never cut by its own line box (it was, at a 44dp
 * line under a 56sp glyph), it stands on the box's top edge, 24dp in from the box's right edge,
 * and stays inside the drawable area.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w900dp-h420dp")
class LibraryStacksLetterTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `the letter keeps the font's own line height so the glyph is never cut`() {
        val style = stacksLetterStyle(JarnType().display, strokePx = 2f)
        assertTrue(style.lineHeight.isUnspecified)
        assertEquals(STACKS_LETTER_FONT_SP, style.fontSize.value, 0f)
    }

    @Test
    fun `the whole letter shows above the box at its right`() {
        val metrics = StacksMetrics(
            unitPx = 1f,
            widthPx = 783,
            heightPx = 240,
            topPx = 20f,
            tabPx = 17f,
            anchorUnits = 302f,
            before = 10,
            after = 22,
            shape = StacksShape(),
            density = 1f,
        )
        val boxLeft = AREA_WIDTH * BOX_LEFT
        val boxTop = AREA_HEIGHT * BOX_TOP
        val boxRight = boxLeft + AREA_WIDTH * BOX_WIDTH
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(AREA_WIDTH.dp, AREA_HEIGHT.dp)) {
                    Box(
                        Modifier
                            .offset(boxLeft.dp, boxTop.dp)
                            .size((AREA_WIDTH * BOX_WIDTH).dp, (AREA_HEIGHT * BOX_HEIGHT).dp),
                    ) { StacksBigLetter("W", StacksScroll(0f), metrics) }
                }
            }
        }
        rule.waitForIdle()
        val node = rule.onNodeWithTag(STACKS_LETTER_TAG)
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        assertFalse("the glyph is taller than its line box and is cut", layout.didOverflowHeight)
        assertTrue(layout.getLineBottom(0) <= layout.size.height)
        val bounds = node.getUnclippedBoundsInRoot()
        assertTrue("the letter starts above the area: ${bounds.top}", bounds.top.value >= 0f)
        assertEquals(boxTop, bounds.bottom.value, SLACK)
        assertEquals(boxRight - END_INSET, bounds.right.value, SLACK)
        assertTrue(bounds.left.value >= 0f && bounds.right.value <= AREA_WIDTH)
    }
}
