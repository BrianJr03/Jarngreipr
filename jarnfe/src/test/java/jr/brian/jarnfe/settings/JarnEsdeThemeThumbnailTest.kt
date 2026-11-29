package jr.brian.jarnfe.settings

import jr.brian.core.model.theme.ThemeSystemArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** #602: an ES-DE card shows one system the way the theme draws it. */
class JarnEsdeThemeThumbnailTest {
    private val dir = File("/themes/horizon")
    private fun path(name: String) = File(dir, name).canonicalPath

    @Test
    fun `a player's system with both files comes first`() {
        val art = mapOf(
            "gba" to ThemeSystemArt(logo = "gba-logo.png", background = "gba-bg.jpg"),
            "n64" to ThemeSystemArt(logo = "n64-logo.png", background = "n64-bg.jpg"),
        )
        assertEquals(EsdeThumbnailArt(path("n64-bg.jpg"), path("n64-logo.png")), esdeThumbnailArt(art, dir, listOf("snes", "n64")))
    }

    @Test
    fun `a system with both files beats a player's system with only one`() {
        val art = mapOf(
            "n64" to ThemeSystemArt(logo = "n64-logo.png"),
            "gba" to ThemeSystemArt(logo = "gba-logo.png", background = "gba-bg.jpg"),
        )
        assertEquals(EsdeThumbnailArt(path("gba-bg.jpg"), path("gba-logo.png")), esdeThumbnailArt(art, dir, listOf("n64")))
    }

    @Test
    fun `one file is still shown, and files outside the theme or none at all give nothing`() {
        val logoOnly = mapOf("n64" to ThemeSystemArt(logo = "n64-logo.png"))
        assertEquals(EsdeThumbnailArt(null, path("n64-logo.png")), esdeThumbnailArt(logoOnly, dir, emptyList()))
        assertNull(esdeThumbnailArt(mapOf("n64" to ThemeSystemArt(logo = "../../etc/x.png")), dir, emptyList()))
        assertNull(esdeThumbnailArt(emptyMap(), dir, emptyList()))
        assertNull(esdeThumbnailArt(logoOnly, null, emptyList()))
    }
}
