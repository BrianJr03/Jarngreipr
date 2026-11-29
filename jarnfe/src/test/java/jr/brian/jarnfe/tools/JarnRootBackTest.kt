package jr.brian.jarnfe.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class JarnRootBackTest {
    private fun set(
        primary: JarnBackShortcut,
        primaryApp: String? = null,
        secondary: JarnBackShortcut = JarnBackShortcut.NONE,
        secondaryApp: String? = null,
        enabled: Boolean = true,
    ) = JarnBackShortcuts(enabled, primary, primaryApp, secondary, secondaryApp)

    @Test
    fun `each shortcut lands on its jarn screen`() {
        val expected = mapOf(
            JarnBackShortcut.NONE to JarnShortcutTarget.Picker,
            JarnBackShortcut.SETTINGS to JarnShortcutTarget.Settings,
            JarnBackShortcut.APP_SEARCH to JarnShortcutTarget.Search,
            JarnBackShortcut.ROM_SEARCH to JarnShortcutTarget.Search,
            JarnBackShortcut.RECENT_APPS to JarnShortcutTarget.RecentApps,
            JarnBackShortcut.MONITOR to JarnShortcutTarget.Monitor,
            JarnBackShortcut.VOLUME_CONTROLS to JarnShortcutTarget.Volume,
            JarnBackShortcut.APP to JarnShortcutTarget.App("pkg"),
            JarnBackShortcut.QUICK_DELETE to JarnShortcutTarget.ClassicOnly,
            JarnBackShortcut.CONTROL_PAD to JarnShortcutTarget.ClassicOnly,
            JarnBackShortcut.CUSTOM_THEME to JarnShortcutTarget.ClassicOnly,
            JarnBackShortcut.POWERED_OFF to JarnShortcutTarget.ClassicOnly,
        )
        assertEquals(JarnBackShortcut.entries.toSet(), expected.keys)
        expected.forEach { (shortcut, target) -> assertEquals(target, shortcut.jarnTarget("pkg")) }
    }

    @Test
    fun `an app shortcut with no app counts as unset`() {
        assertEquals(JarnShortcutTarget.Picker, JarnBackShortcut.APP.jarnTarget(null))
    }

    @Test
    fun `a set shortcut runs`() {
        assertEquals(
            JarnRootBack.Run(JarnShortcutTarget.Settings),
            jarnRootBack(set(JarnBackShortcut.SETTINGS), besideGame = false, pickerOffered = true),
        )
    }

    @Test
    fun `with no shortcut the picker opens once then back stays quiet`() {
        val unset = listOf(set(JarnBackShortcut.NONE), set(JarnBackShortcut.SETTINGS, enabled = false))
        unset.forEach { shortcuts ->
            assertEquals(
                JarnRootBack.Run(JarnShortcutTarget.Picker),
                jarnRootBack(shortcuts, besideGame = false, pickerOffered = false),
            )
            assertEquals(JarnRootBack.Nothing, jarnRootBack(shortcuts, besideGame = false, pickerOffered = true))
        }
    }

    @Test
    fun `two set slots ask which one`() {
        val shortcuts = set(JarnBackShortcut.APP, "pkg", JarnBackShortcut.MONITOR)
        assertEquals(
            JarnRootBack.Choose(
                JarnBackChoice(JarnBackShortcut.APP, "pkg"),
                JarnBackChoice(JarnBackShortcut.MONITOR, null),
            ),
            jarnRootBack(shortcuts, besideGame = false, pickerOffered = false),
        )
    }

    @Test
    fun `a second app slot with no app is skipped`() {
        val shortcuts = set(JarnBackShortcut.SETTINGS, secondary = JarnBackShortcut.APP)
        assertEquals(
            JarnRootBack.Run(JarnShortcutTarget.Settings),
            jarnRootBack(shortcuts, besideGame = false, pickerOffered = false),
        )
    }

    @Test
    fun `beside a game back hands the controller over`() {
        assertEquals(
            JarnRootBack.YieldToGame,
            jarnRootBack(set(JarnBackShortcut.SETTINGS), besideGame = true, pickerOffered = false),
        )
    }
}
