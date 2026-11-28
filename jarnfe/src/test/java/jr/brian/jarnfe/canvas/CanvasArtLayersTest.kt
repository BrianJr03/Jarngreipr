package jr.brian.jarnfe.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasArtLayersTest {
    private val shownA = CanvasArtLayers().showing(A).loaded(A).faded()

    @Test
    fun `the first image fades in over nothing`() {
        val loading = CanvasArtLayers().showing(A)
        assertEquals(listOf(A), loading.paths)
        assertEquals(0f, loading.alphaOf(A, 0f))
        assertEquals(0.5f, loading.loaded(A).alphaOf(A, 0.5f))
        assertEquals(CanvasArtLayers(front = A, frontState = CanvasArtFront.Shown), shownA)
    }

    @Test
    fun `the old image stays fully drawn until the new one has loaded`() {
        val loading = shownA.showing(B)
        assertEquals(listOf(A, B), loading.paths)
        assertEquals(1f, loading.alphaOf(A, 0f))
        assertEquals(0f, loading.alphaOf(B, 0f))
    }

    @Test
    fun `the old image fades out as the new one fades in, then is gone`() {
        val fading = shownA.showing(B).loaded(B)
        assertEquals(0.25f, fading.alphaOf(A, 0.75f))
        assertEquals(0.75f, fading.alphaOf(B, 0.75f))
        val done = fading.faded()
        assertEquals(listOf(B), done.paths)
        assertNull(done.back)
        assertEquals(1f, done.alphaOf(B, 0f))
    }

    @Test
    fun `an image that never loaded is skipped, the last drawn one stays under`() {
        val layers = shownA.showing(B).showing(C)
        assertEquals(listOf(A, C), layers.paths)
        assertEquals(1f, layers.alphaOf(A, 0f))
    }

    @Test
    fun `a load for an image no longer wanted changes nothing`() {
        val layers = shownA.showing(B).showing(C)
        assertEquals(layers, layers.loaded(B))
    }

    @Test
    fun `going back to the image still drawn shows it at once`() {
        val layers = shownA.showing(B).showing(A)
        assertEquals(CanvasArtLayers(front = A, frontState = CanvasArtFront.Shown), layers)
    }

    @Test
    fun `a failed image drops everything, and the next one starts clean`() {
        val failed = shownA.showing(B).failed(B)
        assertEquals(CanvasArtFront.Failed, failed.frontState)
        assertNull(failed.back)
        assertEquals(listOf(C), failed.showing(C).paths)
    }

    @Test
    fun `no image clears the layers`() {
        assertEquals(CanvasArtLayers(), shownA.showing(null))
    }

    private companion object {
        const val A = "/systems/ps2/logo.svg"
        const val B = "/games/mk8/marquee.png"
        const val C = "/games/gta/marquee.png"
    }
}
