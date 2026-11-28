package jr.brian.jarnfe.settings

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.keyboard.JarnTextKeyboard
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.themes.JarnOnlyNameEditor
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import jr.brian.jarnfe.themes.JarnThemeOnlyName
import jr.brian.jarnfe.themes.OnlyNameCheck
import jr.brian.jarnfe.themes.OnlyNameFinish

internal const val ONLY_ROW_TAG = "jarn-esde-only-row"

private const val CARET_BLINK_MS = 530
private val ErrorSlotHeight = 48.dp
private val SingleScreenNameSize = 28.sp

/** One more than the limit, so the too-long message can show before keys stop. */
private const val KEYBOARD_MAX_LENGTH = JarnThemeOnlyName.MAX_LENGTH + 1

/**
 * "Only this theme (optional)", a normal row: D-pad passes over it, A opens the keyboard. On
 * focus it points the stage at the copy line the name changes, and it takes focus back as the keyboard closes.
 */
@Composable
internal fun OnlyThemeRow(inline: Boolean, editor: JarnOnlyNameEditor = JarnThemeCopyScriptView.only) {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    ReturnFocusToRow(editor, requester)
    Column(verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
        JarnValueRow(
            label = stringResource(R.string.jarnfe_esde_script_only_label),
            value = editor.name.ifEmpty { stringResource(R.string.jarnfe_esde_script_only_value_empty) },
            supporting = onlyRowHint(editor.name),
            onClick = editor::open,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ONLY_ROW_TAG)
                .focusRequester(requester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) JarnThemeCopyScriptView.focusedLine = JarnThemeCopyScriptView.onlyLine
                },
        )
        if (inline && focused) OnlyLinePreview(editor.name)
    }
}

@Composable
private fun onlyRowHint(name: String): String =
    if (name.isEmpty()) {
        stringResource(R.string.jarnfe_esde_script_only_hint_empty)
    } else {
        stringResource(R.string.jarnfe_esde_script_only_hint_set, name)
    }

@Composable
private fun ReturnFocusToRow(editor: JarnOnlyNameEditor, requester: FocusRequester) {
    LaunchedEffect(Unit) {
        if (!editor.focusRowOnReturn) return@LaunchedEffect
        editor.focusRowOnReturn = false
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
}

/**
 * The bottom screen while typing. With two screens it is only the keyboard; with one, the field
 * panel and the live ONLY line sit above it.
 */
@Composable
internal fun OnlyThemeTyping(
    inline: Boolean,
    onNameChanged: () -> Unit,
    editor: JarnOnlyNameEditor = JarnThemeCopyScriptView.only,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(JarnTheme.space.lg),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
    ) {
        if (inline) {
            OnlyThemeFieldPanel(editor, nameStyle = onlyNameStyle().copy(fontSize = SingleScreenNameSize), Modifier.weight(1f))
            OnlyLinePreview(editor.shownName)
        }
        OnlyThemeKeyboard(editor, onNameChanged)
    }
}

@Composable
private fun OnlyThemeKeyboard(editor: JarnOnlyNameEditor, onNameChanged: () -> Unit) {
    JarnTextKeyboard(
        label = stringResource(R.string.jarnfe_esde_script_only_keyboard_title),
        masked = false,
        onDone = { text -> finishOnlyName(editor, text, onNameChanged) },
        onCancel = editor::cancel,
        modifier = Modifier.fillMaxWidth(),
        initialText = editor.draft.orEmpty(),
        maxLength = KEYBOARD_MAX_LENGTH,
        takesFocus = true,
        onTextChange = editor::type,
    )
}

private fun finishOnlyName(editor: JarnOnlyNameEditor, text: String, onNameChanged: () -> Unit) {
    when (editor.finish(text)) {
        OnlyNameFinish.Set -> onNameChanged()
        OnlyNameFinish.Cleared -> {
            onNameChanged()
            JarnNotices.show(R.string.jarnfe_esde_script_only_cleared)
        }
        OnlyNameFinish.Kept, OnlyNameFinish.Rejected -> Unit
    }
}

/** The label, the name so far, what's allowed and the error slot, large enough for arm's length. */
@Composable
internal fun OnlyThemeFieldPanel(
    editor: JarnOnlyNameEditor,
    nameStyle: TextStyle = onlyNameStyle(),
    modifier: Modifier = Modifier,
) {
    val colors = JarnTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        JarnText(stringResource(R.string.jarnfe_esde_script_only_keyboard_title), JarnTheme.type.heading, colors.textMid)
        TypedName(editor.draft.orEmpty(), nameStyle)
        JarnText(stringResource(R.string.jarnfe_esde_script_only_name_hint), JarnTheme.type.body, colors.textMid)
        JarnText(stringResource(R.string.jarnfe_esde_script_only_allowed), JarnTheme.type.body, colors.textLow)
        OnlyNameError(editor.problem)
    }
}

@Composable
private fun onlyNameStyle(): TextStyle = JarnTheme.type.title.copy(fontFamily = FontFamily.Monospace)

@Composable
private fun TypedName(text: String, style: TextStyle) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (text.isEmpty()) {
            JarnText(stringResource(R.string.jarnfe_esde_script_only_value_empty), style, JarnTheme.colors.textLow, maxLines = 1)
        } else {
            JarnText(text, style, JarnTheme.colors.textHigh, maxLines = 1)
        }
        BlinkingCaret(style)
    }
}

@Composable
private fun BlinkingCaret(style: TextStyle) {
    val blink by rememberInfiniteTransition(label = "caret").animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(CARET_BLINK_MS, easing = LinearEasing), RepeatMode.Reverse),
        label = "caretAlpha",
    )
    JarnText("|", style, JarnTheme.colors.accent, modifier = Modifier.alpha(blink))
}

@Composable
private fun OnlyNameError(problem: OnlyNameCheck) {
    Box(Modifier.fillMaxWidth().heightIn(min = ErrorSlotHeight), contentAlignment = Alignment.Center) {
        onlyProblemRes(problem)?.let {
            JarnText(stringResource(it), JarnTheme.type.body, JarnTheme.colors.danger, maxLines = 2)
        }
    }
}

@StringRes
internal fun onlyProblemRes(problem: OnlyNameCheck): Int? = when (problem) {
    OnlyNameCheck.Ok -> null
    OnlyNameCheck.BadCharacters -> R.string.jarnfe_esde_script_only_invalid
    OnlyNameCheck.TooLong -> R.string.jarnfe_esde_script_only_too_long
    OnlyNameCheck.NotAName -> R.string.jarnfe_esde_script_only_dots
}

/** The single copy line as it will be written, for a screen without room for the whole script. */
@Composable
private fun OnlyLinePreview(name: String) {
    val bundled by rememberBundledScript()
    val line = remember(bundled, name) { bundled?.let { JarnThemeOnlyName.copyLine(it, name) } } ?: return
    JarnScriptCode(line, accent = name)
}
