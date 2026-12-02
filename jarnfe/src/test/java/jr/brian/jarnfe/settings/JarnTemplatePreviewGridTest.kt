package jr.brian.jarnfe.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** A preview grid draws only whole rows that fit, so rows never overlap. */
class JarnTemplatePreviewGridTest {

    @Test
    fun `a cell's height follows its width across the columns and its aspect`() {
        assertEquals(100f, previewGridCellHeight(width = 340f, columns = 3, aspect = 1f, gap = 20f), 0.01f)
        assertEquals(62.5f, previewGridCellHeight(width = 340f, columns = 3, aspect = 1.6f, gap = 20f), 0.01f)
    }

    @Test
    fun `only rows that fit are drawn, up to three`() {
        assertEquals(1, previewGridRows(height = 230f, cellHeight = 110f, gap = 20f))
        assertEquals(2, previewGridRows(height = 230f, cellHeight = 100f, gap = 20f))
        assertEquals(3, previewGridRows(height = 340f, cellHeight = 100f, gap = 20f))
        assertEquals(3, previewGridRows(height = 2000f, cellHeight = 100f, gap = 20f))
    }

    @Test
    fun `a grid too short for one whole row still draws one`() {
        assertEquals(1, previewGridRows(height = 50f, cellHeight = 100f, gap = 20f))
        assertEquals(1, previewGridRows(height = 50f, cellHeight = 0f, gap = 0f))
    }
}
