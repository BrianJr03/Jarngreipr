package jr.brian.jarnfe.library

import android.app.Activity
import android.app.Application
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.FakeJarnAppOptions
import jr.brian.jarnfe.apps.JarnAppCollectionsSheet
import jr.brian.jarnfe.apps.JarnAppOptionsData
import jr.brian.jarnfe.apps.JarnAppsData
import jr.brian.jarnfe.apps.JarnAppsDataProvider
import jr.brian.jarnfe.apps.JarnAppsSnapshot
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnKeyInput
import jr.brian.jarnfe.input.JarnKeyPhase
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Hosts app launching the way the real Application does, and records what it opened. */
class CollectionAppsTestApp : Application(), JarnAppsDataProvider {
    val launched = mutableListOf<String>()
    internal val options = FakeJarnAppOptions()

    override val jarnAppsData: JarnAppsData = object : JarnAppsData, JarnAppOptionsData by options {
        override val snapshot = flowOf(JarnAppsSnapshot(emptyList(), emptyList(), emptySet()))
        override fun launchApp(host: Activity, packageName: String) {
            launched += packageName
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = CollectionAppsTestApp::class)
class LibraryCollectionAppsTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<CollectionAppsTestApp>()
    private val kart = collectionGame("Kart")
    private val maps = JarnDockApp("pkg.maps", "Maps")
    private val mapsKey = jarnCollectionAppKey(maps.packageName)
    private val source = FakeJarnCollectionSource(games = listOf(kart), apps = listOf(maps))
    private val router = JarnInputRouter()
    private var collectionId = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        app.launched.clear()
        collectionId = (source.createCollection("Mix") as CollectionNameResult.Saved).collectionId
        source.addToCollection(collectionId, kart.id)
        source.addAppToCollection(collectionId, maps.packageName)
    }

    private fun string(id: Int) = app.getString(id)

    private fun openStore(): JarnLibraryStore {
        val items = runBlocking { source.observeCollectionItems(collectionId).first() }
        val collections = runBlocking { source.observeCollections().first() }
        return JarnLibraryStore(CollectionTestLibrary(source)).apply {
            update { copy(collections = collections, itemsByCollection = mapOf(collectionId to items)).openCollection(collectionId) }
        }
    }

    private fun showCollection(store: JarnLibraryStore) {
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(router, JarnScreen.Stage) {
                    Box(Modifier.size(900.dp, 500.dp)) { LibraryCollectionList(store) }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun press(code: Int) {
        rule.runOnIdle {
            router.dispatch(JarnKeyInput(code, JarnKeyPhase.Down, 0))
            router.dispatch(JarnKeyInput(code, JarnKeyPhase.Up, 10))
        }
        rule.waitForIdle()
    }

    @Test
    fun `an app in a collection shows as a tile and A opens it`() {
        showCollection(openStore())
        rule.onNodeWithTag(collectionAppTileTag(maps.packageName), useUnmergedTree = true).assertExists()
        rule.onNodeWithTag(collectionAppTileTag(maps.packageName), useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(listOf("pkg.maps"), app.launched)
    }

    @Test
    fun `an app that asks for a screen asks before it opens`() {
        app.options.current = app.options.current.copy(askOnLaunch = true, hasSecondDisplay = true)
        try {
            showCollection(openStore())
            rule.onNodeWithTag(collectionAppTileTag(maps.packageName), useUnmergedTree = true).performClick()
            rule.waitForIdle()
            assertTrue(app.launched.isEmpty())
        } finally {
            app.options.current = app.options.current.copy(askOnLaunch = false, hasSecondDisplay = false)
        }
    }

    @Test
    fun `the header counts games and apps alike`() {
        val store = openStore()
        store.update { focusCollectionItem(mapsKey) }
        rule.setContent { JarnTheme { LibraryCollectionListTitle(store.state) } }
        rule.waitForIdle()
        rule.onNodeWithText("2 of 2").assertExists()
        rule.onNodeWithText("Game 2 of 2").assertDoesNotExist()
    }

    @Test
    fun `Remove from collection takes the app out and focus moves to its neighbour`() {
        val store = openStore()
        store.update { focusCollectionItem(mapsKey) }
        showCollection(store)
        rule.runOnIdle { store.collectionAppSheet = maps.packageName }
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.jarnfe_collection_remove_item)).performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(runBlocking { source.observeAppCollections(maps.packageName).first() }.isEmpty())
        assertNull(store.collectionAppSheet)
        assertEquals(kart.id, store.state.focusedItemByCollection[collectionId])
    }

    @Test
    fun `B on the app's options closes them without removing anything`() {
        val store = openStore()
        showCollection(store)
        rule.runOnIdle { store.collectionAppSheet = maps.packageName }
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.jarnfe_collection_remove_item)).assertExists()
        press(KeyEvent.KEYCODE_BUTTON_B)
        assertNull(store.collectionAppSheet)
        assertEquals(setOf(collectionId), runBlocking { source.observeAppCollections(maps.packageName).first() })
    }

    private fun showPicker(onClose: () -> Unit = {}) {
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(router, JarnScreen.Stage) {
                    JarnAppCollectionsSheet(maps.packageName, onClose, source)
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `the app picker checks where the app is and A toggles it`() {
        val other = runBlocking { (source.createCollection("Tools") as CollectionNameResult.Saved).collectionId }
        showPicker()
        rule.onNodeWithText("Tools").performClick()
        rule.waitForIdle()
        assertEquals(setOf(collectionId, other), runBlocking { source.observeAppCollections(maps.packageName).first() })
        rule.onNodeWithText("Mix").performClick()
        rule.waitForIdle()
        assertEquals(setOf(other), runBlocking { source.observeAppCollections(maps.packageName).first() })
    }

    @Test
    fun `New collection in the app picker makes one holding the app, and B goes back`() {
        var closed = 0
        showPicker { closed++ }
        rule.onNodeWithText(string(R.string.jarnfe_collection_new)).performClick()
        rule.waitForIdle()
        "fun".forEach { letter -> rule.onNodeWithText(letter.toString()).performClick() }
        press(KeyEvent.KEYCODE_BUTTON_START)
        val names = runBlocking { source.observeCollections().first().items.map { it.name } }
        assertEquals(listOf("Mix", "fun"), names)
        assertEquals(2, runBlocking { source.observeAppCollections(maps.packageName).first() }.size)
        rule.onNodeWithText(string(R.string.jarnfe_collection_new)).assertExists()
        press(KeyEvent.KEYCODE_BUTTON_B)
        assertEquals(1, closed)
    }

    @Test
    fun `apps fill the cover mosaic next to games`() {
        val mixed = FakeJarnCollectionSource(
            games = listOf(kart, collectionGame("A"), collectionGame("B")),
            apps = listOf(maps),
        )
        val id = runBlocking {
            val saved = (mixed.createCollection("Mix") as CollectionNameResult.Saved).collectionId
            listOf(kart.id, "A", "B").forEach { mixed.addToCollection(saved, it) }
            mixed.addAppToCollection(saved, maps.packageName)
            saved
        }
        rule.setContent {
            JarnTheme { Box(Modifier.size(538.dp, 420.dp)) { NowCollectionView(JarnCollection(id, "Mix", 4), mixed) } }
        }
        rule.waitForIdle()
        rule.onNodeWithTag(COLLECTION_MOSAIC_TAG).assertExists()
        rule.onNodeWithText("4").assertExists()
    }
}
