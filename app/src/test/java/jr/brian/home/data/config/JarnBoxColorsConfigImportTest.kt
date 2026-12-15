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
        assertEquals(93, JarngreiprConfig.CONFIG_VERSION)
    }

    @Test
    fun `export carries each game's and system's box colour`() = runTest {
        boxColors.setForGame("snes-1", Blue)
        boxColors.setForSystem("snes", Red)
        boxColors.assign(listOf("gba"), listOf(Blue))

        val exported = testBackupExtras(boxColors = boxColors).addTo(JarngreiprConfig())

        val expected = JarnBoxColorsConfig(
            games = mapOf("snes-1" to JarnBoxColorConfig("#1F4E8C", "black")),
            systems = mapOf("snes" to JarnBoxColorConfig("#C0392B", "white")),
            assigned = mapOf("gba" to JarnBoxColorConfig("#1F4E8C", "black")),
        )
        assertEquals(expected, exported.feature.jarnBoxColors)
    }

    @Test
    fun `export then import gives back the same colours`() = runTest {
        boxColors.setForGame("snes-1", Blue)
        boxColors.setForSystem("snes", Red)
        boxColors.assign(listOf("snes", "gba"), listOf(Red, Blue))
        val exported = testBackupExtras(boxColors = boxColors).addTo(JarngreiprConfig()).feature.jarnBoxColors

        assertEquals(boxColors.state.value, exported?.toBoxColors())
    }

    @Test
    fun `a backup's colours replace the current ones and unreadable entries are dropped`() = runTest {
        boxColors.setForGame("snes-1", Blue)
        boxColors.assign(listOf("snes"), listOf(Red))

        importBackup(
            """{ "version": 90, "feature": { "jarnBoxColors": {
                "games": { "gba-1": { "color": "#C0392B" }, "gba-2": { "color": "red" } },
                "systems": { "gba": { "color": "#1F4E8C", "text": "black" } } } } }""",
        )

        assertEquals(JarnBoxColors(mapOf("gba-1" to Red), mapOf("gba" to Blue), mapOf("snes" to Red)), boxColors.state.value)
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

    @Test
    fun `a backup's assignments win for its systems and the device keeps the rest`() = runTest {
        boxColors.assign(listOf("snes", "n64"), listOf(Red))

        importBackup(
            """{ "version": 91, "feature": { "jarnBoxColors": {
                "assigned": { "snes": { "color": "#1F4E8C", "text": "black" }, "gba": { "color": "#C0392B" } } } } }""",
        )

        assertEquals(mapOf("snes" to Blue, "n64" to Red, "gba" to Red), boxColors.state.value.assigned)
    }

    @Test
    fun `assignments survive a backup round trip onto a fresh device`() = runTest {
        boxColors.assign(listOf("snes", "gba", "n64"), listOf(Red, Blue))
        val before = boxColors.state.value.assigned
        val exported = testBackupExtras(boxColors = boxColors).addTo(JarngreiprConfig())
        boxColors.restore(JarnBoxColors())

        importBackup(json.encodeToString(JarngreiprConfig.serializer(), exported))

        assertEquals(before, boxColors.state.value.assigned)
    }

    @Test
    fun `LED boxes are exported as a marker and restore live, with auto or pinned text`() = runTest {
        boxColors.setForGame("snes-1", JarnBoxColor.Led)
        boxColors.setForSystem("snes", JarnBoxColor.Led.withText(dark = true))
        boxColors.setForSystem("gba", JarnBoxColor.Led.withText(dark = false))

        val exported = testBackupExtras(boxColors = boxColors).addTo(JarngreiprConfig())
        val expected = JarnBoxColorsConfig(
            games = mapOf("snes-1" to JarnBoxColorConfig("led", "auto")),
            systems = mapOf("snes" to JarnBoxColorConfig("led", "black"), "gba" to JarnBoxColorConfig("led", "white")),
            assigned = emptyMap(),
        )
        assertEquals(expected, exported.feature.jarnBoxColors)
        val before = boxColors.state.value
        boxColors.restore(JarnBoxColors())

        importBackup(json.encodeToString(JarngreiprConfig.serializer(), exported))

        assertEquals(before, boxColors.state.value)
    }

    @Test
    fun `a v91 backup's white pick restores as a custom colour and a white assignment is re-rolled once`() = runTest {
        val white = JarnBoxColor(0xFFF4F4F4.toInt(), darkText = true)
        importBackup(
            """{ "version": 91, "feature": { "jarnBoxColors": {
                "games": { "snes-1": { "color": "#F4F4F4", "text": "black" } },
                "assigned": { "snes": { "color": "#F4F4F4", "text": "black" }, "gba": { "color": "#C0392B" } } } } }""",
        )
        assertEquals(white, boxColors.state.value.games["snes-1"])

        boxColors.assign(listOf("gba"), listOf(Red, Blue))
        val rerolled = boxColors.state.value.assigned
        boxColors.assign(listOf("snes", "gba"), listOf(Red, Blue))

        assertEquals(mapOf("snes" to Blue, "gba" to Red), rerolled)
        assertEquals(rerolled, boxColors.state.value.assigned)
        assertEquals(white, boxColors.state.value.games["snes-1"])
    }

    private val json = kotlinx.serialization.json.Json { encodeDefaults = true }
}
