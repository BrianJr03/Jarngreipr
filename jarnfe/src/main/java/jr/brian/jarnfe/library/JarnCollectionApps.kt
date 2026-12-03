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

/**
 * A collection's installed apps. [apps] are listed, [hidden] are kept out by the user's hidden apps,
 * and [shownWhenHidden] are the listed packages that are only there because they are marked so.
 */
internal data class JarnShownCollectionApps(
    val apps: List<JarnDockApp> = emptyList(),
    val hidden: List<JarnDockApp> = emptyList(),
    val shownWhenHidden: Set<String> = emptySet(),
) {
    val hiddenCount: Int get() = hidden.size
}

/**
 * Which app members are listed: installed ones the user hasn't hidden, like a hidden game, plus
 * hidden ones marked to show in that collection. The mark never unhides the app anywhere else. An
 * uninstalled app stays a member and is listed again on reinstall. The installed apps are only
 * read while some collection holds an app, so a library of games alone never loads them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class JarnCollectionApps(
    private val members: Flow<List<CollectionAppMember>>,
    private val installed: Flow<JarnAppsSnapshot>?,
) {
    /** Listed apps per collection id. */
    val counts: Flow<Map<Long, Int>> = withInstalled(members, List<*>::isEmpty) { list, snapshot ->
        val installedPackages = snapshot.apps.mapTo(HashSet()) { it.packageName }
        list.filter { it.packageName in installedPackages && (it.shownWhenHidden || it.packageName !in snapshot.hidden) }
            .distinctBy { it.collectionId to it.packageName }
            .groupingBy { it.collectionId }
            .eachCount()
    }

    fun shown(collectionId: Long): Flow<JarnShownCollectionApps> {
        val marks = members
            .map { list -> list.filter { it.collectionId == collectionId }.associate { it.packageName to it.shownWhenHidden } }
            .distinctUntilChanged()
        return withInstalled(marks, Map<*, *>::isEmpty) { held, snapshot -> snapshot.appsIn(held) }
    }

    private fun <M, T> withInstalled(
        source: Flow<M>,
        isEmpty: (M) -> Boolean,
        transform: (M, JarnAppsSnapshot) -> T,
    ): Flow<T> = source.flatMapLatest { held ->
        if (isEmpty(held) || installed == null) {
            flowOf(transform(held, NoApps))
        } else {
            installed.catch { emit(NoApps) }.map { transform(held, it) }
        }
    }.distinctUntilChanged()
}

private val NoApps = JarnAppsSnapshot(apps = emptyList(), pinned = emptyList(), hidden = emptySet())

/** [marks] maps each member's package name to whether it is marked shown when hidden. */
private fun JarnAppsSnapshot.appsIn(marks: Map<String, Boolean>): JarnShownCollectionApps {
    val held = apps.filter { it.packageName in marks }.distinctBy { it.packageName }
    val (shownHere, stillHidden) = held.filter { it.packageName in hidden }.partition { marks[it.packageName] == true }
    return JarnShownCollectionApps(
        apps = held - stillHidden.toSet(),
        hidden = stillHidden,
        shownWhenHidden = shownHere.mapTo(HashSet()) { it.packageName },
    )
}
