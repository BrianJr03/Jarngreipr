package jr.brian.jarnfe.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.JarnRevealLazyItems
import jr.brian.core.ui.focus.jarnFocus
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.session.JarnSession
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.themes.JarnScriptLine
import jr.brian.jarnfe.themes.JarnScriptSaver
import jr.brian.jarnfe.themes.JarnThemeCopyScript
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import jr.brian.jarnfe.themes.ScriptSaveResult
import jr.brian.jarnfe.themes.jarnScriptLines
import jr.brian.jarnfe.tools.ToolsInitialFocus
import jr.brian.jarnfe.utilities.UtilityLayer
import jr.brian.jarnfe.utilities.UtilityNote
import jr.brian.jarnfe.utilities.UtilityTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SafetyItems = listOf(
    R.string.jarnfe_esde_script_safety_root,
    R.string.jarnfe_esde_script_safety_reads,
    R.string.jarnfe_esde_script_safety_writes,
    R.string.jarnfe_esde_script_safety_no_delete,
    R.string.jarnfe_esde_script_safety_offline,
    R.string.jarnfe_esde_script_safety_space,
    R.string.jarnfe_esde_script_safety_thor_warning,
    R.string.jarnfe_esde_script_safety_updates,
    R.string.jarnfe_esde_script_safety_existing,
)

private const val STEPS_KEY = "steps"

/**
 * Copy ES-DE themes: the safety block, then the bundled script a line at a time, each with its
 * explanation. With two screens the stage shows the whole script and follows the focused line;
 * with one, each line opens its explanation while focused. B goes back to Import from ES-DE.
 */
@Composable
internal fun JarnThemeCopyScriptPanel(onClose: () -> Unit) {
    val script by rememberBundledScript()
    val explanations = stringArrayResource(R.array.jarnfe_esde_script_lines).toList()
    val lines = remember(script, explanations) { script?.let { jarnScriptLines(it, explanations) }.orEmpty() }
    var saved by remember { mutableStateOf<ScriptSaveResult.Saved?>(null) }
    val save = rememberScriptSave(script) { saved = it }
    val close = {
        JarnThemeCopyScriptView.returnToImport = true
        onClose()
    }
    CopyScriptViewOpen(save, close)
    UtilityLayer(
        onBack = close,
        bindings = {
            hint(JarnAction.Confirm, R.string.jarnfe_hint_confirm)
            on(JarnAction.Search, R.string.jarnfe_esde_script_save) { save() }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(JarnTheme.space.lg),
            verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
        ) {
            UtilityTitle(stringResource(R.string.jarnfe_esde_script_title))
            CopyScriptList(lines, saved, Modifier.weight(1f).fillMaxWidth())
            SaveScriptRow(enabled = script != null, onSave = save)
        }
    }
}

@Composable
internal fun rememberBundledScript(): State<String?> {
    val context = LocalContext.current
    return produceState<String?>(null, context) {
        value = withContext(Dispatchers.IO) { runCatching { JarnThemeCopyScript.read(context) }.getOrNull() }
    }
}

@Composable
private fun rememberScriptSave(script: String?, onSaved: (ScriptSaveResult.Saved) -> Unit): () -> Unit {
    val context = LocalContext.current
    val saver = remember(context) { JarnScriptSaver(context.contentResolver) }
    val scope = rememberCoroutineScope()
    return {
        if (script != null) {
            scope.launch {
                when (val result = saver.save(script)) {
                    is ScriptSaveResult.Saved -> {
                        onSaved(result)
                        if (result.replaced) {
                            JarnNotices.show(R.string.jarnfe_esde_script_already_saved)
                        } else {
                            JarnNotices.show(R.string.jarnfe_esde_script_saved, result.fileName)
                        }
                    }
                    ScriptSaveResult.Failed -> JarnNotices.show(R.string.jarnfe_esde_script_save_failed)
                }
            }
        }
    }
}

@Composable
private fun CopyScriptViewOpen(save: () -> Unit, close: () -> Unit) {
    SideEffect {
        JarnThemeCopyScriptView.save = save
        JarnThemeCopyScriptView.close = close
    }
    DisposableEffect(Unit) {
        JarnThemeCopyScriptView.open = true
        onDispose {
            JarnThemeCopyScriptView.open = false
            JarnThemeCopyScriptView.focusedLine = null
            JarnThemeCopyScriptView.save = {}
            JarnThemeCopyScriptView.close = {}
        }
    }
}

