package jr.brian.frontend.look.esde

import android.app.Application
import android.graphics.Bitmap
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.systems.SystemDef
import jr.brian.core.model.theme.JarnThemeDecodeResult
import jr.brian.core.model.theme.JarnThemeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * #613: a theme's own per-system pictures (cartridges, controllers, cabinets) come over with the
 * import, under its checks and cap, and draw for the focused system with the default as fallback.
 * Synthetic themes only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EsdePerSystemPicturesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val systems = listOf(EsdeSystemRef("n64", "Nintendo 64"), EsdeSystemRef("snes", "Super Nintendo"))
    private val catalog = StubSystemCatalog(SystemDef("n64", "N64"), SystemDef("snes", "SNES"))
    private val options = EsdeTranslateOptions(JarnLooks.Default.colors.toThemeColors(), "Fixture", 0.2f)
    private val copyScaler = EsdeImageScaler { source, target, _, _, _ -> source.copyTo(target, overwrite = true).isFile }

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
        fixture.capabilities()
    }

    private fun png(path: String) {
        val file = File(fixture.root, path).apply { parentFile?.mkdirs() }
        val bitmap = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val body = """
        <view name="system">
          <carousel name="systems"><pos>0 0.4</pos><size>1 0.3</size><staticImage>./logos/${'$'}{system.theme}.svg</staticImage></carousel>
          <image name="cartridge"><pos>0.7 0.1</pos><size>0.2 0.2</size>
            <path>./media/${'$'}{system.theme}.png</path><default>./media/_default.png</default></image>
          <image name="controller"><pos>0.05 0.1</pos><size>0.2 0.2</size><path>./pads/${'$'}{system.theme}.png</path></image>
        </view>
    """

    private fun fallbackFor(translation: EsdeTranslation, out: File?, cap: Long = ESDE_PICTURE_CAP_BYTES): EsdeFallbackResult {
        val model = EsdeThemeParser().parse(fixture.root, systems)
        val copier = EsdeAssetCopier(fixture.root, out, scaler = copyScaler)
        val result = EsdeThemeFallback.build(model, fixture.root, JarnLooks.Default, catalog, out, copier = copier, pictures = emptyList())
        return result.copy(pictures = copier.copyPictures(translation.spec.perSystemPicturePaths(), cap))
    }

    private fun translate(): EsdeTranslation {
        fixture.theme(body = body)
        return EsdeThemeParser().translate(fixture.root, systems, EsdeThemeSelection(), options)
    }

    @Test
    fun `each system's own picture is copied and drawn first, the default after`() {
        listOf("media/n64.png", "media/_default.png", "pads/n64.png", "pads/snes.png").forEach(::png)
        val translation = translate()
        val out = temp.newFolder("out")
        val spec = fallbackFor(translation, out).applyTo(translation.spec)
        val layers = spec.views.systems!!.layers.filterIsInstance<ThemeLayer.Picture>().associateBy { it.id }

        val cartridge = layers.getValue("image-cartridge")
        assertEquals(mapOf("n64" to "esde/pictures/media/n64.png"), cartridge.perSystem)
        assertEquals(ThemePicture.File("esde/pictures/media/n64.png"), cartridge.sourcesFor("n64").first())
        assertTrue(ThemePicture.File("media/_default.png") in cartridge.sourcesFor("snes"))
        assertTrue(File(out, "esde/pictures/media/n64.png").isFile)

        val controller = layers.getValue("image-controller")
        assertEquals(setOf("n64", "snes"), controller.perSystem.keys)
        assertEquals(ThemePicture.File("esde/pictures/pads/snes.png"), controller.sourcesFor("snes").first())
    }

    @Test
    fun `a layer drawn only from per-system files shows only where one came over`() {
        listOf("media/_default.png", "pads/snes.png").forEach(::png)
        val translation = translate()
        val spec = fallbackFor(translation, temp.newFolder("out")).applyTo(translation.spec)
        val controller = spec.views.systems!!.layers.single { it.id == "image-controller" } as ThemeLayer.Picture

        assertEquals(mapOf("snes" to "esde/pictures/pads/snes.png"), controller.perSystem)
        assertEquals(ThemePicture.File("esde/pictures/pads/snes.png"), controller.source)
        assertEquals(listOf("snes"), controller.visibleWhen?.systems)
    }

    @Test
    fun `per-system pictures stop at their cap`() {
        listOf("media/n64.png", "pads/n64.png", "pads/snes.png").forEach(::png)
        val translation = translate()

        val result = fallbackFor(translation, temp.newFolder("out"), cap = 1L)

        assertEquals(1, result.pictures.size)
    }

    @Test
    fun `a preview names the files where they are`() {
        listOf("media/n64.png", "pads/n64.png", "pads/snes.png").forEach(::png)
        val translation = translate()
        val spec = fallbackFor(translation, out = null).applyTo(translation.spec)
        val cartridge = spec.views.systems!!.layers.single { it.id == "image-cartridge" } as ThemeLayer.Picture

        assertEquals(mapOf("n64" to "media/n64.png"), cartridge.perSystem)
    }

    @Test
    fun `the import installs the pictures and reports how many came over`() {
        listOf("media/n64.png", "media/_default.png", "pads/n64.png", "pads/snes.png").forEach(::png)
        fixture.theme(body = body)
        val themes = temp.newFolder("themes")
        val import = EsdeThemeImport(themes, EsdeImportFallback.readable(JarnLooks.Default, catalog))

        val outcome = import.run(fixture.root, systems, EsdeThemeSelection(), options) as EsdeImportOutcome.Imported

        assertEquals(3, outcome.perSystemPictures)
        val installed = (JarnThemeFormat.decode(File(outcome.folder, "theme.json").readText()) as JarnThemeDecodeResult.Decoded).spec
        val controller = installed.views.systems!!.layers.single { it.id == "image-controller" } as ThemeLayer.Picture
        assertEquals(setOf("n64", "snes"), controller.perSystem.keys)
        assertTrue(controller.perSystem.values.all { File(outcome.folder, it).isFile })
    }
}
