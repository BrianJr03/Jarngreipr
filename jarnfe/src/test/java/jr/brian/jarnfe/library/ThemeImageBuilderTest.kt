package jr.brian.jarnfe.library

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import coil.decode.BitmapFactoryDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeImageBuilderTest {
    private fun decoder(path: String) =
        themeImageBuilder(ApplicationProvider.getApplicationContext<Application>(), path)
            .build()
            .decoderFactory

    @Test
    fun `animated formats use the animating decoder`() {
        listOf("/t/neon.webp", "/t/neon.gif", "/t/NEON.WEBP").forEach { path ->
            assertTrue(path, decoder(path) is ImageDecoderDecoder.Factory)
        }
    }

    @Test
    fun `other pictures stay still`() {
        assertTrue(decoder("/t/wall.png") is BitmapFactoryDecoder.Factory)
        assertTrue(decoder("/t/logo.svg") is SvgDecoder.Factory)
    }
}
