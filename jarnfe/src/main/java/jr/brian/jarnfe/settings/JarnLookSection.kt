package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnLookCard
import jr.brian.core.ui.components.JarnText
import androidx.compose.ui.res.stringResource
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.themes.activeTheme
import jr.brian.jarnfe.themes.rememberSavedThemeChoice
import jr.brian.core.ui.theme.JarnLook
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.core.ui.theme.LocalJarnScreenActive
import jr.brian.jarnfe.R
import jr.brian.jarnfe.look.JarnLookPreview
import jr.brian.jarnfe.look.commandpanel.rememberCommandPanelFontOffer
import jr.brian.jarnfe.look.jarnLookStoreOrNull

private val TwoColumnMaxWidth = 480.dp
private const val COMPACT_COLUMNS = 2
private const val WIDE_COLUMNS = 4

@Composable
internal fun JarnLookSection(onOpenCopyScript: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { context.jarnLookStoreOrNull() } ?: return
    val savedId by store.lookIdState.collectAsState()
    val savedLook = JarnLooks.fromId(savedId)
    val matchCard = rememberJarnMatchCard(store, savedLook)
    val fontOffer by rememberCommandPanelFontOffer()
    val fontRow = rememberJarnFontMatchRow(store, fontOffer.availability)
    JarnThemeSection(store, onOpenCopyScript)
    val layoutOwnsColors = rememberSavedThemeChoice().activeTheme().ownColors != null
    SettingsGroup(R.string.jarnfe_look_colors_title) {
        if (layoutOwnsColors) OwnColorsNote()
        JarnLookPicker(
            chosen = savedLook.takeUnless { matchCard.state.isMatching },
            onChoose = {
                store.setLookId(it.id)
                if (layoutOwnsColors) JarnNotices.show(R.string.jarnfe_look_saved_for_later)
            },
        )
        JarnMatchCommandPanelCard(matchCard, store::setMatchCommandPanel)
        JarnMatchCommandPanelFontsRow(fontRow, store::setMatchCommandPanelFonts)
        JarnMatchCommandPanelSwatches(matchCard)
    }
}

/**
 * A layout with its own colors draws them over any Look, so the Look cards say so instead of
 * seeming to do nothing. The picked Look is saved and shows with layouts that follow the Look.
 */
@Composable
private fun OwnColorsNote() {
    JarnText(stringResource(R.string.jarnfe_look_own_colors_note), JarnTheme.type.body, JarnTheme.colors.textMid)
}

@Composable
internal fun JarnLookPicker(chosen: JarnLook?, onChoose: (JarnLook) -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { context.jarnLookStoreOrNull() }
    var focusedId by remember { mutableStateOf<String?>(null) }
    LiveLookPreview(focusedId)
    JarnChoiceGrid(JarnLooks.All) { look, cellModifier ->
        JarnLookCard(
            look = look,
            chosen = look == chosen,
            onClick = {
                store?.setMatchCommandPanel(false)
                onChoose(look)
            },
            modifier = cellModifier.onFocusChanged { state ->
                focusedId = nextFocusedLook(focusedId, look.id, state.isFocused)
            },
        )
    }
}

/** Cards in rows of four, or two on a narrow screen. A short last row keeps the same card width. */
@Composable
internal fun <T> JarnChoiceGrid(items: List<T>, card: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < TwoColumnMaxWidth) COMPACT_COLUMNS else WIDE_COLUMNS
        Column(verticalArrangement = Arrangement.spacedBy(JarnTheme.space.md)) {
            items.chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
                ) {
                    row.forEach { item -> card(item, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Both screens follow the focused card, and fall back to the saved look once it loses focus. */
@Composable
private fun LiveLookPreview(focusedId: String?) {
    LiveFocusPreview(focusedId) { JarnLookPreview.lookId = it }
}

/**
 * Shows [focused] on both screens through [show] while this screen has control, and clears it
 * once focus leaves or the picker closes. Shared by the look and layout pickers.
 */
@Composable
internal fun <T> LiveFocusPreview(focused: T?, show: (T?) -> Unit) {
    val preview = focused.takeIf { LocalJarnScreenActive.current }
    DisposableEffect(preview) {
        show(preview)
        onDispose { show(null) }
    }
}

internal fun nextFocusedLook(current: String?, lookId: String, isFocused: Boolean): String? = when {
    isFocused -> lookId
    current == lookId -> null
    else -> current
}
