package jr.brian.home.data.config

import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.frontend.look.JarnSpotlightPreview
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
        assertEquals(91, JarngreiprConfig.CONFIG_VERSION)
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

    @Test
    fun `game previews default to video and art only round trips through export and import`() {
        assertEquals(JarnSpotlightPreview.Video, JarnDisplayPrefs().spotlightPreview)
        val prefs = JarnDisplayPrefs(spotlightPreview = JarnSpotlightPreview.Art)
        val exported = json.encodeToString(JarngreiprConfig(feature = FeatureConfig(jarnDisplay = prefs.toConfig())))
        val imported = json.decodeFromString<JarngreiprConfig>(exported)
        assertEquals("art", imported.feature?.jarnDisplay?.spotlightPreview)
        assertEquals(prefs, imported.feature?.jarnDisplay?.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a pre v86 or unknown game preview choice keeps the current one`() {
        val old = json.decodeFromString<JarnDisplayConfig>("""{"spotlightVisible":true}""")
        assertNull(old.spotlightPreview)
        val current = JarnDisplayPrefs(spotlightPreview = JarnSpotlightPreview.Art)
        assertEquals(JarnSpotlightPreview.Art, old.applyTo(current).spotlightPreview)
        val unknown = JarnDisplayConfig(spotlightPreview = "hologram")
        assertEquals(JarnSpotlightPreview.Art, unknown.applyTo(current).spotlightPreview)
    }

    @Test
    fun `a different game preview choice shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(spotlightPreview = "video")))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(spotlightPreview = "art")))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }

    @Test
    fun `details show by default and the art view round trips through export and import`() {
        assertFalse(JarnDisplayPrefs().spotlightArtView)
        val prefs = JarnDisplayPrefs(spotlightArtView = true)
        val exported = json.encodeToString(JarngreiprConfig(feature = FeatureConfig(jarnDisplay = prefs.toConfig())))
        val imported = json.decodeFromString<JarngreiprConfig>(exported)
        assertEquals(true, imported.feature?.jarnDisplay?.spotlightArtView)
        assertEquals(prefs, imported.feature?.jarnDisplay?.applyTo(JarnDisplayPrefs()))
    }

    @Test
    fun `a pre v87 display block keeps the current view`() {
        val old = json.decodeFromString<JarnDisplayConfig>("""{"spotlightPreview":"art"}""")
        assertNull(old.spotlightArtView)
        assertTrue(old.applyTo(JarnDisplayPrefs(spotlightArtView = true)).spotlightArtView)
        assertFalse(old.applyTo(JarnDisplayPrefs()).spotlightArtView)
    }

    @Test
    fun `a different view shows as a look change`() {
        val now = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(spotlightArtView = false)))
        val backup = JarngreiprConfig(feature = FeatureConfig(jarnDisplay = JarnDisplayConfig(spotlightArtView = true)))
        val look = buildBackupPreview(backup, now).items.first { it.area == JarnBackupArea.Look }
        assertEquals(JarnBackupChange.Replaces, look.change)
    }
}
