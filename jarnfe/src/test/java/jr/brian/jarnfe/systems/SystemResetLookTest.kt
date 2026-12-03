package jr.brian.jarnfe.systems

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColorStore
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val Red = JarnBoxColor(0xFFC0392B.toInt())
private val Blue = JarnBoxColor(0xFF1F4E8C.toInt(), darkText = true)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SystemResetLookTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `reset appearance clears the system's box colour and keeps its games' own`() {
        val store = JarnBoxColorStore(context).apply {
            setForSystem("snes", Red)
            setForSystem("gba", Red)
            setForGame("snes-1", Blue)
        }
        val reset = mutableListOf<String>()

        resetSystemLook("snes", { reset += it }, store)

        assertEquals(listOf("snes"), reset)
        assertEquals(JarnBoxColors(games = mapOf("snes-1" to Blue), systems = mapOf("gba" to Red)), store.state.value)
    }

    @Test
    fun `reset appearance still resets the look without box colours`() {
        val reset = mutableListOf<String>()

        resetSystemLook("snes", { reset += it }, null)

        assertEquals(listOf("snes"), reset)
    }

    @Test
    fun `reset appearance keeps the system's assigned preset, so Default shows the same colour`() {
        val store = JarnBoxColorStore(context).apply {
            assign(listOf("snes"), listOf(Blue))
            setForSystem("snes", Red)
        }

        resetSystemLook("snes", {}, store)

        assertEquals(Blue, JarnBoxColorStore(context).state.value.forSystem("snes"))
    }
}
