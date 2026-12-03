package jr.brian.home.data.config

import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.jarnfe.backup.JarnBackupArea
import jr.brian.jarnfe.backup.JarnBackupChange
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JarnFocusBorderConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `schema version covers the focus border options`() {
        assertEquals(90, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `both per layout sets round trip through a backup`() {
        val prefs = JarnDisplayPrefs()
            .withSystemFocusBorder("user-a", false)
            .withSystemFocusBorder("builtin-grid", false)
            .withGameFocusBorder("template-big-shelf", false)
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = prefs.toConfig()))
        val restored = json.decodeFromString<JarngreiprConfig>(json.encodeToString(backup))
        assertEquals(listOf("builtin-grid", "user-a"), restored.feature.jarnDisplay?.systemFocusBorderOff)
        assertEquals(listOf("template-big-shelf"), restored.feature.jarnDisplay?.gameFocusBorderOff)
        assertEquals(prefs, restored.feature.jarnDisplay?.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a pre v82 display block keeps every border on a fresh install and keeps the current sets`() {
        val config = json.decodeFromString<JarnDisplayConfig>("""{"continuePlaying":"large"}""")
        assertNull(config.systemFocusBorderOff)
        assertNull(config.gameFocusBorderOff)
        val fresh = config.applyTo(JarnDisplayPrefs())
        assertEquals(emptySet<String>(), fresh.systemFocusBorderOff)
        assertEquals(emptySet<String>(), fresh.gameFocusBorderOff)
        val current = JarnDisplayPrefs().withSystemFocusBorder("builtin-grid", false).withGameFocusBorder("builtin-grid", false)
        assertEquals(current, config.applyTo(current))
    }

    @Test
    fun `an empty set in a backup turns every border back on`() {
        val current = JarnDisplayPrefs().withSystemFocusBorder("builtin-grid", false)
        val restored = JarnDisplayConfig(systemFocusBorderOff = emptyList()).applyTo(current)
        assertEquals(emptySet<String>(), restored.systemFocusBorderOff)
    }

    @Test
    fun `a different set shows as a look change and the same set in another order does not`() {
        val now = configWith(JarnDisplayConfig(systemFocusBorderOff = listOf("a", "b")))
        val other = configWith(JarnDisplayConfig(systemFocusBorderOff = listOf("a", "b"), gameFocusBorderOff = listOf("a")))
        val reordered = configWith(JarnDisplayConfig(systemFocusBorderOff = listOf("b", "a")))
        assertEquals(JarnBackupChange.Replaces, lookOf(other, now).change)
        assertEquals(JarnBackupChange.Same, lookOf(reordered, now).change)
    }

    private fun configWith(display: JarnDisplayConfig) = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = display))

    private fun lookOf(backup: JarngreiprConfig, now: JarngreiprConfig) =
        buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
}
