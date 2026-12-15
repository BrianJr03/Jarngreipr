package jr.brian.frontend.library.boxcolor

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

private val Red = JarnBoxColor(0xFFC0392B.toInt())
private val Blue = JarnBoxColor(0xFF1F4E8C.toInt(), darkText = true)
private val Palette = List(10) { JarnBoxColor((0xFF000000 + it * 0x101010).toInt(), darkText = it % 2 == 0) }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnBoxColorStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `a game's colour wins over its system's, and neither keeps the automatic colour`() {
        val colors = JarnBoxColors().withSystem("snes", Red).withGame("snes-1", Blue)

        assertEquals(Blue, colors.forGame("snes-1", "snes"))
        assertEquals(Red, colors.forGame("snes-2", "snes"))
        assertEquals(Red, colors.forSystem("snes"))
        assertNull(colors.forGame("gba-1", "gba"))
    }

    @Test
    fun `choices survive a reload and default clears one`() {
        JarnBoxColorStore(context).apply {
            setForGame("snes-1", Blue)
            setForSystem("snes", Red)
            setForSystem("gba", Red)
            setForSystem("gba", null)
        }

        assertEquals(JarnBoxColors(mapOf("snes-1" to Blue), mapOf("snes" to Red)), JarnBoxColorStore(context).state.value)
    }

    @Test
    fun `a see-through colour is saved opaque`() {
        val colors = JarnBoxColors().withGame("snes-1", JarnBoxColor(0x40C0392B))

        assertEquals(0xFFC0392B.toInt(), colors.games.getValue("snes-1").argb)
    }

    @Test
    fun `restore replaces every choice and drops blank ids`() {
        val store = JarnBoxColorStore(context).apply { setForGame("snes-1", Blue) }

        store.restore(JarnBoxColors(games = mapOf("" to Red), systems = mapOf("n64" to Red)))

        assertEquals(JarnBoxColors(systems = mapOf("n64" to Red)), JarnBoxColorStore(context).state.value)
    }

    @Test
    fun `damaged storage reads as no colours and a damaged entry is skipped`() {
        assertEquals(JarnBoxColors(), decodeBoxColors("{not json"))
        assertEquals(JarnBoxColors(), decodeBoxColors(null))
        val raw = """{ "games": { "a": { "darkText": true }, "b": { "color": -16777216 } } }"""
        assertEquals(JarnBoxColors(games = mapOf("b" to JarnBoxColor(0xFF000000.toInt()))), decodeBoxColors(raw))
    }

    @Test
    fun `encoding round-trips`() {
        val colors = JarnBoxColors(mapOf("snes-1" to Blue), mapOf("snes" to Red), mapOf("gba" to Blue))

        assertEquals(colors, decodeBoxColors(encodeBoxColors(colors)))
    }

    @Test
    fun `own colours win over the system's assigned colour`() {
        val colors = JarnBoxColors(assigned = mapOf("snes" to Red, "gba" to Red))
            .withSystem("gba", Blue)
            .withGame("snes-1", Blue)

        assertEquals(Blue, colors.forGame("snes-1", "snes"))
        assertEquals(Red, colors.forGame("snes-2", "snes"))
        assertEquals(Red, colors.forSystem("snes"))
        assertEquals(Blue, colors.forGame("gba-1", "gba"))
        assertNull(colors.forGame("n64-1", "n64"))
    }

    @Test
    fun `assignments are kept across reloads and never re-rolled`() {
        val store = JarnBoxColorStore(context)
        store.assign(listOf("snes", "gba", "n64"), Palette, Random(1))
        val first = store.state.value.assigned

        val reloaded = JarnBoxColorStore(context)
        reloaded.assign(listOf("snes", "gba", "n64", "psx"), Palette, Random(99))

        assertEquals(3, first.size)
        assertEquals(first, reloaded.state.value.assigned - "psx")
        assertEquals(first, JarnBoxColorStore(context).state.value.assigned - "psx")
    }

    @Test
    fun `no colour repeats until every one is used, then the least used go first`() {
        val ten = List(10) { "system$it" }
        val colors = JarnBoxColors().withAssignments(ten, Palette, Random(7))
        assertEquals(Palette.toSet(), colors.assigned.values.toSet())

        val twenty = colors.withAssignments(List(20) { "system$it" }, Palette, Random(8))
        assertEquals(Palette.map { 2 }, Palette.map { color -> twenty.assigned.values.count { it == color } })

        val repeat = JarnBoxColors().withAssignments(ten, Palette, Random(8))
        assertNotEquals("ties are random", colors.assigned, repeat.assigned)
    }

    @Test
    fun `an LED box is saved as a marker and survives a reload, with its text worked out or pinned`() {
        JarnBoxColorStore(context).apply {
            setForGame("snes-1", JarnBoxColor.Led)
            setForSystem("snes", JarnBoxColor.Led.withText(dark = true))
        }

        val reloaded = JarnBoxColorStore(context).state.value

        assertEquals(JarnBoxColor.Led, reloaded.games.getValue("snes-1"))
        assertEquals(JarnBoxColor.Led.withText(dark = true), reloaded.systems.getValue("snes"))
        assertEquals(true, reloaded.usesLed)
    }

    @Test
    fun `a colour that left the palette is re-rolled from it once, and LED never is assigned`() {
        val retired = JarnBoxColor(0xFFF4F4F4.toInt(), darkText = true)
        val store = JarnBoxColorStore(context).apply {
            restore(JarnBoxColors(assigned = mapOf("snes" to retired, "gba" to Palette[0])))
            assign(listOf("gba"), Palette, Random(4))
        }
        val rerolled = store.state.value.assigned

        assertNotEquals(retired, rerolled["snes"])
        assertEquals(true, rerolled.getValue("snes") in Palette)
        assertEquals(Palette[0], rerolled["gba"])

        JarnBoxColorStore(context).assign(listOf("snes", "gba", "n64"), Palette + JarnBoxColor.Led, Random(5))
        val again = JarnBoxColorStore(context).state.value.assigned
        assertEquals(rerolled, again - "n64")
        assertEquals(false, again.getValue("n64").led)
    }

    @Test
    fun `clearing the player's choice keeps the assignment`() {
        val store = JarnBoxColorStore(context).apply {
            assign(listOf("snes"), Palette, Random(3))
            setForSystem("snes", Blue)
        }
        val assigned = store.state.value.assigned.getValue("snes")

        store.setForSystem("snes", null)

        assertEquals(assigned, JarnBoxColorStore(context).state.value.forSystem("snes"))
    }
}
