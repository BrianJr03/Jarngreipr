package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeView
import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.themes.JarnThemeEntry

/**
 * One tile on the Systems tab: a system, or with "Show collections in Systems" on, one of the
 * player's collections after them. [key] is the tile's focus key.
 */
@Immutable
internal sealed interface LibrarySystemsEntry {
    val key: String
    val title: String
    val gameCount: Int

    data class System(val system: JarnLibrarySystem) : LibrarySystemsEntry {
        override val key: String get() = system.id
        override val title: String get() = system.title
        override val gameCount: Int get() = system.gameCount
    }

    /** Keyed apart from system ids (see [collectionAnchorKey]). */
    data class Collection(val collection: JarnCollection) : LibrarySystemsEntry {
        override val key: String get() = collectionAnchorKey(collection.id).orEmpty()
        override val title: String get() = collection.name
        override val gameCount: Int get() = collection.gameCount
    }
}

/** Every system, then [JarnLibraryState.systemsTabCollections] in the player's order. */
internal fun JarnLibraryState.systemsTabEntries(): List<LibrarySystemsEntry> =
    systems.items.map(LibrarySystemsEntry::System) + systemsTabCollections.map(LibrarySystemsEntry::Collection)

/** The systems feed carrying [entries], so loading, empty and unavailable read as they always have. */
internal fun JarnLibraryState.systemsTabFeed(entries: List<LibrarySystemsEntry>): JarnLibraryFeed<LibrarySystemsEntry> =
    JarnLibraryFeed(items = entries, status = systems.status, hiddenCount = systems.hiddenCount)

/** The collection id in a Systems tab [key], or null for a system's. */
internal fun collectionIdOfKey(key: String): Long? =
    key.substringAfter(':', "").toLongOrNull()?.takeIf { collectionAnchorKey(it) == key }

/** The tile an open list grows from on [section], and shrinks back into. */
internal fun JarnLibraryState.libraryDepthAnchor(section: LibrarySection): String? = when {
    section == LibrarySection.Collections -> collectionAnchorKey(openCollectionId)
    section == LibrarySection.Systems && focusedSystemsCollection != null -> collectionAnchorKey(openCollectionId)
    else -> openSystemId
}

/** What a Stacks spine reads for [item]: a Systems tab tile's own system or collection. */
internal fun stacksSubject(item: Any): Any = when (item) {
    is LibrarySystemsEntry.System -> item.system
    is LibrarySystemsEntry.Collection -> item.collection
    else -> item
}

/** v1 leaves collections out of Lanes and of layouts imported from ES-DE. */
internal val JarnThemeEntry.drawsCollectionsInSystems: Boolean
    get() = !fromEsde && viewSpec(ThemeView.Systems)?.primary !is ThemePrimary.Lanes
