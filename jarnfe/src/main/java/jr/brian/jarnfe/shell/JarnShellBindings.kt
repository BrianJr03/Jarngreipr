package jr.brian.jarnfe.shell

import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnBindings
import jr.brian.jarnfe.input.JarnBindingsBuilder
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.JarnShoulderPair
import jr.brian.jarnfe.input.jarnBindings
import jr.brian.jarnfe.input.tabBindings
import jr.brian.jarnfe.launch.JarnGameActions
import jr.brian.jarnfe.library.JarnLibraryStore
import jr.brian.jarnfe.library.LibraryConfirm
import jr.brian.jarnfe.library.LibrarySelection
import jr.brian.jarnfe.library.collectionAppBinding
import jr.brian.jarnfe.library.manageCollectionBinding
import jr.brian.jarnfe.library.manageSystemsCollectionBinding
import jr.brian.jarnfe.library.optionsOrHideUi
import jr.brian.jarnfe.search.JarnSearch
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.JarnSessionStore
import jr.brian.jarnfe.session.JarnTabOrders
import jr.brian.jarnfe.session.StageRoute
import jr.brian.jarnfe.spotlight.SpotlightBoard
import jr.brian.jarnfe.spotlight.optionsOrSpotlightView
import jr.brian.jarnfe.systems.JarnSystems

/**
 * Back is bound here without a label so every press goes through the session's one-layer rule.
 * At the root it runs [onBackAtRoot], and a press with nothing to do there stays silent, with no
 * haptic. Screens add the visible hint only when Back can do something.
 *
 * Shell tab switching lives here too, so a press is resolved to the top or bottom screen when it
 * lands, whichever role is there and whichever screen has the controller.
 */
internal fun jarnGlobalBindings(
    session: JarnSessionStore,
    onSearch: (() -> Unit)? = null,
    onSwap: (() -> Unit)? = null,
    onMuteJingles: (() -> Unit)? = null,
    onMuteMusic: (() -> Unit)? = null,
    onScreenTab: ((JarnShoulderPair, Int) -> Unit)? = null,
    deckMissing: Boolean = false,
    onBackAtRoot: (() -> Unit)? = null,
    backAtRootActs: () -> Boolean = { onBackAtRoot != null },
): JarnBindings = jarnBindings {
    val switchLabel = if (deckMissing) R.string.jarnfe_hint_restore_bottom else R.string.jarnfe_hint_switch_screen
    on(JarnAction.SwitchScreen, switchLabel) {
        session.update { switchActiveScreen() }
    }
    on(JarnAction.Back, acts = { session.state.canGoBack || backAtRootActs() }) {
        if (session.state.canGoBack) session.update { back() } else onBackAtRoot?.invoke()
    }
    onSearch?.let { on(JarnAction.Search, R.string.jarnfe_hint_search, onPress = it) }
    onSwap?.let { on(JarnAction.Swap, onPress = it) }
    onMuteJingles?.let { on(JarnAction.MuteJingles, onPress = it) }
    onMuteMusic?.let { on(JarnAction.MuteMusic, onPress = it) }
    onScreenTab?.let { step ->
        JarnShoulderPair.entries.forEach { pair -> tabBindings(listOf(pair)) { step(pair, it) } }
    }
}

internal fun JarnBindingsBuilder.stageBindings(
    state: JarnSessionState,
    session: JarnSessionStore,
    library: JarnLibraryStore,
) {
    if (state.stageRoute == StageRoute.Settings && state.settingsOnDeck) {
        on(JarnAction.Confirm, R.string.jarnfe_settings_hint_edit) {
            session.update { activate(JarnScreen.Deck) }
        }
    } else if (library.bannerHasFocus(state)) {
        hint(JarnAction.Confirm, R.string.jarnfe_hint_resume)
    } else {
        val playsHere = library.canPlay && library.playGuard == null
        confirmHint(library.state.confirmFor(state.stageRoute, state.librarySection, playsHere))
    }
    backHint(state, session)
    gameActionsBinding(state, session, library)
    manageSystemBinding(state, session, library)
    manageCollectionBinding(state, library)
    manageSystemsCollectionBinding(state, library)
    collectionAppBinding(state, library)
    if (state.stageRoute != StageRoute.Settings) {
        on(JarnAction.Menu, R.string.jarnfe_route_settings) {
            session.update { openSettings() }
        }
    }
}

