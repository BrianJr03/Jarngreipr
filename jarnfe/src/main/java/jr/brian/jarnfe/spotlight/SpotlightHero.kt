package jr.brian.jarnfe.spotlight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnKey
import jr.brian.core.ui.components.JarnKeyCap
import jr.brian.core.ui.components.JarnScrim
import jr.brian.core.ui.components.JarnScrimEdge
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.library.NowBottomShade
import jr.brian.jarnfe.library.NowPill

/** Read by adb from a uiautomator dump of the Stage display. The content description is the title. */
internal const val SPOTLIGHT_TITLE_TAG = "jarn_spotlight_title"

internal val SpotlightArtHeight = 76.dp
private const val TEXT_COLUMN_FRACTION = 0.5f
private val TextColumnMaxWidth = 420.dp
private val RuleWidth = 48.dp

/** The words every item fills in, in the hero's fixed text column. */
internal class SpotlightText(
    val title: String,
    val eyebrow: String,
    val accent: Color,
    val hint: String,
    val meta: List<String> = emptyList(),
    val showsTitle: Boolean = true,
)

@Composable
internal fun BoxScope.SpotlightShade() {
    NowBottomShade()
    JarnScrim(JarnScrimEdge.Left, Modifier.matchParentSize())
}

/** The text column, bottom left: rule, eyebrow, art, title, meta pills and the A hint. */
@Composable
internal fun BoxScope.SpotlightForeground(text: SpotlightText, art: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(JarnTheme.space.stageMargin)
            .fillMaxWidth(TEXT_COLUMN_FRACTION)
            .widthIn(max = TextColumnMaxWidth),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
    ) {
        SpotlightRule(text.accent)
        JarnText(text.eyebrow.uppercase(), JarnTheme.type.labelStrong, text.accent, maxLines = 1)
        SpotlightTitleBlock(text, art)
        SpotlightMeta(text.meta)
        SpotlightHint(text.hint)
    }
}

@Composable
private fun SpotlightRule(color: Color) {
    Box(
        Modifier
            .size(RuleWidth, JarnTheme.space.activeBarHeight)
            .background(color),
    )
}

@Composable
private fun SpotlightTitleBlock(text: SpotlightText, art: @Composable () -> Unit) {
    Column(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = text.title
            testTag = SPOTLIGHT_TITLE_TAG
        },
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
    ) {
        art()
        if (text.showsTitle) SpotlightTitle(text.title)
    }
}

@Composable
private fun SpotlightTitle(title: String) {
    JarnText(title, JarnTheme.type.title, JarnTheme.colors.textHigh, maxLines = 2)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SpotlightMeta(meta: List<String>) {
    if (meta.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
        meta.forEach { NowPill(it, strong = false) }
    }
}

@Composable
private fun SpotlightHint(label: String) {
    Row(
        modifier = Modifier.height(JarnTheme.space.hintBarHeight),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        JarnKeyCap(JarnKey.A)
        JarnText(label, JarnTheme.type.caption, JarnTheme.colors.textMid, maxLines = 1)
    }
}
