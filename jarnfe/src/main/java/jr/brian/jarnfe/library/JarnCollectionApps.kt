package jr.brian.jarnfe.library

import jr.brian.frontend.library.collections.CollectionAppMember
import jr.brian.jarnfe.apps.JarnAppsSnapshot
import jr.brian.jarnfe.dock.JarnDockApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A collection's installed apps, after the user's hidden apps. [hiddenCount] is how many were hidden. */
internal data class JarnShownCollectionApps(val apps: List<JarnDockApp> = emptyList(), val hiddenCount: Int = 0)

/**
 * Which app members are listed: installed ones the user hasn't hidden, like a hidden game. An
 * uninstalled app stays a member and is listed again on reinstall. The installed apps are only
 * read while some collection holds an app, so a library of games alone never loads them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class JarnCollectionApps(
    private val members: Flow<List<CollectionAppMember>>,
    private val installed: Flow<JarnAppsSnapshot>?,
) {
    /** Listed apps per collection id. */
    val counts: Flow<Map<Long, Int>> = withInstalled(members) { list, snapshot ->
        val listed = snapshot.listedPackages()
        list.filter { it.packageName in listed }
            .distinct()
            .groupingBy { it.collectionId }
            .eachCount()
    }

    fun shown(collectionId: Long): Flow<JarnShownCollectionApps> {
        val packages = members
            .map { list -> list.filter { it.collectionId == collectionId }.map { it.packageName }.toSet() }
            .distinctUntilChanged()
        return withInstalled(packages) { held, snapshot -> snapshot.appsIn(held) }
    }

    private fun <M : Collection<*>, T> withInstalled(
        source: Flow<M>,
        transform: (M, JarnAppsSnapshot) -> T,
    ): Flow<T> = source.flatMapLatest { held ->
        if (held.isEmpty() || installed == null) {
            flowOf(transform(held, NoApps))
        } else {
            installed.catch { emit(NoApps) }.map { transform(held, it) }
        }
    }.distinctUntilChanged()
}

private val NoApps = JarnAppsSnapshot(apps = emptyList(), pinned = emptyList(), hidden = emptySet())

private fun JarnAppsSnapshot.listedPackages(): Set<String> = apps.mapTo(HashSet()) { it.packageName } - hidden

private fun JarnAppsSnapshot.appsIn(packages: Set<String>): JarnShownCollectionApps {
    val held = apps.filter { it.packageName in packages }.distinctBy { it.packageName }
    val (hiddenApps, shownApps) = held.partition { it.packageName in hidden }
    return JarnShownCollectionApps(shownApps, hiddenApps.size)
}
