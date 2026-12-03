package jr.brian.jarnfe.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnMotion
import jr.brian.core.ui.theme.JarnTheme

/** The outlined letter's right edge, in from the box's right edge. */
private const val LETTER_END_DP = 24f
private const val LETTER_ALPHA = 0.8f
private const val LETTER_STROKE_DP = 2f

/** How far the letter drifts with the scroll, in design units per item a second, and at most. */
private const val LETTER_DRIFT = 2.5f
private const val LETTER_MAX_DRIFT = 40f

/** The letter's sideways drift in design units at [velocity] items a second. */
internal fun stacksLetterDrift(velocity: Float): Float =
    (velocity * LETTER_DRIFT).coerceIn(-LETTER_MAX_DRIFT, LETTER_MAX_DRIFT)

/**
 * The focused item's letter, [STACKS_LETTER_FONT_SP] and outlined in the line colour, standing on
 * the box's top edge at its right, level with a theme's title details and clear of the spines.
 * It swaps like the Jarn label, leaving up or down by the letter's order, and drifts with the
 * scroll speed unless motion is reduced.
 */
@Composable
internal fun BoxScope.StacksBigLetter(letter: String, scroll: StacksScroll, metrics: StacksMetrics) {
    val density = LocalDensity.current
    val motion = JarnTheme.motion
    val travel = with(density) { motion.markTravel.roundToPx() }
    val height = STACKS_LETTER_HEIGHT_DP.dp
    AnimatedContent(
        targetState = letter,
        transitionSpec = { stacksLetterSwap(initialState, targetState, motion, travel) },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = -LETTER_END_DP.dp, y = -height)
            .height(height)
            .graphicsLayer {
                alpha = LETTER_ALPHA
                if (!motion.reduced) {
                    scroll.position.value
                    translationX = metrics.px(stacksLetterDrift(scroll.velocity))
                }
            },
        label = "stacksLetter",
    ) { shown -> StacksOutlineLetter(shown, height) }
}

@Composable
private fun StacksOutlineLetter(letter: String, height: Dp) {
    val density = LocalDensity.current
    val size = STACKS_LETTER_FONT_SP.sp
    val lineHeight = with(density) { height.toSp() }
    val stroke = with(density) { LETTER_STROKE_DP.dp.toPx() }
    JarnText(
        text = letter,
        style = JarnTheme.baseType.display.copy(
            fontSize = size,
            lineHeight = lineHeight,
            drawStyle = Stroke(width = stroke),
            shadow = Shadow.None,
        ),
        color = JarnTheme.colors.line,
        maxLines = 1,
    )
}

/** The old letter leaves along the way the list moved and the new one arrives from the other side. */
private fun stacksLetterSwap(from: String, to: String, motion: JarnMotion, travel: Int): ContentTransform {
    val direction = if (to > from) 1 else -1
    val arrive = motion.markArrive
    val delay = motion.markArriveDelayMillis
    val enter = fadeIn(arrive.spec(delay)) + slideInVertically(arrive.spec(delay)) { travel * direction }
    val exit = fadeOut(motion.markLeave.spec()) + slideOutVertically(motion.markLeave.spec()) { -travel * direction }
    return ContentTransform(enter, exit, sizeTransform = SizeTransform(clip = false))
}
