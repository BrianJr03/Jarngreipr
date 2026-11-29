package jr.brian.jarnfe.settings

import jr.brian.jarnfe.library.JarnLibrarySystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #602: every ES-DE card shows the same console the way its theme draws it. */
class JarnEsdeThemeThumbnailTest {
    private fun full(system: String) = EsdeThumbnailArt("$system-bg.jpg", "$system-logo.png")
    private fun logo(system: String) = EsdeThumbnailArt(null, "$system-logo.png")
    private fun theme(id: String, vararg systems: Pair<String, EsdeThumbnailArt>, defaultArt: String? = null) =
        EsdeThemeArt(id, systems.toMap(), defaultArt)

    @Test
    fun `apps, PC stores and collections are never the card system`() {
        listOf("androidgames", "androidapps", "steam", "favorites", "auto-allgames", "custom-racing").forEach {
            assertFalse(it, isConsoleSystem(it))
        }
        assertTrue(isConsoleSystem("n64"))
        val themes = listOf(theme("a", "androidgames" to full("androidgames"), "gba" to logo("gba")))
        assertEquals("gba", esdeCardSystem(themes, listOf("androidgames", "gba")))
    }

    @Test
    fun `the console most themes draw with both files wins, the player's order breaks a tie`() {
        val themes = listOf(
            theme("a", "gba" to full("gba"), "n64" to full("n64")),
            theme("b", "gba" to logo("gba"), "n64" to full("n64")),
            theme("c", "gba" to full("gba"), "n64" to full("n64")),
        )
        assertEquals("n64", esdeCardSystem(themes, listOf("gba", "n64")))
        val tied = listOf(theme("a", "gba" to full("gba"), "n64" to full("n64")))
        assertEquals("n64", esdeCardSystem(tied, listOf("snes", "n64", "gba")))
    }

    @Test
    fun `with no theme art the player's first console is used so cards still get a logo`() {
        assertEquals("n64", esdeCardSystem(listOf(theme("catppuccin")), listOf("androidgames", "n64")))
        assertNull(esdeCardSystem(listOf(theme("catppuccin")), emptyList()))
    }

    @Test
    fun `a card falls back to the theme's default art and the player's logo`() {
        val noArt = theme("catppuccin")
        assertEquals(EsdeThumbnailArt(null, "/lib/n64.png"), esdeCardArt(noArt, "n64", "/lib/n64.png"))
        val logoOnly = theme("escape", "n64" to logo("n64"), defaultArt = "dawn.webp")
        assertEquals(EsdeThumbnailArt("dawn.webp", "n64-logo.png"), esdeCardArt(logoOnly, "n64", "/lib/n64.png"))
        assertNull(esdeCardArt(noArt, "n64", null))
    }

    @Test
    fun `every card shows the same system`() {
        val themes = listOf(
            theme("horizon", "androidgames" to full("androidgames"), "n64" to full("n64")),
            theme("ps5", "androidgames" to full("androidgames"), "n64" to full("n64")),
            theme("catppuccin"),
        )
        val library = listOf(
            JarnLibrarySystem(id = "androidgames", title = "Android", gameCount = 9),
            JarnLibrarySystem(id = "n64", title = "Nintendo 64", gameCount = 4, logoPath = "/lib/n64.png"),
        )
        val arts = esdeCardArts(themes, library)
        assertEquals(full("n64"), arts["horizon"])
        assertEquals(full("n64"), arts["ps5"])
        assertEquals(EsdeThumbnailArt(null, "/lib/n64.png"), arts["catppuccin"])
    }

    @Test
    fun `files named as a default or repeated across systems are generic`() {
        val bytes = mapOf("a.png" to byteArrayOf(1, 2), "b.png" to byteArrayOf(1, 2), "c.png" to byteArrayOf(3, 4), "_default.webp" to byteArrayOf(9))
        val generic = genericFiles(bytes.keys.toList(), { bytes.getValue(it).size.toLong() }, { bytes[it] })
        assertEquals(setOf("a.png", "b.png", "_default.webp"), generic)
        val art = theme("t", "gba" to EsdeThumbnailArt("a.png", "c.png"), "n64" to EsdeThumbnailArt("b.png", null))
        assertEquals(mapOf("gba" to EsdeThumbnailArt(null, "c.png")), art.withoutFiles(generic).systems)
    }

    @Test
    fun `a tile background is drawn alone so the card shows one logo`() {
        val ps5 = theme("ps5-menu", "gba" to full("gba"))
        assertEquals(EsdeThumbnailArt("gba-bg.jpg", null), esdeCardArt(ps5, "gba", "/lib/gba.png") { it == "gba-bg.jpg" })
        assertEquals(full("gba"), esdeCardArt(ps5, "gba", "/lib/gba.png") { false })
        val logoOnly = theme("escape", "gba" to logo("gba"), defaultArt = "dawn.webp")
        assertEquals(EsdeThumbnailArt("dawn.webp", "gba-logo.png"), esdeCardArt(logoOnly, "gba", null) { true })
    }

    @Test
    fun `only a square picture is a tile`() {
        assertTrue(isTileShape(800, 800))
        assertTrue(isTileShape(520, 510))
        assertFalse(isTileShape(711, 1077))
        assertFalse(isTileShape(1920, 1080))
        assertFalse(isTileShape(-1, -1))
    }
}
