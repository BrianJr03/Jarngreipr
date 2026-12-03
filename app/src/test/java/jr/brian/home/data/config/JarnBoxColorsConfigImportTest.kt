package jr.brian.home.data.config

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColorStore
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import jr.brian.frontend.look.JarnLookStore
import jr.brian.home.data.ExperienceStore
import jr.brian.home.data.ManagerContainer
import jr.brian.home.data.ScreenAssignmentStore
import jr.brian.home.esde.model.ESDEPrefsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

private val Red = JarnBoxColor(0xFFC0392B.toInt())
private val Blue = JarnBoxColor(0xFF1F4E8C.toInt(), darkText = true)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class JarnBoxColorsConfigImportTest {
    private val managers = mockk<ManagerContainer>(relaxed = true)
    private lateinit var boxColors: JarnBoxColorStore
    private lateinit var importExport: ImportExportManager

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { managers.ui.customAppNameManager.customNames } returns MutableStateFlow(emptyMap())
        every { managers.feature.esdePreferencesManager._state } returns MutableStateFlow(ESDEPrefsState())
        val context = ApplicationProvider.getApplicationContext<Context>()
        boxColors = JarnBoxColorStore(context)
        importExport = ImportExportManager(
            managers = managers,
            screenAssignmentStore = mockk<ScreenAssignmentStore>(relaxed = true),
            experienceStore = ExperienceStore(context),
            artSourceStore = mockk(relaxed = true),
            libraryFolderBackup = mockk(relaxed = true),
            jarnLookStore = JarnLookStore(context),
            artChoiceStore = jr.brian.frontend.library.art.GameArtChoiceStore(context),
            appPinStore = jr.brian.frontend.apps.JarnAppPinStore(context),
            playStatsBackup = mockk(relaxed = true),
            backupExtras = testBackupExtras(boxColors = boxColors),
            jarnPreviewStore = mockk(relaxed = true),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `schema version covers box colours`() {
        assertEquals(90, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `export carries each game's and system's box colour`() = runTest {
        boxColors.setForGame("snes-1", Blue)
        boxColors.setForSystem("snes", Red)

        val exported = testBackupExtras(boxColors = boxColors).addTo(JarngreiprConfig())

        val expected = JarnBoxColorsConfig(
            games = mapOf("snes-1" to JarnBoxColorConfig("#1F4E8C", "black")),
            systems = mapOf("snes" to JarnBoxColorConfig("#C0392B", "white")),
        )
        assertEquals(expected, exported.feature.jarnBoxColors)
    }

    @Test
    fun `export then import gives back the same colours`() = runTest {
        boxColors.setForGame("snes-1", Blue)
        boxColors.setForSystem("snes", Red)
        val exported = testBackupExtras(boxColors = boxColors).addTo(JarngreiprConfig()).feature.jarnBoxColors

        assertEquals(boxColors.state.value, exported?.toBoxColors())
    }

    @Test
    fun `a backup's colours replace the current ones and unreadable entries are dropped`() = runTest {
        boxColors.setForGame("snes-1", Blue)

        importBackup(
            """{ "version": 90, "feature": { "jarnBoxColors": {
                "games": { "gba-1": { "color": "#C0392B" }, "gba-2": { "color": "red" } },
                "systems": { "gba": { "color": "#1F4E8C", "text": "black" } } } } }""",
        )

        assertEquals(JarnBoxColors(mapOf("gba-1" to Red), mapOf("gba" to Blue)), boxColors.state.value)
    }

    @Test
    fun `an older backup keeps the current colours`() = runTest {
        boxColors.setForSystem("snes", Red)

        importBackup("""{ "version": 89, "feature": { "jarnSystemSorts": { "snes": "Name" } } }""")

        assertEquals(JarnBoxColors(systems = mapOf("snes" to Red)), boxColors.state.value)
    }

    private suspend fun importBackup(json: String) {
        val result = importExport.importFromStream(ByteArrayInputStream(json.toByteArray()))
        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
    }
}