private fun JarnBindingsBuilder.gameActionsBinding(
    state: JarnSessionState,
    session: JarnSessionStore,
    library: JarnLibraryStore,
) {
    val selection = library.nowSelection(state.stageRoute, state.librarySection)
    gameOptionsBinding(selection, hasActions = JarnGameActions.controller != null) {
        if (state.stageRoute == StageRoute.Search) JarnSearch.showActions()
        JarnGameActions.focusActions()
        session.update { openDeckNow() }
    }
}

/** Select on any game, in a system, a collection or a tab: a tap opens Options, a hold hides the UI. */
internal fun JarnBindingsBuilder.gameOptionsBinding(
    selection: LibrarySelection,
    hasActions: Boolean,
    onOptions: () -> Unit,
) {
    if (selection !is LibrarySelection.Game || !hasActions) return
    optionsOrHideUi(R.string.jarnfe_hint_context, onOptions)
}

private fun JarnLibraryStore.bannerHasFocus(state: JarnSessionState) =
    heroFocused && canPlay && state.stageRoute == StageRoute.Library

private fun JarnBindingsBuilder.manageSystemBinding(
    state: JarnSessionState,
    session: JarnSessionStore,
    library: JarnLibraryStore,
) {
    if (library.bannerHasFocus(state)) return
    val selection = library.state.selection(state.stageRoute, state.librarySection)
    if (selection !is LibrarySelection.System || JarnSystems.manager == null) return
    on(JarnAction.Context, R.string.jarnfe_systems_manage_one) {
        JarnSystems.openAt(selection.system.id)
        session.update { openSystems() }
    }
}

private fun JarnBindingsBuilder.confirmHint(confirm: LibraryConfirm) {
    when (confirm) {
        LibraryConfirm.Open -> hint(JarnAction.Confirm, R.string.jarnfe_hint_open)
        LibraryConfirm.Play -> hint(JarnAction.Confirm, R.string.jarnfe_hint_play)
        LibraryConfirm.Generic -> hint(JarnAction.Confirm, R.string.jarnfe_hint_confirm)
        LibraryConfirm.None -> Unit
    }
}

internal fun JarnBindingsBuilder.deckBindings(state: JarnSessionState, session: JarnSessionStore) {
    backHint(state, session)
    if (SpotlightBoard.showing) optionsOrSpotlightView(label = null) {} else optionsOrHideUi(label = null) {}
    if (state.stageRoute == StageRoute.Settings && state.settingsOnDeck) {
        hint(JarnAction.Confirm, R.string.jarnfe_hint_confirm)
    }
}

/** The single screen Deck panel, where both shoulder pairs step its tabs. */
internal fun JarnBindingsBuilder.deckPanelBindings(session: JarnSessionStore) {
    on(JarnAction.Back, R.string.jarnfe_hint_back) { session.update { back() } }
    on(JarnAction.SwitchScreen, R.string.jarnfe_hint_switch_screen) {
        session.update { switchActiveScreen() }
    }
    tabBindings(JarnShoulderPair.entries) { delta -> session.update { stepDeckTab(delta, JarnTabOrders.deck) } }
}

private fun JarnBindingsBuilder.backHint(state: JarnSessionState, session: JarnSessionStore) {
    if (state.canGoBack) {
        on(JarnAction.Back, R.string.jarnfe_hint_back) { session.update { back() } }
    }
}
