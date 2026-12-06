package jr.brian.jarnfe.library

import jr.brian.jarnfe.dock.JarnDockApp
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionArtTest {
    private val plain = JarnCollection(1L, "Racing", 0)
    private val kart = JarnCollectionItem.Game(collectionGame("Kart"))
    private val diddy = JarnCollectionItem.Game(collectionGame("Diddy", artPath = "/covers/diddy.png"))
    private val blank = JarnCollectionItem.Game(collectionGame("Blank", artPath = " "))
    private val maps = JarnCollectionItem.App(JarnDockApp("pkg.maps", "Maps"))

    @Test
    fun `the collection's own image comes first`() {
        val withImage = plain.copy(imagePath = "/collections/racing.png")
        assertEquals(CollectionArt.Image, collectionArtFor(withImage, listOf(kart, diddy, kart, diddy)))
        assertEquals(CollectionArt.Image, collectionArtFor(withImage, null))
    }

    @Test
    fun `unknown or empty items show the icon`() {
        assertEquals(CollectionArt.Icon, collectionArtFor(plain, null))
        assertEquals(CollectionArt.Icon, collectionArtFor(plain, emptyList()))
    }

    @Test
    fun `one game with a cover fills the tile`() {
        assertEquals(CollectionArt.Cover(diddy), collectionArtFor(plain, listOf(diddy)))
    }

    @Test
    fun `games without covers are skipped for the first one that has art`() {
        assertEquals(CollectionArt.Cover(diddy), collectionArtFor(plain, listOf(kart, blank, diddy)))
    }

    @Test
    fun `an app always has art`() {
        assertEquals(CollectionArt.Cover(maps), collectionArtFor(plain, listOf(maps, diddy)))
        assertEquals(CollectionArt.Cover(maps), collectionArtFor(plain, listOf(kart, maps)))
    }

    @Test
    fun `small collections with no art at all show the icon`() {
        assertEquals(CollectionArt.Icon, collectionArtFor(plain, listOf(kart, blank, kart)))
    }

    @Test
    fun `four or more items make the mosaic, art or not`() {
        assertEquals(CollectionArt.Mosaic, collectionArtFor(plain, listOf(diddy, kart, maps, kart)))
        assertEquals(CollectionArt.Mosaic, collectionArtFor(plain, listOf(kart, kart, kart, kart, kart)))
    }
}
