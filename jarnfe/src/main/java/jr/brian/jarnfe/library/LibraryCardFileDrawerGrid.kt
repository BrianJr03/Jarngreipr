package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.JarnFocusStyle
import jr.brian.core.ui.focus.jarnFocusGlideHost
import jr.brian.core.ui.focus.jarnFocusGlideItem
import jr.brian.core.ui.focus.jarnInteractive
import jr.brian.core.ui.focus.rememberJarnFocusGlide
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val CardFileCellHeight = 50.dp
private val CardFileCellGap = 5.dp
private val CardFileCellLetterSize = 22.sp
private val CardFileCellLetterLine = 22.sp
private val CardFileCellCountSize = 10.sp
private val CardFileCellCountLine = 12.sp
private val CardFileMetaBarHeight = 3.dp
private const val CARD_FILE_EMPTY_ALPHA = 0.35f

/**
 * The Drawer's focus: one requester per letter cell, Play and Favourite, and the cell that last
 * had focus ([cursor]), which the D-pad moves from.
 */
internal class CardFileDrawerFocus {
    val play = FocusRequester()
    val favorite = FocusRequester()
    private val cells = List(CardFileRailLetters.size) { FocusRequester() }
    var cursor by mutableIntStateOf(-1)

    /** The letter cell the grid last had focus on, for the game the card showed then; Play or Favourite clears it. */
    var spot: CardFileDrawerSpot? = null

    fun cell(index: Int): FocusRequester = cells[index]

    /** Where Play and Favourite enter the grid: the current letter, where the pill is. */
    fun entry(view: CardFileDrawerView): FocusRequester =
        cardFileDrawerEntry(view.letter, { view.letters.has(CardFileRailLetters[it]) })?.let(::cell) ?: FocusRequester.Default
}

/**
 * The drawer's A to Z: six letters to a row, each with its game count, letters with none dimmed
 * and skipped by the D-pad. The accent pill slides to the drum's letter, and a separate focus ring
 * glides to where the controller is. A or a tap spins the drum to that letter, and focus stays.
 * Under it, how many games the current letter holds and which card the drum is on.
 */
@Composable
internal fun CardFileDrawerGrid(
    view: CardFileDrawerView,
    focus: CardFileDrawerFocus,
    hint: CardFileDrawerHint,
    gameId: String?,
    modifier: Modifier = Modifier,
) {
    val present = { at: Int -> view.letters.has(CardFileRailLetters[at]) }
    val rows = (CardFileRailLetters.size + CARD_FILE_DRAWER_COLUMNS - 1) / CARD_FILE_DRAWER_COLUMNS
    val glide = rememberJarnFocusGlide(JarnTheme.radius.smShape)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(JarnTheme.space.md)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(CardFileCellHeight * rows + CardFileCellGap * (rows - 1))
                .jarnFocusGlideHost(glide)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || focus.cursor < 0) return@onPreviewKeyEvent false
                    val key = event.key.drawerKey() ?: return@onPreviewKeyEvent false
                    when (val move = cardFileDrawerMove(focus.cursor, key, present)) {
                        is CardFileDrawerMove.Letter -> focus.cell(move.index).requestFocus()
                        CardFileDrawerMove.ToPlay -> focus.play.requestFocus()
                        CardFileDrawerMove.Stay -> Unit
                    }
                    true
                },
        ) {
            val cellWidth = (maxWidth - CardFileCellGap * (CARD_FILE_DRAWER_COLUMNS - 1)) / CARD_FILE_DRAWER_COLUMNS
            CardFileDrawerPill(cardFileRailIndex(view.letter), cellWidth)
            CardFileRailLetters.forEachIndexed { index, letter ->
                CardFileDrawerCell(
                    letter = letter,
                    count = view.letters.counts[letter] ?: 0,
                    current = letter == view.letter,
                    modifier = Modifier
                        .offset(
                            x = (cellWidth + CardFileCellGap) * (index % CARD_FILE_DRAWER_COLUMNS),
                            y = (CardFileCellHeight + CardFileCellGap) * (index / CARD_FILE_DRAWER_COLUMNS),
                        )
                        .size(cellWidth, CardFileCellHeight)
                        .focusRequester(focus.cell(index))
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                focus.cursor = index
                                focus.spot = gameId?.let { CardFileDrawerSpot(index, it) }
                            }
                        }
                        .cardFileDrawerHint(hint, R.string.jarnfe_card_file_hint_jump)
                        .jarnFocusGlideItem(glide),
                )
            }
        }
        CardFileDrawerMeta(view)
    }
}

