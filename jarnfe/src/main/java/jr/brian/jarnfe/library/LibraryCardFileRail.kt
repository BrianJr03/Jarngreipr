package jr.brian.jarnfe.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R

private const val CARD_FILE_RAIL_TEXT_FILL = 0.72f
private const val CARD_FILE_PILL_GROWTH = 1.17f
private const val CARD_FILE_RAIL_MISSING_ALPHA = 0.35f
/** The side panel's type (Talanah's sizing): the outlined letter, its count line, and the card's place. */
private val CardFileBigLetterSize = 96.sp
private val CardFileBigLetterLine = 96.sp
private val CardFileBigStroke = 2.dp
private val CardFileCountSize = 14.sp
private val CardFileCountLine = 18.sp
private val CardFilePositionSize = 12.sp
private val CardFilePositionLine = 16.sp
private val CardFileBarHeight = 3.dp
private val CardFileHeaderGap = 16.dp
private val CardFileRailTravel = 16.dp

/**
 * The A to Z strip: every letter of [CardFileRailLetters], the ones [letters] has no games under
 * dimmed, and a pill that slides to [focusedLetter].
 */
@Composable
internal fun LibraryCardFileRail(letters: CardFileLetters, focusedLetter: String, modifier: Modifier = Modifier) {
    val target = cardFileRailIndex(focusedLetter).toFloat()
    val pill = remember { Animatable(target) }
    val motion = JarnTheme.motion
    LaunchedEffect(target) { if (motion.reduced) pill.snapTo(target) else pill.animateTo(target, motion.glide(SHELF_SETTLED_FRACTION)) }
    BoxWithConstraints(modifier) {
        val row = maxHeight / CardFileRailLetters.size
        val density = LocalDensity.current
        val rowPx = with(density) { row.toPx() }
        val style = JarnTheme.type.captionStrong.let { base ->
            val fit = with(density) { (rowPx * CARD_FILE_RAIL_TEXT_FILL).toSp() }
            if (fit < base.fontSize) base.copy(fontSize = fit, lineHeight = fit) else base
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(row * CARD_FILE_PILL_GROWTH)
                .graphicsLayer { translationY = pill.value * rowPx - rowPx * (CARD_FILE_PILL_GROWTH - 1f) / 2f }
                .background(JarnTheme.colors.accent, JarnTheme.radius.smShape),
        )
        Column(Modifier.fillMaxSize()) {
            CardFileRailLetters.forEach { letter ->
                CardFileRailLetter(letter, on = letter == focusedLetter, present = letters.has(letter), row = row, style = style)
            }
        }
    }
}

/** Slides the rail out to the right and fades it while it isn't [shown], and back in when it is. */
@Composable
internal fun Modifier.cardFileRailAway(shown: Boolean): Modifier {
    val motion = JarnTheme.motion
    val away by animateFloatAsState(if (shown) 0f else 1f, if (shown) motion.panel.spec() else motion.markLeave.spec(), label = "cardFileRail")
    val travel = with(LocalDensity.current) { CardFileRailTravel.toPx() }
    return graphicsLayer {
        alpha = 1f - away
        translationX = travel * away
    }
}

@Composable
private fun CardFileRailLetter(letter: String, on: Boolean, present: Boolean, row: Dp, style: TextStyle) {
    val colors = JarnTheme.colors
    val color = when {
        on -> colors.onAccent
        present -> colors.textMid
        else -> colors.textLow.copy(alpha = CARD_FILE_RAIL_MISSING_ALPHA)
    }
    Box(Modifier.fillMaxWidth().height(row), contentAlignment = Alignment.Center) {
        JarnText(letter, style, color, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/**
 * The panel beside the drum: a [header] about the card the drum settles on ([settled]), or else the
 * focused letter large and outlined with how many games sit under it, then which card of [count]
 * it is, with a bar that fills as the drum turns. Text follows [settled], so a turn changes it once
 * per card, and [position] is only read while drawing the bar.
 */
@Composable
internal fun LibraryCardFileSide(
    letter: String?,
    letterCount: Int,
    count: Int,
    settled: () -> Int,
    position: () -> Float,
    modifier: Modifier = Modifier,
    header: (@Composable ColumnScope.(index: Int) -> Unit)? = null,
) {
    val colors = JarnTheme.colors
    val index by remember { derivedStateOf { settled() } }
    Column(modifier) {
        header?.let {
            it(index)
            Spacer(Modifier.height(CardFileHeaderGap))
        }
        letter?.takeIf { header == null }?.let {
            CardFileBigLetter(it)
            JarnText(
                text = pluralStringResource(R.plurals.jarnfe_card_file_letter_count, letterCount, letterCount, it),
                style = JarnTheme.type.label.copy(fontSize = CardFileCountSize, lineHeight = CardFileCountLine),
                color = colors.textMid,
                maxLines = 1,
                modifier = Modifier.padding(top = JarnTheme.space.md),
            )
        }
        CardFilePosition(index + 1, count, position, top = if (header == null) JarnTheme.space.xl else 0.dp)
    }
}

@Composable
private fun CardFileBigLetter(letter: String) {
    val density = LocalDensity.current
    val style = JarnTheme.type.display.copy(
        fontSize = CardFileBigLetterSize,
        lineHeight = CardFileBigLetterLine,
        drawStyle = Stroke(width = with(density) { CardFileBigStroke.toPx() }),
    )
    val motion = JarnTheme.motion
    AnimatedContent(
        targetState = letter,
        transitionSpec = {
            val forward = cardFileRailIndex(targetState) >= cardFileRailIndex(initialState)
            val travel = with(density) { motion.markTravel.roundToPx() }
            (fadeIn(motion.small.spec()) + slideInVertically(motion.small.spec()) { if (forward) travel else -travel }) togetherWith
                (fadeOut(motion.small.spec()) + slideOutVertically(motion.small.spec()) { if (forward) -travel else travel })
        },
        label = "cardFileLetter",
    ) { shown ->
        JarnText(shown, style, JarnTheme.colors.accent, maxLines = 1)
    }
}

@Composable
private fun CardFilePosition(shown: Int, count: Int, position: () -> Float, top: Dp) {
    val colors = JarnTheme.colors
    JarnText(
        text = stringResource(R.string.jarnfe_card_file_position, shown, count),
        style = JarnTheme.type.caption.copy(fontSize = CardFilePositionSize, lineHeight = CardFilePositionLine),
        color = colors.textLow,
        maxLines = 1,
        modifier = Modifier.padding(top = top),
    )
    Box(
        Modifier
            .padding(top = JarnTheme.space.sm)
            .fillMaxWidth()
            .height(CardFileBarHeight)
            .background(colors.line, JarnTheme.radius.smShape),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = cardFileProgress(position(), count)
                }
                .background(colors.accent, JarnTheme.radius.smShape),
        )
    }
}
