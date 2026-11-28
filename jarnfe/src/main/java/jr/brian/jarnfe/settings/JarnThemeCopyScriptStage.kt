package jr.brian.jarnfe.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnBindingsBuilder
import jr.brian.jarnfe.themes.JarnOnlyNameEditor
import jr.brian.jarnfe.themes.JarnThemeCopyScript
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import jr.brian.jarnfe.themes.JarnThemeOnlyName
import jr.brian.jarnfe.utilities.UtilityLayer
import jr.brian.jarnfe.utilities.UtilityTitle

private val LineNumberWidth = 24.dp

/** Lines kept above the highlighted one, so it never sits at the very top edge. */
private const val LEAD_LINES = 3

private const val FIELD_SHARE = 0.4f
private const val SCRIPT_SHARE = 0.6f
private const val SOFT_HIGHLIGHT_ALPHA = 0.45f

/** How each script line is drawn on the stage: the focused one strongly, related ones softly. */
private enum class LineMark { None, Soft, Strong }

/**
 * The stage half of Copy ES-DE themes: the whole script, read-only, following the deck's focus.
 * While the deck's keyboard is up it also shows the name being typed, above the live script.
 */
@Composable
internal fun JarnThemeCopyScriptStage(modifier: Modifier = Modifier) {
    val only = JarnThemeCopyScriptView.only
    val bundled by rememberBundledScript()
    val shownName = only.shownName
    val script = remember(bundled, shownName) { bundled?.let { JarnThemeOnlyName.fill(it, shownName) } }
    val marks = rememberLineMarks(script, only)
    val list = rememberLazyListState()
    val target = marks.entries.firstOrNull { it.value == LineMark.Strong }?.key
    LaunchedEffect(target) {
        target?.let { list.animateScrollToItem((it - 1 - LEAD_LINES).coerceAtLeast(0)) }
    }
    UtilityLayer(
        onBack = { if (only.editing) only.cancel() else JarnThemeCopyScriptView.close() },
        bindings = { stageScriptBindings(only.editing) },
    ) {
        val lines = script?.let(JarnThemeCopyScript::lines).orEmpty()
        if (only.editing) {
            StageTyping(only, lines, marks, list, modifier)
        } else {
            StageScriptBody(lines, marks, list, modifier, JarnTheme.type.body)
        }
    }
}

private fun JarnBindingsBuilder.stageScriptBindings(editing: Boolean) {
    if (!editing) on(JarnAction.Search, R.string.jarnfe_esde_script_save) { JarnThemeCopyScriptView.save() }
}

@Composable
private fun rememberLineMarks(script: String?, only: JarnOnlyNameEditor): Map<Int, LineMark> {
    val focused = JarnThemeCopyScriptView.focusedLine
    val editing = only.editing
    return remember(script, focused, editing) {
        if (script == null) return@remember emptyMap()
        val onlyLine = JarnThemeOnlyName.lineNumber(script)
        if (editing) {
            JarnThemeOnlyName.linesUsingName(script).associateWith { LineMark.Soft } +
                listOfNotNull(onlyLine).associateWith { LineMark.Strong }
        } else {
            listOfNotNull(focused).associateWith { LineMark.Strong }
        }
    }
}

@Composable
private fun StageTyping(
    only: JarnOnlyNameEditor,
    lines: List<String>,
    marks: Map<Int, LineMark>,
    list: LazyListState,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize()) {
        OnlyThemeFieldPanel(only, modifier = Modifier.weight(FIELD_SHARE).padding(horizontal = JarnTheme.space.stageMargin))
        StageScriptBody(lines, marks, list, Modifier.weight(SCRIPT_SHARE), JarnTheme.type.label)
    }
}

@Composable
private fun StageScriptBody(
    lines: List<String>,
    marks: Map<Int, LineMark>,
    list: LazyListState,
    modifier: Modifier,
    codeStyle: TextStyle,
) {
    Column(
        modifier = modifier.padding(horizontal = JarnTheme.space.stageMargin, vertical = JarnTheme.space.focusEdge),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
    ) {
        UtilityTitle(stringResource(R.string.jarnfe_esde_script_title))
        LazyColumn(state = list, userScrollEnabled = false, modifier = Modifier.fillMaxWidth()) {
            items(lines.withIndex().toList(), key = { it.index }) { (index, code) ->
                StageScriptLine(index + 1, code, marks[index + 1] ?: LineMark.None, codeStyle)
            }
        }
    }
}

@Composable
private fun StageScriptLine(number: Int, code: String, mark: LineMark, codeStyle: TextStyle) {
    val shape = JarnTheme.radius.smShape
    val raised = JarnTheme.colors.raised
    val backing = when (mark) {
        LineMark.Strong -> Modifier.background(raised, shape)
        LineMark.Soft -> Modifier.background(raised.copy(alpha = SOFT_HIGHLIGHT_ALPHA), shape)
        LineMark.None -> Modifier
    }
    val highlighted = mark == LineMark.Strong
    Row(
        modifier = Modifier.fillMaxWidth().then(backing).padding(horizontal = JarnTheme.space.sm, vertical = JarnTheme.space.xs),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
        verticalAlignment = Alignment.Top,
    ) {
        JarnScriptLineNumber(number, highlighted)
        JarnScriptCode(code, highlighted, accentQuoted = JarnThemeOnlyName.isOnlyLine(code), style = codeStyle)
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

/** A script line in monospace. [accentQuoted] draws the quoted value in the accent colour. */
@Composable
internal fun JarnScriptCode(
    code: String,
    highlighted: Boolean = true,
    accentQuoted: Boolean = false,
    style: TextStyle = JarnTheme.type.body,
) {
    val color = if (highlighted) JarnTheme.colors.textHigh else JarnTheme.colors.textMid
    val mono = style.copy(fontFamily = FontFamily.Monospace)
    if (accentQuoted) {
        BasicText(text = accentQuotedValue(code, JarnTheme.colors.accent), style = mono.copy(color = color))
    } else {
        JarnText(text = code, style = mono, color = color)
    }
}

private fun accentQuotedValue(code: String, accent: Color): AnnotatedString {
    val open = code.indexOf('"')
    val close = code.lastIndexOf('"')
    if (open < 0 || close <= open) return AnnotatedString(code)
    return buildAnnotatedString {
        append(code.substring(0, open + 1))
        withStyle(SpanStyle(color = accent)) { append(code.substring(open + 1, close)) }
        append(code.substring(close))
    }
}
