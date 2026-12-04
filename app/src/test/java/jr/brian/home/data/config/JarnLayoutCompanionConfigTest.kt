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

class JarnLayoutCompanionConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `schema version covers the layout companion setting`() {
        assertEquals(92, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `layout companion is off by default and on round trips`() {
        assertFalse(JarnDisplayPrefs().layoutCompanion)
        val prefs = JarnDisplayPrefs(layoutCompanion = true)
        val config = json.decodeFromString<JarnDisplayConfig>(json.encodeToString(prefs.toConfig()))
        assertEquals(true, config.layoutCompanion)
        assertEquals(prefs, config.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a pre v89 display block keeps the current value, off for a fresh install`() {
        val config = json.decodeFromString<JarnDisplayConfig>("""{"idleMotion":false}""")
        assertNull(config.layoutCompanion)
        assertFalse(config.applyTo(JarnDisplayPrefs()).layoutCompanion)
        assertTrue(config.applyTo(JarnDisplayPrefs(layoutCompanion = true)).layoutCompanion)
    }

    @Test
    fun `a different choice shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(layoutCompanion = false)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(layoutCompanion = true)))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }
}