private fun Key.drawerKey(): CardFileDrawerKey? = when (this) {
    Key.DirectionUp -> CardFileDrawerKey.Up
    Key.DirectionDown -> CardFileDrawerKey.Down
    Key.DirectionLeft -> CardFileDrawerKey.Left
    Key.DirectionRight -> CardFileDrawerKey.Right
    else -> null
}

/** The accent pill behind the drum's letter, gliding from cell to cell as the drum's letter changes. */
@Composable
private fun CardFileDrawerPill(index: Int, cellWidth: Dp) {
    val density = LocalDensity.current
    val target = with(density) {
        Pair(
            ((cellWidth + CardFileCellGap) * (index % CARD_FILE_DRAWER_COLUMNS)).toPx(),
            ((CardFileCellHeight + CardFileCellGap) * (index / CARD_FILE_DRAWER_COLUMNS)).toPx(),
        )
    }
    val x = remember { Animatable(target.first) }
    val y = remember { Animatable(target.second) }
    val motion = JarnTheme.motion
    LaunchedEffect(target) {
        if (motion.reduced) {
            x.snapTo(target.first)
            y.snapTo(target.second)
        } else {
            coroutineScope {
                launch { x.animateTo(target.first, motion.glide(SHELF_SETTLED_FRACTION)) }
                launch { y.animateTo(target.second, motion.glide(SHELF_SETTLED_FRACTION)) }
            }
        }
    }
    Box(
        Modifier
            .size(cellWidth, CardFileCellHeight)
            .graphicsLayer {
                translationX = x.value
                translationY = y.value
            }
            .background(JarnTheme.colors.accent, JarnTheme.radius.smShape),
    )
}

/** One letter: the letter and its count, on the pill's accent when [current]; a letter with no games is dimmed and can't take focus. */
@Composable
private fun CardFileDrawerCell(letter: String, count: Int, current: Boolean, modifier: Modifier) {
    val colors = JarnTheme.colors
    val source = remember { MutableInteractionSource() }
    val present = count > 0
    val description = pluralStringResource(R.plurals.jarnfe_card_file_letter_count, count, count, letter)
    Box(
        modifier = modifier
            .focusProperties { canFocus = present }
            .then(if (current) Modifier else Modifier.background(colors.surface, JarnTheme.radius.smShape))
            .jarnInteractive(JarnTheme.radius.smShape, source, enabled = present, focusStyle = JarnFocusStyle.Glide) {
                CardFileDrawerLink.jumpTo(letter)
            }
            .semantics { contentDescription = description }
            .graphicsLayer { alpha = if (present) 1f else CARD_FILE_EMPTY_ALPHA },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            JarnText(
                text = letter,
                style = JarnTheme.type.heading.copy(fontSize = CardFileCellLetterSize, lineHeight = CardFileCellLetterLine, fontWeight = FontWeight.SemiBold),
                color = when {
                    current -> colors.onAccent
                    present -> colors.textHigh
                    else -> colors.line
                },
                maxLines = 1,
            )
            JarnText(
                text = if (present) count.toString() else stringResource(R.string.jarnfe_card_file_drawer_no_count),
                style = JarnTheme.type.caption.copy(fontSize = CardFileCellCountSize, lineHeight = CardFileCellCountLine),
                color = if (current) colors.onAccent else colors.textLow,
                maxLines = 1,
            )
        }
    }
}

/** "N under X · Card X of N" and a bar that fills to the drum's place. */
@Composable
private fun CardFileDrawerMeta(view: CardFileDrawerView) {
    val colors = JarnTheme.colors
    val under = view.letters.counts[view.letter] ?: 0
    JarnText(
        text = pluralStringResource(R.plurals.jarnfe_card_file_drawer_meta, under, under, view.letter, view.index + 1, view.count),
        style = JarnTheme.type.label,
        color = colors.textMid,
        maxLines = 1,
    )
    Box(
        Modifier
            .padding(top = JarnTheme.space.xs)
            .fillMaxWidth()
            .height(CardFileMetaBarHeight)
            .background(colors.line, JarnTheme.radius.smShape),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = cardFileProgress(view.index.toFloat(), view.count)
                }
                .background(colors.accent, JarnTheme.radius.smShape),
        )
    }
}
