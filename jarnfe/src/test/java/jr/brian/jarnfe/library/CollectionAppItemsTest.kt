package jr.brian.jarnfe.library

import android.view.KeyEvent
import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnKeyInput
import jr.brian.jarnfe.input.JarnKeyPhase
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.jarnBindings
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.session.StageRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionAppItemsTest {
    private val racing = JarnCollection(id = 1, name = "Racing", gameCount = 3)
    private val kart = collectionGame("kart")
    private val wave = collectionGame("wave")
    private val maps = JarnDockApp("pkg.maps", "Maps")
    private val mapsKey = jarnCollectionAppKey(maps.packageName)
    private val items = listOf(JarnCollectionItem.Game(kart), JarnCollectionItem.App(maps), JarnCollectionItem.Game(wave))

    private val open = JarnLibraryState(
        collections = JarnLibraryFeed.ready(listOf(racing)),
        itemsByCollection = mapOf(1L to JarnLibraryFeed.ready(items)),
    ).openCollection(1)

    @After
    fun tearDown() = NowVideoVisibility.report(false)

    @Test
    fun `a focused app selects the app and A opens it even when games can't play`() {
        val onApp = open.focusCollectionItem(mapsKey)
        assertEquals(LibrarySelection.App(maps), onApp.selection(StageRoute.Collection, LibrarySection.Collections))
        assertEquals(LibraryConfirm.Open, onApp.confirmFor(StageRoute.Collection, LibrarySection.Collections, canPlay = false))
        assertEquals(LibraryConfirm.None, open.confirmFor(StageRoute.Collection, LibrarySection.Collections, canPlay = false))
    }

    @Test
    fun `removing an item moves focus to the next one, or the one before when it was last`() {
        assertEquals("wave", open.focusAfterRemovingFromCollection(mapsKey).focusedItemByCollection[1L])
        assertEquals(mapsKey, open.focusAfterRemovingFromCollection("wave").focusedItemByCollection[1L])
    }

    @Test
    fun `when the focused item leaves the feed focus takes the item that took its place`() {
        val onApp = open.focusCollectionItem(mapsKey)
        val without = JarnLibraryFeed.ready(items - JarnCollectionItem.App(maps))
        assertEquals("wave", onApp.withCollectionItems(1, without).focusedItemByCollection[1L])
        val lastGone = open.focusCollectionItem("wave").withCollectionItems(1, JarnLibraryFeed.ready(items.dropLast(1)))
        assertEquals(mapsKey, lastGone.focusedItemByCollection[1L])
    }

    @Test
    fun `a feed that keeps the focused item keeps the focus`() {
        val onApp = open.focusCollectionItem(mapsKey)
        val updated = onApp.withCollectionItems(1, JarnLibraryFeed.ready(items.reversed()))
        assertEquals(mapsKey, updated.focusedItemByCollection[1L])
        assertEquals(items.reversed(), updated.openCollectionItems.items)
    }

    @Test
    fun `A on a game plays it and A on an app opens the app`() {
        val played = mutableListOf<String>()
        val opened = mutableListOf<String>()
        items.forEach { it.open(playGame = { game -> played += game.id }, openApp = { opened += it }) }
        assertEquals(listOf("kart", "wave"), played)
        assertEquals(listOf("pkg.maps"), opened)
    }

    @Test
    fun `an app reaches the theme as an app and a game keeps its system`() {
        val system = JarnLibrarySystem(id = "n64", title = "N64", gameCount = 1)
        assertEquals(jr.brian.jarnfe.themekit.FocusedItem.App(maps), JarnCollectionItem.App(maps).focusedItem { system })
        assertEquals(
            jr.brian.jarnfe.themekit.FocusedItem.Game(kart, system),
            JarnCollectionItem.Game(kart).focusedItem { system },
        )
    }

    @Test
    fun `play time counts games only`() {
        val played = listOf(JarnCollectionItem.Game(collectionGame("a", 30)), JarnCollectionItem.App(maps))
        assertEquals(30L, collectionPlaytimeMinutes(played))
    }

    @Test
    fun `the picker toggles an app in and out of a collection`() = runBlocking {
        val source = FakeJarnCollectionSource(apps = listOf(maps))
        val id = (source.createCollection("Tools") as CollectionNameResult.Saved).collectionId
        val member = JarnCollectionItem.App(maps).member
        assertEquals(JarnCollectionMember.App("pkg.maps"), member)
        assertTrue(source.toggle(id, member, isMember = false))
        assertEquals(setOf(id), source.observeCollectionsOf(member).first())
        assertTrue(source.observeGameCollections("pkg.maps").first().isEmpty())
        assertTrue(source.toggle(id, member, isMember = true))
        assertTrue(source.observeCollectionsOf(member).first().isEmpty())
    }

    @Test
    fun `a new collection from the app picker starts with the app in it`() = runBlocking {
        val source = FakeJarnCollectionSource(apps = listOf(maps))
        val member = JarnCollectionMember.App(maps.packageName)
        val saved = source.createWith("Tools", member) as CollectionNameResult.Saved
        assertEquals(setOf(saved.collectionId), source.observeCollectionsOf(member).first())
        assertEquals(listOf(mapsKey), source.observeCollectionItems(saved.collectionId).first().items.map { it.key })
        assertEquals(CollectionNameResult.Duplicate, source.createWith("tools", member))
    }

    @Test
    fun `a game member still goes through the game calls`() = runBlocking {
        val source = FakeJarnCollectionSource(games = listOf(kart))
        val id = (source.createCollection("Racing") as CollectionNameResult.Saved).collectionId
        val member = JarnCollectionItem.Game(kart).member
        assertTrue(source.add(id, member))
        assertEquals(setOf(id), source.observeGameCollections("kart").first())
        assertTrue(source.remove(id, member))
        assertFalse(source.remove(id, member))
    }

    private fun pressSelect(router: JarnInputRouter) {
        router.dispatch(JarnKeyInput(KeyEvent.KEYCODE_BUTTON_SELECT, JarnKeyPhase.Down, 0))
        router.dispatch(JarnKeyInput(KeyEvent.KEYCODE_BUTTON_SELECT, JarnKeyPhase.Up, 10))
    }

    @Test
    fun `Select on an app in a collection opens its options`() {
        val store = JarnLibraryStore()
        store.update { open.focusCollectionItem(mapsKey) }
        val session = JarnSessionState(librarySection = LibrarySection.Collections).openRoute(StageRoute.Collection)
        val router = JarnInputRouter()
        router.attach(
            router.createLayer(JarnScreen.Stage).apply { update(jarnBindings { collectionAppBinding(session, store) }) },
        )
        pressSelect(router)
        assertEquals("pkg.maps", store.collectionAppSheet)
    }

    @Test
    fun `Select on a game in a collection leaves the app options alone`() {
        val store = JarnLibraryStore()
        store.update { open.focusCollectionItem("kart") }
        val session = JarnSessionState(librarySection = LibrarySection.Collections).openRoute(StageRoute.Collection)
        val bindings = jarnBindings { collectionAppBinding(session, store) }
        assertTrue(bindings.labels.isEmpty())
        assertNull(store.collectionAppSheet)
    }
}
