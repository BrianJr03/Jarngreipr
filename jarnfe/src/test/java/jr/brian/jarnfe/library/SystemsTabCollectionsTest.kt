package jr.brian.jarnfe.library

import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.jarnBindings
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.session.StageRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemsTabCollectionsTest {
    private val snes = JarnLibrarySystem("snes", "Super Nintendo", gameCount = 3)
    private val n64 = JarnLibrarySystem("n64", "Nintendo 64", gameCount = 2)
    private val racing = JarnCollection(id = 1, name = "Racing", gameCount = 2)
    private val empty = JarnCollection(id = 2, name = "Empty", gameCount = 0)

    private val off = JarnLibraryState(
        systems = JarnLibraryFeed.ready(listOf(snes, n64)),
        collections = JarnLibraryFeed.ready(listOf(racing, empty)),
    )
    private val on = off.withCollectionsInSystems(true)

    private fun JarnLibraryState.systemsSelection() = selection(StageRoute.Library, LibrarySection.Systems)

    private fun JarnLibraryState.systemsConfirm() = confirmFor(StageRoute.Library, LibrarySection.Systems, canPlay = true)

    @Test
    fun `collections follow every system in the player's order, empty ones included`() {
        assertEquals(
            listOf("snes", "n64", "collection:1", "collection:2"),
            on.systemsTabEntries().map { it.key },
        )
        assertEquals(listOf("Super Nintendo", "Nintendo 64", "Racing", "Empty"), on.systemsTabEntries().map { it.title })
    }

    @Test
    fun `with the setting off, or no systems to follow, only systems show`() {
        assertEquals(listOf("snes", "n64"), off.systemsTabEntries().map { it.key })
        val noSystems = on.copy(systems = JarnLibraryFeed.ready(emptyList()))
        assertTrue(noSystems.systemsTabEntries().isEmpty())
        assertTrue(noSystems.systemsTabFeed(noSystems.systemsTabEntries()).items.isEmpty())
    }

    @Test
    fun `the feed keeps the systems status and hidden count`() {
        val loading = on.copy(systems = JarnLibraryFeed(listOf(snes), JarnLibraryStatus.Loading(), hiddenCount = 4))
        val feed = loading.systemsTabFeed(loading.systemsTabEntries())
        assertEquals(JarnLibraryStatus.Loading(), feed.status)
        assertEquals(4, feed.hiddenCount)
        assertEquals(3, feed.items.size)
    }

    @Test
    fun `a focused collection is selected and A opens it`() {
        val focused = on.focusSystemsEntry("collection:2")
        assertEquals(LibrarySelection.Collection(empty), focused.systemsSelection())
        assertEquals(LibraryConfirm.Open, focused.systemsConfirm())
        assertEquals("collection:2", focused.focusedSystemsKey)
        assertEquals(2L, focused.focusedCollectionId)
    }

    @Test
    fun `a focused system still selects and opens as before`() {
        val focused = on.focusSystemsEntry("collection:1").focusSystemsEntry("n64")
        assertEquals(LibrarySelection.System(n64), focused.systemsSelection())
        assertEquals(LibraryConfirm.Open, focused.systemsConfirm())
        assertEquals("n64", focused.focusedSystemsKey)
        assertFalse(focused.systemsCollectionFocused)
    }

    @Test
    fun `turning the setting off hands focus back to the system`() {
        val focused = on.focusSystem("n64").focusSystemsEntry("collection:1").withCollectionsInSystems(false)
        assertEquals(LibrarySelection.System(n64), focused.systemsSelection())
        assertEquals("n64", focused.focusedSystemsKey)
    }

    @Test
    fun `a deleted collection falls back to the focused system`() {
        val focused = on.focusSystem("n64").focusSystemsEntry("collection:2")
            .copy(collections = JarnLibraryFeed.ready(listOf(racing)))
        assertEquals(LibrarySelection.System(n64), focused.systemsSelection())
    }

    @Test
    fun `the Collections tab is unchanged by a Systems tab collection`() {
        val focused = on.focusSystemsEntry("collection:2")
        assertEquals(
            LibrarySelection.Collection(empty),
            focused.selection(StageRoute.Library, LibrarySection.Collections),
        )
    }

    @Test
    fun `stepping systems from the game list never lands on a collection`() {
        val last = on.openSystem("n64").stepOpenSystem(1)
        assertEquals("n64", last.openSystemId)
        assertEquals(LibrarySelection.System(n64), last.systemsSelection())
    }

    @Test
    fun `opening a system clears the collection focus`() {
        val opened = on.focusSystemsEntry("collection:1").openSystem("snes")
        assertFalse(opened.systemsCollectionFocused)
        assertEquals("snes", opened.focusedSystemsKey)
    }

    @Test
    fun `stepping an open collection moves the Systems tab focus with it`() {
        val stepped = on.focusSystemsEntry("collection:1").openCollection(1).stepOpenCollection(1)
        assertEquals(2L, stepped.openCollectionId)
        assertEquals("collection:2", stepped.focusedSystemsKey)
    }

    @Test
    fun `the open and back transitions use the collection tile`() {
        val opened = on.focusSystemsEntry("collection:1").openCollection(1)
        assertEquals("collection:1", opened.libraryDepthAnchor(LibrarySection.Systems))
        assertEquals("snes", on.openSystem("snes").libraryDepthAnchor(LibrarySection.Systems))
        assertEquals("collection:1", opened.libraryDepthAnchor(LibrarySection.Collections))
    }

    @Test
    fun `collection keys never collide with system ids`() {
        assertEquals(7L, collectionIdOfKey("collection:7"))
        assertNull(collectionIdOfKey("snes"))
        assertNull(collectionIdOfKey("collection:x"))
        assertNull(collectionIdOfKey("arcade:1"))
        assertEquals(LibrarySelection.System(snes), on.focusSystemsEntry("snes").systemsSelection())
    }

    @Test
    fun `Select manages a focused collection, and only on the Systems tab`() {
        val store = JarnLibraryStore().apply { update { on.focusSystemsEntry("collection:1") } }
        store.showCollectionsInSystems(true)
        val systems = JarnSessionState(librarySection = LibrarySection.Systems)
        val bound = jarnBindings { manageSystemsCollectionBinding(systems, store) }
        assertEquals(R.string.jarnfe_collection_manage, bound.labels[JarnAction.Context])

        val elsewhere = jarnBindings {
            manageSystemsCollectionBinding(JarnSessionState(librarySection = LibrarySection.Collections), store)
        }
        assertTrue(elsewhere.labels.isEmpty())

        store.update { focusSystemsEntry("snes") }
        assertTrue(jarnBindings { manageSystemsCollectionBinding(systems, store) }.labels.isEmpty())
    }

    @Test
    fun `the setting flag survives a reconnect`() {
        val store = JarnLibraryStore()
        store.showCollectionsInSystems(true)
        store.connect(EmptyJarnLibrarySource.let { object : JarnLibrarySource by it {} })
        assertTrue(store.state.collectionsInSystems)
    }
}