@Composable
private fun CopyScriptList(lines: List<JarnScriptLine>, saved: ScriptSaveResult.Saved?, modifier: Modifier) {
    val first = remember { FocusRequester() }
    val stepsFocus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val inline = !JarnSession.state.settingsOnDeck
    ToolsInitialFocus(first)
    FocusStepsAfterSave(saved, list, stepsFocus)
    JarnRevealLazyItems(list) {
        LazyColumn(
            state = list,
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
        ) {
            item(key = "safety") { SafetyBlock(Modifier.focusRequester(first)) }
            if (lines.isEmpty()) item(key = "loading") { UtilityNote(stringResource(R.string.jarnfe_utilities_loading)) }
            items(lines, key = { it.number }) { line -> ScriptLineRow(line, inline) }
            if (saved != null) item(key = STEPS_KEY) { RunSteps(saved.fileName, Modifier.focusRequester(stepsFocus)) }
        }
    }
}

@Composable
private fun FocusStepsAfterSave(saved: ScriptSaveResult.Saved?, list: LazyListState, stepsFocus: FocusRequester) {
    LaunchedEffect(saved) {
        if (saved == null) return@LaunchedEffect
        withFrameNanos { }
        val index = list.layoutInfo.totalItemsCount - 1
        if (index >= 0) list.animateScrollToItem(index)
        withFrameNanos { }
        runCatching { stepsFocus.requestFocus() }
    }
}

@Composable
private fun SafetyBlock(modifier: Modifier = Modifier) {
    ScriptFocusCard(modifier) {
        CardBody(stringResource(R.string.jarnfe_esde_script_intro))
        CardHeading(stringResource(R.string.jarnfe_esde_script_safety_title))
        SafetyItems.forEach { CardBody(stringResource(it)) }
    }
}

@Composable
private fun ScriptLineRow(line: JarnScriptLine, inline: Boolean) {
    var focused by remember { mutableStateOf(false) }
    ScriptFocusCard(
        onFocusChange = { isFocused ->
            focused = isFocused
            if (isFocused) JarnThemeCopyScriptView.focusedLine = line.number
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
            JarnScriptLineNumber(line.number)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
                if (inline) JarnScriptCode(line.code)
                if (!inline || focused) CardBody(line.explanation)
            }
        }
    }
}

@Composable
private fun RunSteps(fileName: String, modifier: Modifier = Modifier) {
    ScriptFocusCard(modifier) {
        CardHeading(stringResource(R.string.jarnfe_esde_script_steps_title))
        RunStep(1, R.string.jarnfe_esde_script_step_1)
        RunStep(2, R.string.jarnfe_esde_script_step_2, fileName)
        RunStep(3, R.string.jarnfe_esde_script_step_3)
        RunStep(4, R.string.jarnfe_esde_script_step_4)
    }
}

@Composable
private fun RunStep(number: Int, @StringRes textRes: Int, arg: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
        JarnScriptLineNumber(number)
        CardBody(if (arg == null) stringResource(textRes) else stringResource(textRes, arg))
    }
}

@Composable
private fun SaveScriptRow(enabled: Boolean, onSave: () -> Unit) {
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_esde_script_save),
        onClick = onSave,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_esde_script_save_hint),
        enabled = enabled,
    )
}

/** A read-only block the D-pad stops on; it brightens while focused. */
@Composable
private fun ScriptFocusCard(
    modifier: Modifier = Modifier,
    onFocusChange: (Boolean) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = JarnTheme.radius.smShape
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { onFocusChange(it.isFocused) }
            .jarnFocus(shape, source)
            .focusable(interactionSource = source)
            .background(if (focused) JarnTheme.colors.raised else JarnTheme.colors.surface, shape)
            .padding(JarnTheme.space.sm),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
        content = content,
    )
}

@Composable
private fun CardHeading(text: String) {
    JarnText(text, JarnTheme.type.labelStrong, JarnTheme.colors.textHigh)
}

@Composable
private fun CardBody(text: String) {
    JarnText(text, JarnTheme.type.body, JarnTheme.colors.textMid)
}
