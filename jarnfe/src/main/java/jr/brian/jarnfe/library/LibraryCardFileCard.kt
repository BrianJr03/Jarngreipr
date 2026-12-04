package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themekit.ThemeRatingStars

private const val CARD_FILE_RULE_PITCH = 22f
private const val CARD_FILE_RULE_OFFSET = 8f
private const val CARD_FILE_RULE_ALPHA = 0.45f
private val CardFileRingOutset = 5.dp
private val CardFileRingWidth = 3.dp
private val CardFileRingGap = 2.dp
private val CardFileStripTitleTop = 2.dp
private const val CARD_FILE_BLURB_LINES = 2
private val CardFileStarHeight = 12.dp

/** Titles on the strips behind, the front card's title, and the tab letters (Talanah's sizing). */
private val CardFileStripTitleSize = 18.sp
private val CardFileStripTitleLine = 20.sp
private val CardFileFrontTitleSize = 20.sp
private val CardFileFrontTitleLine = 22.sp
private val CardFileTabLetterSize = 16.sp
private val CardFileTabLetterLine = 18.sp

/** The tab on the first card of a letter: its [letter], and [on] while that letter holds focus. */
internal data class CardFileTab(val letter: String, val on: Boolean)

/** A card's size in dp, and the body under its header. */
@Immutable
internal data class CardFileCardSize(val width: Dp, val height: Dp) {
    val bodyHeight: Dp get() = height - CARD_FILE_HEADER.dp - 1.dp
}

/**
 * One card in the file: a title header, a ruled body holding [body], and a letter [tab] above its
 * top edge when it starts a letter. The [front] card's title is larger and centred in its header,
 * with [trailing] (such as a system's game count) at the header's far end; a card behind keeps only
 * its title, in the strip that shows, clear of the tabs on the card in front.
 * [dim] and [ring] are read while drawing, so the drum turning never recomposes a card, and the
 * card itself sits in its own layer under them, so redrawing the shade and ring each frame of a
 * turn replays it instead of drawing its text, art and rules again.
 */
@Composable
internal fun LibraryCardFileCard(
    title: String,
    front: Boolean,
    tab: CardFileTab?,
    size: CardFileCardSize,
    dim: () -> Float,
    ring: () -> Float,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    body: @Composable BoxScope.() -> Unit,
) {
    val colors = JarnTheme.colors
    val shape = JarnTheme.radius.mdShape
    Box(
        modifier
            .size(size.width, size.height)
            .cardFileShade(colors.bg, dim)
            .cardFileRing(colors.focus, colors.focusGap, JarnTheme.radius.md + CardFileRingOutset, ring)
            .graphicsLayer()
            .background(colors.raised, shape)
            .border(1.dp, colors.line, shape),
    ) {
        tab?.let { CardFileLetterTab(it, size.width) }
        CardFileTitleHeader(title, front, size.width, trailing)
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = CARD_FILE_HEADER.dp + 1.dp)
                .cardFileRules(colors.line.copy(alpha = CARD_FILE_RULE_ALPHA)),
            content = body,
        )
    }
}

@Composable
private fun CardFileTitleHeader(title: String, front: Boolean, cardWidth: Dp, trailing: String?) {
    val line = JarnTheme.colors.line
    Box(
        Modifier
            .fillMaxWidth()
            .height(CARD_FILE_HEADER.dp)
            .drawBehind {
                drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            }
            .padding(horizontal = CARD_FILE_INSET.dp),
        contentAlignment = if (front) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (front) {
            CardFileFrontTitle(title, trailing)
        } else {
            JarnText(
                text = title,
                style = cardFileTitleStyle(CardFileStripTitleSize, CardFileStripTitleLine),
                color = JarnTheme.colors.textHigh,
                maxLines = 1,
                modifier = Modifier
                    .padding(top = CardFileStripTitleTop)
                    .widthIn(max = cardFileStripTitleWidth(cardWidth.value).dp),
            )
        }
    }
}

