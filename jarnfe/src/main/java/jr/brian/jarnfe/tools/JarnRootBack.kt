package jr.brian.jarnfe.tools

/** Where a back button shortcut lands in Jarn. Classic-only tools have no Jarn screen. */
internal sealed interface JarnShortcutTarget {
    data object Picker : JarnShortcutTarget
    data object Settings : JarnShortcutTarget
    data object Search : JarnShortcutTarget
    data object RecentApps : JarnShortcutTarget
    data object Monitor : JarnShortcutTarget
    data object Volume : JarnShortcutTarget
    data class App(val packageName: String) : JarnShortcutTarget
    data object ClassicOnly : JarnShortcutTarget
}

internal fun JarnBackShortcut.jarnTarget(appPackage: String?): JarnShortcutTarget = when (this) {
    JarnBackShortcut.NONE -> JarnShortcutTarget.Picker
    JarnBackShortcut.SETTINGS -> JarnShortcutTarget.Settings
    JarnBackShortcut.APP_SEARCH, JarnBackShortcut.ROM_SEARCH -> JarnShortcutTarget.Search
    JarnBackShortcut.RECENT_APPS -> JarnShortcutTarget.RecentApps
    JarnBackShortcut.MONITOR -> JarnShortcutTarget.Monitor
    JarnBackShortcut.VOLUME_CONTROLS -> JarnShortcutTarget.Volume
    JarnBackShortcut.APP -> appPackage?.let(JarnShortcutTarget::App) ?: JarnShortcutTarget.Picker
    JarnBackShortcut.QUICK_DELETE,
    JarnBackShortcut.CONTROL_PAD,
    JarnBackShortcut.CUSTOM_THEME,
    JarnBackShortcut.POWERED_OFF,
    -> JarnShortcutTarget.ClassicOnly
}

/** What Back does once Jarn has nothing left to close. */
internal sealed interface JarnRootBack {
    data object Nothing : JarnRootBack
    data object YieldToGame : JarnRootBack
    data class Run(val target: JarnShortcutTarget) : JarnRootBack
    data class Choose(val first: JarnBackChoice, val second: JarnBackChoice) : JarnRootBack
}

/** One slot offered when both are set, as in Classic. */
internal data class JarnBackChoice(val shortcut: JarnBackShortcut, val appPackage: String?) {
    val target: JarnShortcutTarget get() = shortcut.jarnTarget(appPackage)
}

/**
 * Beside a running game, Back hands the controller to it. Otherwise the shared shortcut runs, and
 * with none set the picker opens once, so later presses stay silent.
 */
internal fun jarnRootBack(
    shortcuts: JarnBackShortcuts,
    besideGame: Boolean,
    pickerOffered: Boolean,
): JarnRootBack {
    if (besideGame) return JarnRootBack.YieldToGame
    val first = if (shortcuts.enabled) shortcuts.primary.jarnTarget(shortcuts.primaryApp) else JarnShortcutTarget.Picker
    if (first == JarnShortcutTarget.Picker) {
        return if (pickerOffered) JarnRootBack.Nothing else JarnRootBack.Run(JarnShortcutTarget.Picker)
    }
    val second = JarnBackChoice(shortcuts.secondary, shortcuts.secondaryApp)
    if (second.target == JarnShortcutTarget.Picker) return JarnRootBack.Run(first)
    return JarnRootBack.Choose(JarnBackChoice(shortcuts.primary, shortcuts.primaryApp), second)
}
