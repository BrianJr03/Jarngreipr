package jr.brian.jarnfe.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.themes.JarnThemeCopyScript
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import jr.brian.jarnfe.utilities.UtilityLayer
import jr.brian.jarnfe.utilities.UtilityTitle

private val LineNumberWidth = 24.dp

/** Lines kept above the highlighted one, so it never sits at the very top edge. */
private const val LEAD_LINES = 3

/** The stage half of Copy ES-DE themes: the whole script, read-only, following the deck's focus. */
@Composable
internal fun JarnThemeCopyScriptStage(modifier: Modifier = Modifier) {
    val script by rememberBundledScript()
    val lines = remember(script) { script?.let(JarnThemeCopyScript::lines).orEmpty() }
    val focused = JarnThemeCopyScriptView.focusedLine
    val list = rememberLazyListState()
    LaunchedEffect(focused) {
        focused?.let { list.animateScrollToItem((it - 1 - LEAD_LINES).coerceAtLeast(0)) }
    }
    UtilityLayer(
        onBack = { JarnThemeCopyScriptView.close() },
        bindings = { on(JarnAction.Search, R.string.jarnfe_esde_script_save) { JarnThemeCopyScriptView.save() } },
    ) {
        StageScriptBody(lines, focused, list, modifier)
    }
}

@Composable
private fun StageScriptBody(lines: List<String>, focused: Int?, list: LazyListState, modifier: Modifier) {
    Column(
        modifier = modifier.padding(horizontal = JarnTheme.space.stageMargin, vertical = JarnTheme.space.focusEdge),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
    ) {
        UtilityTitle(stringResource(R.string.jarnfe_esde_script_title))
        LazyColumn(state = list, userScrollEnabled = false, modifier = Modifier.fillMaxWidth()) {
            items(lines.withIndex().toList(), key = { it.index }) { (index, code) ->
                StageScriptLine(index + 1, code, highlighted = index + 1 == focused)
            }
        }
    }
}

@Composable
private fun StageScriptLine(number: Int, code: String, highlighted: Boolean) {
    val shape = JarnTheme.radius.smShape
    val backing = if (highlighted) Modifier.background(JarnTheme.colors.raised, shape) else Modifier
    Row(
        modifier = Modifier.fillMaxWidth().then(backing).padding(horizontal = JarnTheme.space.sm, vertical = JarnTheme.space.xs),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
        verticalAlignment = Alignment.Top,
    ) {
        JarnScriptLineNumber(number, highlighted)
        JarnScriptCode(code, highlighted)
    }
}

@Composable
internal fun JarnScriptLineNumber(number: Int, highlighted: Boolean = false) {
    JarnText(
        text = number.toString(),
        style = JarnTheme.type.caption.copy(fontFamily = FontFamily.Monospace),
        color = if (highlighted) JarnTheme.colors.accent else JarnTheme.colors.textLow,
        modifier = Modifier.width(LineNumberWidth),
    )
}

@Composable
internal fun JarnScriptCode(code: String, highlighted: Boolean = true) {
    JarnText(
        text = code,
        style = JarnTheme.type.body.copy(fontFamily = FontFamily.Monospace),
        color = if (highlighted) JarnTheme.colors.textHigh else JarnTheme.colors.textMid,
    )
}
