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

class JarnCollectionsInSystemsConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `schema version covers the collections in systems setting`() {
        assertEquals(93, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `collections in systems is off by default and on round trips`() {
        assertFalse(JarnDisplayPrefs().collectionsInSystems)
        val prefs = JarnDisplayPrefs(collectionsInSystems = true)
        val config = json.decodeFromString<JarnDisplayConfig>(json.encodeToString(prefs.toConfig()))
        assertEquals(true, config.collectionsInSystems)
        assertEquals(prefs, config.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a full backup round trip keeps the setting`() {
        val original = JarngreiprConfig(
            feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(collectionsInSystems = true)),
        )
        val decoded = json.decodeFromString<JarngreiprConfig>(json.encodeToString(original))
        assertEquals(true, decoded.feature.jarnDisplay?.collectionsInSystems)
    }

    @Test
    fun `a pre v93 display block keeps the current value, off for a fresh install`() {
        val config = json.decodeFromString<JarnDisplayConfig>("""{"layoutCompanion":true}""")
        assertNull(config.collectionsInSystems)
        assertFalse(config.applyTo(JarnDisplayPrefs()).collectionsInSystems)
        assertTrue(config.applyTo(JarnDisplayPrefs(collectionsInSystems = true)).collectionsInSystems)
    }

    @Test
    fun `a different choice shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(collectionsInSystems = false)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(collectionsInSystems = true)))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }
}
