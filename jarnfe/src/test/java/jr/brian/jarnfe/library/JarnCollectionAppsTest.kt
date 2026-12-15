package jr.brian.jarnfe.library

import jr.brian.frontend.library.collections.CollectionAppMember
import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.jarnfe.apps.JarnAppsSnapshot
import jr.brian.jarnfe.dock.JarnDockApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnCollectionAppsTest {
    private val gta = JarnDockApp("com.rockstar.gta", "GTA San Andreas")
    private val balatro = JarnDockApp("com.playstack.balatro", "balatro")
    private val stardew = JarnDockApp("com.chucklefish.stardew", "Stardew Valley")

    private val members = MutableStateFlow(
        listOf(
            CollectionAppMember(1L, gta.packageName),
            CollectionAppMember(1L, balatro.packageName),
            CollectionAppMember(2L, gta.packageName),
        ),
    )
    private val installed = MutableStateFlow(snapshot(gta, balatro, stardew))
    private val apps = JarnCollectionApps(members, installed)

    @Test
    fun `only installed apps are listed and counted`() = runTest {
        installed.value = snapshot(gta, stardew)
        assertEquals(listOf(gta), apps.shown(1L).first().apps)
        assertEquals(mapOf(1L to 1, 2L to 1), apps.counts.first())
    }

    @Test
    fun `an uninstalled app comes back when it is reinstalled`() = runTest {
        installed.value = snapshot(stardew)
        assertTrue(apps.shown(1L).first().apps.isEmpty())
        assertTrue(apps.counts.first().isEmpty())

        installed.value = snapshot(gta, balatro, stardew)
        assertEquals(setOf(gta, balatro), apps.shown(1L).first().apps.toSet())
        assertEquals(mapOf(1L to 2, 2L to 1), apps.counts.first())
    }

    @Test
    fun `hidden apps are not listed or counted but are reported as hidden`() = runTest {
        installed.value = snapshot(gta, balatro, hidden = setOf(gta.packageName))
        val shown = apps.shown(1L).first()
        assertEquals(listOf(balatro), shown.apps)
        assertEquals(1, shown.hiddenCount)
        assertEquals(mapOf(1L to 1), apps.counts.first())
    }

    @Test
    fun `a hidden app marked shown when hidden is listed and counted only in that collection`() = runTest {
        members.value = listOf(
            CollectionAppMember(1L, gta.packageName, shownWhenHidden = true),
            CollectionAppMember(1L, balatro.packageName),
            CollectionAppMember(2L, gta.packageName),
        )
        installed.value = snapshot(gta, balatro, hidden = setOf(gta.packageName))

        val first = apps.shown(1L).first()
        assertEquals(listOf(gta, balatro), first.apps)
        assertEquals(0, first.hiddenCount)
        assertEquals(setOf(gta.packageName), first.shownWhenHidden)
        val second = apps.shown(2L).first()
        assertTrue(second.apps.isEmpty())
        assertEquals(listOf(gta), second.hidden)
        assertEquals(mapOf(1L to 2), apps.counts.first())
    }

    @Test
    fun `a mark on an app that is not hidden lists it as usual`() = runTest {
        members.value = listOf(CollectionAppMember(1L, gta.packageName, shownWhenHidden = true))
        val shown = apps.shown(1L).first()
        assertEquals(listOf(gta), shown.apps)
        assertTrue(shown.shownWhenHidden.isEmpty())
    }

    @Test
    fun `a removed member is no longer listed`() = runTest {
        members.value = members.value.filterNot { it == CollectionAppMember(1L, gta.packageName) }
        assertEquals(listOf(balatro), apps.shown(1L).first().apps)
    }

    @Test
    fun `installed apps are never read while no collection holds an app`() = runTest {
        var reads = 0
        val counted = JarnCollectionApps(MutableStateFlow(emptyList()), flow { reads++; emit(snapshot(gta)) })
        assertTrue(counted.counts.first().isEmpty())
        assertTrue(counted.shown(1L).first().apps.isEmpty())
        assertEquals(0, reads)
    }

    @Test
    fun `without an apps provider members list nothing`() = runTest {
        val none = JarnCollectionApps(members, installed = null)
        assertTrue(none.shown(1L).first().apps.isEmpty())
        assertTrue(none.counts.first().isEmpty())
    }

    @Test
    fun `a failing app list lists no apps instead of failing the collection`() = runTest {
        val failing = JarnCollectionApps(members, flow { throw IllegalStateException("boom") })
        assertTrue(failing.shown(1L).first().apps.isEmpty())
    }

    @Test
    fun `games and apps share one A to Z order by display name`() {
        val games = listOf(JarnLibraryGame("a", "snes", "Chrono Trigger"), JarnLibraryGame("z", "snes", "zelda"))
        val renamed = gta.copy(label = "Andreas")
        val items = jarnCollectionItems(games, listOf(stardew, renamed, balatro))
        assertEquals(
            listOf("Andreas", "balatro", "Chrono Trigger", "Stardew Valley", "zelda"),
            items.map { it.title },
        )
        assertEquals(JarnCollectionItem.App(renamed), items.first())
        assertEquals(JarnCollectionItem.Game(games.first()), items[2])
    }

    @Test
    fun `an app's item key can't match a game id`() {
        val item = JarnCollectionItem.App(gta)
        assertEquals(jarnCollectionAppKey(gta.packageName), item.key)
        assertFalse(item.key == gta.packageName)
    }

    @Test
    fun `the fake adds counts and removes apps next to games`() = runTest {
        val source = FakeJarnCollectionSource(listOf(JarnLibraryGame("c", "snes", "Chrono")), listOf(gta, balatro))
        val id = (source.createCollection("Mix") as CollectionNameResult.Saved).collectionId
        source.addToCollection(id, "c")
        assertTrue(source.addAppToCollection(id, gta.packageName))
        assertTrue(source.addAppToCollection(id, "com.not.installed"))

        assertEquals(listOf("Chrono", "GTA San Andreas"), source.observeCollectionItems(id).first().items.map { it.title })
        assertEquals(2, source.observeCollections().first().items.single().gameCount)
        assertEquals(setOf(id), source.observeAppCollections(gta.packageName).first())

        assertTrue(source.removeAppFromCollection(id, gta.packageName))
        assertFalse(source.removeAppFromCollection(id, gta.packageName))
        assertEquals(listOf("Chrono"), source.observeCollectionItems(id).first().items.map { it.title })
    }

    @Test
    fun `the empty source holds no apps`() = runTest {
        val empty = EmptyJarnCollectionSource
        assertFalse(empty.addAppToCollection(1L, gta.packageName))
        assertTrue(empty.observeCollectionItems(1L).first().items.isEmpty())
        assertTrue(empty.observeAppCollections(gta.packageName).first().isEmpty())
    }

    private fun snapshot(vararg apps: JarnDockApp, hidden: Set<String> = emptySet()) =
        JarnAppsSnapshot(apps = apps.toList(), pinned = emptyList(), hidden = hidden)
}
