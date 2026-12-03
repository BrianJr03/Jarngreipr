package jr.brian.home.data.config

import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.jarnfe.backup.JarnBackupArea
import jr.brian.jarnfe.backup.JarnBackupChange
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnIdleMotionConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `schema version covers the idle motion setting and later`() {
        assertEquals(92, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `idle motion is on by default and off round trips`() {
        assertTrue(JarnDisplayPrefs().idleMotion)
        val prefs = JarnDisplayPrefs(idleMotion = false)
        val config = json.decodeFromString<JarnDisplayConfig>(json.encodeToString(prefs.toConfig()))
        assertEquals(false, config.idleMotion)
        assertEquals(prefs, config.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a pre v88 display block keeps the current value, on for a fresh install`() {
        val config = json.decodeFromString<JarnDisplayConfig>("""{"videoFit":"crop"}""")
        assertNull(config.idleMotion)
        assertTrue(config.applyTo(JarnDisplayPrefs()).idleMotion)
        assertEquals(false, config.applyTo(JarnDisplayPrefs(idleMotion = false)).idleMotion)
    }

    @Test
    fun `a different choice shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(idleMotion = true)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(idleMotion = false)))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }

    @Test
    fun `the same choice shows no look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(idleMotion = false)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(idleMotion = false)))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Same, look.change)
    }
}
