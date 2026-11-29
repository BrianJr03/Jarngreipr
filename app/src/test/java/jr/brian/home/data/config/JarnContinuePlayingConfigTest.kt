package jr.brian.home.data.config

import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.jarnfe.backup.JarnBackupArea
import jr.brian.jarnfe.backup.JarnBackupChange
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JarnContinuePlayingConfigTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `schema version covers the Continue Playing setting`() {
        assertEquals(82, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `Continue Playing is large by default and every choice round trips through a backup`() {
        assertEquals(JarnContinuePlaying.Large, JarnDisplayPrefs().continuePlaying)
        JarnContinuePlaying.entries.forEach { choice ->
            val prefs = JarnDisplayPrefs(continuePlaying = choice)
            val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = prefs.toConfig()))
            val restored = json.decodeFromString<JarngreiprConfig>(json.encodeToString(backup))
            assertEquals(choice.id, restored.feature.jarnDisplay?.continuePlaying)
            assertEquals(prefs, restored.feature.jarnDisplay?.applyTo(JarnDisplayPrefs()))
        }
    }

    @Test
    fun `a pre v80 display block gives large on a fresh install and keeps the current choice`() {
        val config = json.decodeFromString<JarnDisplayConfig>("""{"coverGlow":"full"}""")
        assertNull(config.continuePlaying)
        assertEquals(JarnContinuePlaying.Large, config.applyTo(JarnDisplayPrefs()).continuePlaying)
        val current = JarnDisplayPrefs(continuePlaying = JarnContinuePlaying.Off)
        assertEquals(JarnContinuePlaying.Off, config.applyTo(current).continuePlaying)
    }

    @Test
    fun `an unknown id keeps the current choice`() {
        val current = JarnDisplayPrefs(continuePlaying = JarnContinuePlaying.Compact)
        assertEquals(JarnContinuePlaying.Compact, JarnDisplayConfig(continuePlaying = "huge").applyTo(current).continuePlaying)
    }

    @Test
    fun `a different choice shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(continuePlaying = "large")))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(continuePlaying = "off")))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }
}
