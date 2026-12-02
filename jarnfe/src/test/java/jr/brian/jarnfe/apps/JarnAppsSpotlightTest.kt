package jr.brian.jarnfe.apps

import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.spotlight.SpotlightItem
import org.junit.Assert.assertEquals
import org.junit.Test

class JarnAppsSpotlightTest {
    private val tube = JarnDockApp("com.tube", "Tube", iconPath = "/tube.png", iconVersion = 3L)
    private val maps = JarnDockApp("com.maps", "Maps")
    private val secret = JarnDockApp("com.secret", "Secret")
    private val sections = jarnAppSections(
        JarnAppsSnapshot(listOf(tube, maps, secret), pinned = listOf("com.maps"), hidden = setOf("com.secret")),
    )

    @Test
    fun `a focused app in All previews that app`() {
        assertEquals(
            SpotlightItem.App("com.tube", "Tube", iconPath = "/tube.png", iconVersion = 3L),
            jarnAppsSpotlightItem(sections, "com.tube"),
        )
    }

    @Test
    fun `a focused pinned app previews that app`() {
        assertEquals(SpotlightItem.App("com.maps", "Maps"), jarnAppsSpotlightItem(sections, "com.maps"))
    }

    @Test
    fun `nothing focused previews nothing`() {
        assertEquals(SpotlightItem.None, jarnAppsSpotlightItem(sections, null))
    }

    @Test
    fun `the hidden header previews nothing`() {
        assertEquals(SpotlightItem.None, jarnAppsSpotlightItem(sections, JARN_APPS_HIDDEN_KEY))
    }

    @Test
    fun `an app in the expanded hidden section previews nothing`() {
        val hiddenKey = jarnAppRows(sections, expanded = true, columns = 4).focusOrder().last()
        assertEquals("com.secret", hiddenKey)
        assertEquals(SpotlightItem.None, jarnAppsSpotlightItem(sections, hiddenKey))
    }

    @Test
    fun `an app that left the list previews nothing`() {
        assertEquals(SpotlightItem.None, jarnAppsSpotlightItem(sections, "com.gone"))
    }
}
