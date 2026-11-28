package jr.brian.jarnfe.themes

import jr.brian.frontend.look.JarnBrowseView

/** One layout card. Picking it keeps the per-view overrides, which have their own rows. */
internal data class JarnThemeOption(val entry: JarnThemeEntry, val choice: JarnThemeChoice, val chosen: Boolean) {
    val key: String get() = entry.id
}

internal fun jarnThemeOptions(
    saved: JarnThemeChoice,
    installed: List<JarnThemeEntry> = JarnThemeRegistry.installed,
): List<JarnThemeOption> = installed.map { entry ->
    JarnThemeOption(entry, saved.copy(layout = entry), chosen = entry == saved.layout)
}

/**
 * The layout cards split for Look > Layout: [main] stays in the grid, and [esde] (imports from
 * ES-DE folders) sits in its own group under it. [ordered] is how they read on screen.
 */
internal data class JarnThemeGroups(val main: List<JarnThemeOption>, val esde: List<JarnThemeOption>) {
    val ordered: List<JarnThemeOption> get() = main + esde
    val activeFromEsde: Boolean get() = esde.any { it.chosen }
}

internal fun List<JarnThemeOption>.grouped(): JarnThemeGroups {
    val (esde, main) = partition { it.entry.kind == JarnThemeKind.Imported && it.entry.fromEsde }
    return JarnThemeGroups(main, esde)
}

/** The override row's choices, in the order A steps through them. Null is the same as the layout. */
internal val JarnViewOverrides: List<JarnBrowseView?> = listOf(null, JarnBrowseView.Grid, JarnBrowseView.Carousel)

internal fun JarnBrowseView?.nextOverride(): JarnBrowseView? =
    JarnViewOverrides[(JarnViewOverrides.indexOf(this) + 1) % JarnViewOverrides.size]
