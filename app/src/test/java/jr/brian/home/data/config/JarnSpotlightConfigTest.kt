package jr.brian.home.data.config

import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.jarnfe.backup.JarnBackupArea
import jr.brian.jarnfe.backup.JarnBackupChange
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnSpotlightConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `schema version covers the Spotlight setting`() {
        assertEquals(85, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `Spotlight is on by default and off round trips through export and import`() {
        assertTrue(JarnDisplayPrefs().spotlightVisible)
        val prefs = JarnDisplayPrefs(spotlightVisible = false)
        val exported = json.encodeToString(JarngreiprConfig(feature = FeatureConfig(jarnDisplay = prefs.toConfig())))
        val imported = json.decodeFromString<JarngreiprConfig>(exported)
        assertEquals(false, imported.feature?.jarnDisplay?.spotlightVisible)
        assertEquals(prefs, imported.feature?.jarnDisplay?.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a pre v85 display block keeps the current choice`() {
        val config = json.decodeFromString<JarnDisplayConfig>("""{"stickMute":true}""")
        assertNull(config.spotlightVisible)
        assertTrue(config.applyTo(JarnDisplayPrefs()).spotlightVisible)
        assertFalse(config.applyTo(JarnDisplayPrefs(spotlightVisible = false)).spotlightVisible)
    }

    @Test
    fun `a different choice shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(spotlightVisible = true)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(spotlightVisible = false)))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }
}