/** The front card's title, cut short before it ever reaches the [trailing] text at the header's far end. */
@Composable
private fun CardFileFrontTitle(title: String, trailing: String?) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
    ) {
        JarnText(
            text = title,
            style = cardFileTitleStyle(CardFileFrontTitleSize, CardFileFrontTitleLine),
            color = JarnTheme.colors.textHigh,
            maxLines = 1,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
        trailing?.let {
            JarnText(it, JarnTheme.type.labelStrong, JarnTheme.colors.textMid, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
    }
}

/** The theme's condensed heading face at a fixed size, so a title always fits its header or strip. */
@Composable
private fun cardFileTitleStyle(size: TextUnit, line: TextUnit): TextStyle =
    JarnTheme.type.heading.copy(fontSize = size, lineHeight = line, fontWeight = FontWeight.SemiBold)

@Composable
private fun CardFileLetterTab(tab: CardFileTab, cardWidth: Dp) {
    val colors = JarnTheme.colors
    val corner = JarnTheme.radius.sm
    Box(
        Modifier
            .offset(x = cardFileTabX(tab.letter, cardWidth.value).dp, y = -CARD_FILE_TAB_HEIGHT.dp)
            .size(cardFileTabWidth(cardWidth.value).dp, CARD_FILE_TAB_HEIGHT.dp)
            .background(if (tab.on) colors.accent else colors.raised, RoundedCornerShape(topStart = corner, topEnd = corner)),
        contentAlignment = Alignment.Center,
    ) {
        JarnText(
            text = tab.letter,
            style = JarnTheme.type.labelStrong.copy(
                fontSize = CardFileTabLetterSize,
                lineHeight = CardFileTabLetterLine,
                fontWeight = FontWeight.Bold,
            ),
            color = if (tab.on) colors.onAccent else colors.textMid,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The design's body for a card: [art] on the left, and beside it [chips] (such as year and genre
 * or a game count), a short [blurb] and a [fact] line led by a [rating] (0 to 1) in stars when
 * there is one. A [narrow] card drops the blurb, keeping
 * the rest legible. The art slot follows [artAspect] (width over height, see [cardFileArtSlot]):
 * tall art fits in the cover slot, wide art gets a wide slot and the text moves right.
 */
@Composable
internal fun BoxScope.LibraryCardFileDetails(
    size: CardFileCardSize,
    narrow: Boolean,
    chips: List<String>,
    blurb: String?,
    fact: String?,
    artAspect: Float? = null,
    rating: Float? = null,
    art: @Composable BoxScope.() -> Unit,
) {
    val colors = JarnTheme.colors
    val slot = cardFileArtSlot(artAspect, size.width.value, size.bodyHeight.value)
    Box(
        Modifier
            .offset(x = CARD_FILE_INSET.dp, y = CARD_FILE_BODY_PAD.dp)
            .size(slot.width.dp, slot.height.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.cardFileArtShape(artAspect, slot).clip(JarnTheme.radius.smShape), content = art)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = slot.textLeft.dp, end = CARD_FILE_INSET.dp, top = CARD_FILE_BODY_PAD.dp),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
    ) {
        if (chips.isNotEmpty()) CardFileChips(chips)
        blurb?.takeUnless { narrow }?.let {
            JarnText(it, JarnTheme.type.label, colors.textMid, maxLines = CARD_FILE_BLURB_LINES)
        }
        if (rating != null || fact != null) CardFileFactLine(rating, fact)
    }
}

@Composable
private fun CardFileFactLine(rating: Float?, fact: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm), verticalAlignment = Alignment.CenterVertically) {
        rating?.let { Box(Modifier.height(CardFileStarHeight)) { ThemeRatingStars(it, JarnTheme.colors.accent) } }
        fact?.let { JarnText(it, JarnTheme.type.caption, JarnTheme.colors.textLow, maxLines = 1) }
    }
}

@Composable
private fun CardFileChips(chips: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
        chips.forEach { chip ->
            JarnText(
                text = chip,
                style = JarnTheme.type.captionStrong,
                color = JarnTheme.colors.textMid,
                maxLines = 1,
                modifier = Modifier
                    .background(JarnTheme.colors.surface, JarnTheme.radius.smShape)
                    .padding(horizontal = JarnTheme.space.sm, vertical = JarnTheme.space.xs / 2),
            )
        }
    }
}

/** The art's box in its slot: [aspect] fitted whole inside it, or the whole slot. */
private fun Modifier.cardFileArtShape(aspect: Float?, slot: CardFileArtSlot): Modifier {
    val shape = aspect?.takeIf { it > 0f } ?: return fillMaxSize()
    if (slot.height <= 0f) return fillMaxSize()
    return aspectRatio(shape, matchHeightConstraintsFirst = shape < slot.width / slot.height)
}

/** Shades the card and its tab toward [bg] by [dim], over everything the card draws. */
private fun Modifier.cardFileShade(bg: Color, dim: () -> Float): Modifier = drawWithContent {
    drawContent()
    val amount = dim()
    if (amount <= 0f) return@drawWithContent
    val rise = CARD_FILE_TAB_HEIGHT.dp.toPx()
    drawRect(bg.copy(alpha = amount.coerceIn(0f, 1f)), Offset(0f, -rise), Size(size.width, size.height + rise))
}

/** The focus ring: a [focus] band with a [gap] line inside it, standing off the card's edge. */
private fun Modifier.cardFileRing(focus: Color, gap: Color, radius: Dp, ring: () -> Float): Modifier = drawWithContent {
    drawContent()
    val amount = ring().coerceIn(0f, 1f)
    if (amount <= 0f) return@drawWithContent
    val outset = CardFileRingOutset.toPx()
    val width = CardFileRingWidth.toPx()
    val gapWidth = CardFileRingGap.toPx()
    val corner = radius.toPx()
    val outer = outset - width / 2
    drawRoundRect(
        color = focus.copy(alpha = amount),
        topLeft = Offset(-outer, -outer),
        size = Size(size.width + outer * 2, size.height + outer * 2),
        cornerRadius = CornerRadius(corner - width / 2),
        style = Stroke(width),
    )
    val inner = outset - width - gapWidth / 2
    drawRoundRect(
        color = gap.copy(alpha = amount),
        topLeft = Offset(-inner, -inner),
        size = Size(size.width + inner * 2, size.height + inner * 2),
        cornerRadius = CornerRadius(corner - width - gapWidth / 2),
        style = Stroke(gapWidth),
    )
}

/** Index-card rules across the body. */
private fun Modifier.cardFileRules(rule: Color): Modifier = drawBehind {
    val pitch = CARD_FILE_RULE_PITCH.dp.toPx()
    var y = CARD_FILE_RULE_OFFSET.dp.toPx() + pitch - 1f
    while (y < size.height) {
        drawLine(rule, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        y += pitch
    }
}
