package jr.brian.frontend.library.boxcolor

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Red = JarnBoxColor(0xFFC0392B.toInt())
private val Blue = JarnBoxColor(0xFF1F4E8C.toInt(), darkText = true)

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
        val colors = JarnBoxColors(mapOf("snes-1" to Blue), mapOf("snes" to Red))

        assertEquals(colors, decodeBoxColors(encodeBoxColors(colors)))
    }
}
