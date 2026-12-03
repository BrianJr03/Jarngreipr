package jr.brian.jarnfe.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeView
import jr.brian.core.ui.components.JarnChoiceCard
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnLookStore
import jr.brian.core.ui.theme.LocalJarnScreenActive
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themes.JarnImportedThemes
import jr.brian.jarnfe.themes.JarnThemeChoice
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.JarnThemeOption
import jr.brian.jarnfe.themes.ThemePreviewEffect
import jr.brian.jarnfe.themes.JarnThemeRegistry
import jr.brian.jarnfe.themes.applyThemeChoice
import jr.brian.jarnfe.themes.grouped
import jr.brian.jarnfe.themes.jarnThemeOptions
import jr.brian.jarnfe.themes.neighborAfterDelete
import jr.brian.jarnfe.themes.nextOverride
import jr.brian.jarnfe.themes.rememberSavedThemeChoice

private val ThemeCardHeight = 224.dp
private const val THEME_BLURB_LINES = 3
private const val ESDE_NAME_LINES = 2

/**
 * Look > Layout: the layout cards (imports from ES-DE grouped under the rest), the Layout companion
 * switch, a row per view that can override the layout, then Continue Playing. Both screens follow the focused card until it loses focus.
 */
@Composable
internal fun JarnThemeSection(store: JarnLookStore, onOpenCopyScript: () -> Unit) {
    val saved = rememberSavedThemeChoice()
    val installed = JarnThemeRegistry.installed
    val groups = remember(saved, installed) { jarnThemeOptions(saved, installed).grouped() }
    val options = groups.ordered
    var focusedKey by remember { mutableStateOf<String?>(null) }
    var optionsFor by remember { mutableStateOf<JarnThemeEntry?>(null) }
    val focused = options.firstOrNull { it.key == focusedKey }
    val cardFocus = remember { JarnThemeCardFocus() }
    val deleteState = rememberJarnThemeDeleteState(store)
    LiveThemePreview(focused?.choice)
    JarnThemeCardOptionsInput(focused?.entry) { optionsFor = it }
    JarnThemeCardOptions(
        entry = optionsFor,
        onDismiss = { optionsFor = null },
        onDelete = { entry -> deleteState.ask(entry, neighborAfterDelete(options.map { it.key }, entry.id)) },
    )
    JarnThemeDeleteDialog(deleteState, cardFocus)
    SettingsGroup(R.string.jarnfe_look_theme_title) {
        JarnThemeCards(
            groups = groups,
            focus = cardFocus,
            onPick = { store.applyThemeChoice(it.choice) },
            onFocusChanged = { key, isFocused -> focusedKey = nextFocusedLook(focusedKey, key, isFocused) },
        )
        JarnLayoutCompanionSetting(store)
        ThemeView.entries.forEach { view ->
            ViewOverrideRow(view, saved.override(view)) {
                store.applyThemeChoice(saved.withOverride(view, saved.override(view).nextOverride()))
            }
        }
        JarnContinuePlayingSetting(store)
        JarnBuildLayoutRow(saved.layout)
        JarnThemeImportRows(store, saved, onOpenCopyScript)
    }
}

/** The layout cards, each reachable through [focus] by id so focus survives the list changing. */
@Composable
internal fun JarnThemeCardGrid(
    options: List<JarnThemeOption>,
    focus: JarnThemeCardFocus,
    onPick: (JarnThemeOption) -> Unit,
    onFocusChanged: (key: String, isFocused: Boolean) -> Unit,
    esde: EsdeCardLook = EsdeCardLook(),
) {
    JarnChoiceGrid(options) { option, cellModifier ->
        JarnThemeCard(
            option = option,
            esde = esde,
            onClick = { onPick(option) },
            modifier = cellModifier
                .focusRequester(focus.requester(option.key))
                .onFocusChanged { state -> onFocusChanged(option.key, state.isFocused) },
        )
    }
}

/**
 * An ES-DE import shows the theme itself and up to two lines of its name. When its group header
 * already says they all have their own colors, the card leaves that note out.
 */
@Composable
private fun JarnThemeCard(option: JarnThemeOption, esde: EsdeCardLook, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val entry = option.entry
    JarnChoiceCard(
        name = entry.displayName(),
        chosen = option.chosen,
        onClick = onClick,
        modifier = modifier,
        supporting = entry.cardBlurb(esde.headerSaysOwnColors)?.let { stringResource(it) },
        supportingLines = THEME_BLURB_LINES,
        nameLines = if (entry.fromEsde) ESDE_NAME_LINES else 1,
        height = ThemeCardHeight,
    ) {
        if (entry.fromEsde) JarnEsdeThemeThumbnail(entry, esde.arts[entry.id]) else JarnThemeSketch(entry)
    }
}

@Composable
private fun ViewOverrideRow(view: ThemeView, override: JarnBrowseView?, onClick: () -> Unit) {
    JarnValueRow(
        label = stringResource(view.overrideLabelRes),
        value = stringResource(override.overrideValueRes),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_theme_override_hint),
    )
}

@Composable
private fun LiveThemePreview(focused: JarnThemeChoice?) {
    ThemePreviewEffect(focused.takeIf { LocalJarnScreenActive.current }, ::settingsOpen)
}

@Composable
internal fun JarnThemeEntry.displayName(): String = nameRes?.let { stringResource(it) } ?: theme.spec.meta.name

/**
 * A layout with its own colors says so, since picking it turns Command Panel matching off, unless
 * it's an ES-DE card whose group header already said it ([headerSaysOwnColors]). An ES-DE card
 * keeps the line short.
 */
@StringRes
internal fun JarnThemeEntry.cardBlurb(headerSaysOwnColors: Boolean): Int? = when {
    fromEsde && ownColors && headerSaysOwnColors -> null
    fromEsde && ownColors -> R.string.jarnfe_theme_own_colors_short
    ownColors -> R.string.jarnfe_theme_own_colors_blurb
    else -> blurbRes ?: R.string.jarnfe_theme_follows_look_blurb
}

@get:StringRes
private val ThemeView.overrideLabelRes: Int
    get() = when (this) {
        ThemeView.Systems -> R.string.jarnfe_section_systems
        ThemeView.Games -> R.string.jarnfe_theme_games_override
    }

@get:StringRes
private val JarnBrowseView?.overrideValueRes: Int
    get() = when (this) {
        JarnBrowseView.Grid -> R.string.jarnfe_browse_view_grid
        JarnBrowseView.Carousel -> R.string.jarnfe_browse_view_carousel
        JarnBrowseView.SameAsLayout, null -> R.string.jarnfe_theme_same_as_layout
    }
