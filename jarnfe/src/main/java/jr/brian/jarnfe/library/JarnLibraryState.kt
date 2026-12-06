package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.jarnfe.R
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.session.StageRoute

sealed interface LibrarySelection {
    data object None : LibrarySelection
    data class System(val system: JarnLibrarySystem) : LibrarySelection
    /** [resume] is the Continue playing card, shown on Now as a Resume poster. */
    data class Game(val game: JarnLibraryGame, val resume: Boolean = false) : LibrarySelection
    data class Collection(val collection: JarnCollection) : LibrarySelection
    /** An installed app inside an open collection. */
    data class App(val app: JarnDockApp) : LibrarySelection
}

sealed interface LibraryHero {
    data class ContinuePlaying(val game: JarnLibraryGame) : LibraryHero
    data class FocusedSystem(val system: JarnLibrarySystem) : LibraryHero
}

internal const val ALSO_RECENT_COUNT = 4

/** What A does right now, so a hint is only declared when the press has an effect. */
enum class LibraryConfirm { Open, Play, Generic, None }

data class JarnLibraryState(
    val systems: JarnLibraryFeed<JarnLibrarySystem> = JarnLibraryFeed(),
    val favorites: JarnLibraryFeed<JarnLibraryGame> = JarnLibraryFeed(),
    val recent: JarnLibraryFeed<JarnLibraryGame> = JarnLibraryFeed(),
    val allGames: JarnLibraryFeed<JarnLibraryGame> = JarnLibraryFeed(),
    val gamesBySystem: Map<String, JarnLibraryFeed<JarnLibraryGame>> = emptyMap(),
    val openSystemId: String? = null,
    val focusedSystemId: String? = null,
    val focusedFavoriteId: String? = null,
    val focusedRecentId: String? = null,
    val focusedAllGameId: String? = null,
    val focusedGameBySystem: Map<String, String> = emptyMap(),
    val searchSelection: LibrarySelection = LibrarySelection.None,
    val collections: JarnLibraryFeed<JarnCollection> = JarnLibraryFeed(),
    val focusedCollectionId: Long? = null,
    val openCollectionId: Long? = null,
    val itemsByCollection: Map<Long, JarnLibraryFeed<JarnCollectionItem>> = emptyMap(),
    /** The focused [JarnCollectionItem.key] per collection. */
    val focusedItemByCollection: Map<Long, String> = emptyMap(),
    /**
     * The focused game while the Systems tab shows Lanes, which browses games in place of systems.
     * Null in every other layout, so the tab selects and opens systems as usual.
     */
    val focusedLaneGame: JarnLibraryGame? = null,
    /**
     * The Systems tab shows the player's collections after the systems: "Show collections in
     * Systems" is on and the layout draws them. Set by the tab (see [JarnLibraryStore.showCollectionsInSystems]).
     */
    val collectionsInSystems: Boolean = false,
    /** A collection, [focusedCollectionId], holds focus on the Systems tab in place of a system. */
    val systemsCollectionFocused: Boolean = false,
) {
    /** The collections the Systems tab shows after its systems. None while it has no systems to follow. */
    val systemsTabCollections: List<JarnCollection>
        get() = if (collectionsInSystems && systems.items.isNotEmpty()) collections.items else emptyList()

    /** The collection focused on the Systems tab, or null while a system is. */
    val focusedSystemsCollection: JarnCollection?
        get() = if (systemsCollectionFocused) systemsTabCollections.firstOrNull { it.id == focusedCollectionId } else null

    /** The focused tile's key on the Systems tab (see [LibrarySystemsEntry.key]). */
    val focusedSystemsKey: String?
        get() = focusedSystemsCollection?.let { collectionAnchorKey(it.id) } ?: focusedSystem?.id

    val focusedCollection: JarnCollection?
        get() = collections.items.firstOrNull { it.id == focusedCollectionId } ?: collections.items.firstOrNull()

    val openCollection: JarnCollection?
        get() = collections.items.firstOrNull { it.id == openCollectionId }

    val openCollectionItems: JarnLibraryFeed<JarnCollectionItem>
        get() = openCollectionId?.let(itemsByCollection::get) ?: JarnLibraryFeed()

    val focusedCollectionItem: JarnCollectionItem?
        get() {
            val items = openCollectionItems.items
            val focusedKey = openCollectionId?.let(focusedItemByCollection::get)
            return items.firstOrNull { it.key == focusedKey } ?: items.firstOrNull()
        }

    val focusedSystem: JarnLibrarySystem?
        get() = systems.items.firstOrNull { it.id == focusedSystemId } ?: systems.items.firstOrNull()

    val openSystem: JarnLibrarySystem?
        get() = systems.items.firstOrNull { it.id == openSystemId }

    val openGames: JarnLibraryFeed<JarnLibraryGame>
        get() = openSystemId?.let(gamesBySystem::get) ?: JarnLibraryFeed()

    val focusedOpenGame: JarnLibraryGame?
        get() {
            val games = openGames.items
            val focusedId = openSystemId?.let(focusedGameBySystem::get)
            return games.firstOrNull { it.id == focusedId } ?: games.firstOrNull()
        }

    val focusedFavorite: JarnLibraryGame?
        get() = favorites.items.firstOrNull { it.id == focusedFavoriteId } ?: favorites.items.firstOrNull()

    val focusedRecent: JarnLibraryGame?
        get() = recent.items.firstOrNull { it.id == focusedRecentId } ?: recent.items.firstOrNull()

    val focusedAllGame: JarnLibraryGame?
        get() = allGames.items.firstOrNull { it.id == focusedAllGameId } ?: allGames.items.firstOrNull()

    val hero: LibraryHero?
        get() = recent.items.firstOrNull()?.let(LibraryHero::ContinuePlaying)
            ?: focusedSystem?.let(LibraryHero::FocusedSystem)

    /** [hero] as the systems header shows it at [size]: Compact only has a strip for a played game, Off has none. */
    fun heroFor(size: JarnContinuePlaying): LibraryHero? = when (size) {
        JarnContinuePlaying.Large -> hero
        JarnContinuePlaying.Compact -> hero as? LibraryHero.ContinuePlaying
        JarnContinuePlaying.Off -> null
    }

    /** The Continue Playing game while its banner has focus on the Library's Systems tab. */
    fun resumeSelection(route: StageRoute, section: LibrarySection, heroFocused: Boolean): LibrarySelection? {
        if (!heroFocused || route != StageRoute.Library || section != LibrarySection.Systems) return null
        val game = (hero as? LibraryHero.ContinuePlaying)?.game ?: return null
        return LibrarySelection.Game(game, resume = true)
    }

    /** The next recent games after the Continue playing one, newest first, without [missing] ones. */
    fun alsoRecent(missing: Set<String> = emptySet(), limit: Int = ALSO_RECENT_COUNT): List<JarnLibraryGame> =
        recent.items.drop(1).filterNot { it.id in missing }.take(limit)

    fun selection(route: StageRoute, section: LibrarySection): LibrarySelection = when (route) {
        StageRoute.Library -> when (section) {
            LibrarySection.Systems ->
                focusedLaneGame?.asSelection() ?: focusedSystemsCollection?.asSelection() ?: focusedSystem.asSelection()
            LibrarySection.AllGames -> focusedAllGame.asSelection()
            LibrarySection.Favorites -> focusedFavorite.asSelection()
            LibrarySection.Recent -> focusedRecent.asSelection()
            LibrarySection.Collections -> focusedCollection.asSelection()
        }
        StageRoute.GameList -> focusedOpenGame?.let(LibrarySelection::Game) ?: openSystem.asSelection()
        StageRoute.Collection -> focusedCollectionItem?.asSelection() ?: openCollection.asSelection()
        StageRoute.Settings, StageRoute.Systems, StageRoute.ThemeEditor -> LibrarySelection.None
        StageRoute.Search -> searchSelection
    }

    fun confirmFor(route: StageRoute, section: LibrarySection, canPlay: Boolean): LibraryConfirm {
        val play = if (canPlay) LibraryConfirm.Play else LibraryConfirm.None
        return when (route) {
            StageRoute.Settings -> LibraryConfirm.Generic
            StageRoute.Search -> when (searchSelection) {
                LibrarySelection.None -> LibraryConfirm.None
                is LibrarySelection.System, is LibrarySelection.Collection, is LibrarySelection.App -> LibraryConfirm.Open
                is LibrarySelection.Game -> play
            }
            StageRoute.Systems, StageRoute.ThemeEditor -> LibraryConfirm.None
            StageRoute.GameList -> openGames.listConfirm(play)
            StageRoute.Collection ->
                openCollectionItems.listConfirm(if (focusedCollectionItem is JarnCollectionItem.App) LibraryConfirm.Open else play)
            StageRoute.Library -> when (section) {
                LibrarySection.Systems -> when {
                    focusedLaneGame != null -> systems.confirm(play)
                    focusedSystemsCollection != null -> LibraryConfirm.Open
                    else -> systems.confirm(LibraryConfirm.Open)
                }
                LibrarySection.AllGames -> allGames.confirm(play)
                LibrarySection.Favorites -> favorites.confirm(play)
                LibrarySection.Recent -> recent.confirm(play)
                LibrarySection.Collections -> collections.confirm(LibraryConfirm.Open)
            }
        }
    }

    /** True when the game list has lost its system, for example after a restore or a rescan. */
    fun gameListIsOrphaned(route: StageRoute): Boolean = when (route) {
        StageRoute.GameList -> openSystemId == null || (systems.status == JarnLibraryStatus.Ready && openSystem == null)
        StageRoute.Collection ->
            openCollectionId == null || (collections.status == JarnLibraryStatus.Ready && openCollection == null)
        else -> false
    }

    fun openCollection(collectionId: Long): JarnLibraryState =
        copy(openCollectionId = collectionId, focusedCollectionId = collectionId)

    /** Stops at the first and last collection, like stepping systems. */
    fun stepOpenCollection(delta: Int): JarnLibraryState {
        val items = collections.items
        val current = items.indexOfFirst { it.id == openCollectionId }
        if (current < 0) return this
        return openCollection(items[(current + delta).coerceIn(items.indices)].id)
    }

    fun focusCollection(collectionId: Long): JarnLibraryState = copy(focusedCollectionId = collectionId)

    fun focusCollectionItem(key: String): JarnLibraryState {
        val collectionId = openCollectionId ?: return this
        return copy(focusedItemByCollection = focusedItemByCollection + (collectionId to key))
    }

    /** Focus moves off [key] in the open collection onto the item that takes its place, before it leaves. */
    fun focusAfterRemovingFromCollection(key: String): JarnLibraryState {
        val neighbour = neighbourOf(openCollectionItems.items.map { it.key }, key) ?: return this
        return focusCollectionItem(neighbour)
    }

    /**
     * A collection's new items. When the focused one is gone, as after a remove or a hide, focus
     * takes the item that took its place so the grid never jumps back to the first tile.
     */
    fun withCollectionItems(collectionId: Long, feed: JarnLibraryFeed<JarnCollectionItem>): JarnLibraryState {
        val keys = feed.items.mapTo(HashSet()) { it.key }
        val focused = focusedItemByCollection[collectionId]
        val previous = itemsByCollection[collectionId]?.items.orEmpty()
        val replacement = focused?.takeIf { it !in keys }?.let { gone ->
            val index = previous.indexOfFirst { it.key == gone }
            previous.drop(index + 1).firstOrNull { it.key in keys }?.key
                ?: previous.take(index.coerceAtLeast(0)).lastOrNull { it.key in keys }?.key
        }
        return copy(
            itemsByCollection = itemsByCollection + (collectionId to feed),
            focusedItemByCollection = replacement?.let { focusedItemByCollection + (collectionId to it) }
                ?: focusedItemByCollection,
        )
    }

    fun openSystem(systemId: String): JarnLibraryState =
        copy(openSystemId = systemId, focusedSystemId = systemId, systemsCollectionFocused = false)

    /**
     * Stops at the first and last system, matching how every other shoulder tab behaves. Collections
     * shown on the Systems tab are never stepped to.
     */
    fun stepOpenSystem(delta: Int): JarnLibraryState {
        val items = systems.items
        val current = items.indexOfFirst { it.id == openSystemId }
        if (current < 0) return this
        return openSystem(items[(current + delta).coerceIn(items.indices)].id)
    }

    fun focusSystem(systemId: String): JarnLibraryState = copy(focusedSystemId = systemId, systemsCollectionFocused = false)

    /** Focus on the Systems tab moved to [key], a system's or a collection's (see [LibrarySystemsEntry.key]). */
    fun focusSystemsEntry(key: String): JarnLibraryState {
        val collectionId = collectionIdOfKey(key) ?: return focusSystem(key)
        return copy(focusedCollectionId = collectionId, systemsCollectionFocused = true)
    }

    fun withCollectionsInSystems(show: Boolean): JarnLibraryState =
        if (show == collectionsInSystems) this else copy(collectionsInSystems = show)

    /**
     * Lanes focused [game]: the lane remembers it (Recent by its own focus, a system lane by the
     * same per-system memory the game list uses) and its system becomes the focused one.
     */
    fun focusLaneGame(game: JarnLibraryGame, recentLane: Boolean): JarnLibraryState = if (recentLane) {
        copy(focusedLaneGame = game, focusedRecentId = game.id)
    } else {
        copy(
            focusedLaneGame = game,
            focusedSystemId = game.systemId,
            systemsCollectionFocused = false,
            focusedGameBySystem = focusedGameBySystem + (game.systemId to game.id),
        )
    }

    /** Lanes left the Systems tab, so it selects systems again. */
    fun clearLaneFocus(): JarnLibraryState = if (focusedLaneGame == null) this else copy(focusedLaneGame = null)

    fun focusFavorite(gameId: String): JarnLibraryState = copy(focusedFavoriteId = gameId)

    fun focusRecent(gameId: String): JarnLibraryState = copy(focusedRecentId = gameId)

    fun focusAllGame(gameId: String): JarnLibraryState = copy(focusedAllGameId = gameId)

    fun focusSearchResult(selection: LibrarySelection): JarnLibraryState =
        copy(searchSelection = selection)

    /**
     * Moves every list's focus off [gameId] onto the game that takes its place, or the one before it
     * when it was last, so the shelf keeps a usable focus once the game is hidden.
     */
    fun focusAfterHiding(gameId: String): JarnLibraryState = copy(
        focusedGameBySystem = focusedGameBySystem + gamesBySystem.mapNotNull { (systemId, feed) ->
            neighbourOf(feed.items.map { it.id }, gameId)?.let { systemId to it }
        },
        focusedFavoriteId = neighbourOf(favorites.items.map { it.id }, gameId) ?: focusedFavoriteId,
        focusedRecentId = neighbourOf(recent.items.map { it.id }, gameId) ?: focusedRecentId,
        focusedAllGameId = neighbourOf(allGames.items.map { it.id }, gameId) ?: focusedAllGameId,
        focusedItemByCollection = focusedItemByCollection + itemsByCollection.mapNotNull { (collectionId, feed) ->
            neighbourOf(feed.items.map { it.key }, gameId)?.let { collectionId to it }
        },
    )

    fun focusOpenGame(gameId: String): JarnLibraryState {
        val systemId = openSystemId ?: return this
        return copy(focusedGameBySystem = focusedGameBySystem + (systemId to gameId))
    }

    private fun JarnLibraryFeed<*>.confirm(whenPopulated: LibraryConfirm): LibraryConfirm = when {
        items.isNotEmpty() -> whenPopulated
        status is JarnLibraryStatus.Loading -> LibraryConfirm.None
        else -> LibraryConfirm.Generic
    }

    private fun JarnLibraryFeed<*>.listConfirm(play: LibraryConfirm): LibraryConfirm = when {
        items.isNotEmpty() -> play
        status == JarnLibraryStatus.Unavailable -> LibraryConfirm.Generic
        else -> LibraryConfirm.None
    }

    private fun JarnCollection?.asSelection(): LibrarySelection =
        this?.let(LibrarySelection::Collection) ?: LibrarySelection.None

    private fun JarnLibrarySystem?.asSelection(): LibrarySelection =
        this?.let(LibrarySelection::System) ?: LibrarySelection.None

    private fun JarnLibraryGame?.asSelection(): LibrarySelection =
        this?.let(LibrarySelection::Game) ?: LibrarySelection.None

    private fun JarnCollectionItem.asSelection(): LibrarySelection = when (this) {
        is JarnCollectionItem.Game -> LibrarySelection.Game(game)
        is JarnCollectionItem.App -> LibrarySelection.App(app)
    }
}

internal data class LibraryMetadataField(@param:StringRes val labelRes: Int, val value: String)

/** Only fields that hold a real value, so the Deck never shows an empty row. */
internal fun JarnGameMetadata.textFields(): List<LibraryMetadataField> = listOf(
    R.string.jarnfe_library_meta_developer to developer,
    R.string.jarnfe_library_meta_publisher to publisher,
    R.string.jarnfe_library_meta_genre to genre,
    R.string.jarnfe_library_meta_released to releaseDate,
    R.string.jarnfe_library_meta_players to players,
    R.string.jarnfe_library_meta_rating to rating,
).mapNotNull { (labelRes, value) ->
    value?.trim()?.takeIf { it.isNotEmpty() }?.let { LibraryMetadataField(labelRes, it) }
}

/** The id that takes [removedId]'s place in [ids], or the one before it when it was last. */
internal fun neighbourOf(ids: List<String>, removedId: String): String? {
    val index = ids.indexOf(removedId)
    if (index < 0) return null
    return ids.getOrNull(index + 1) ?: ids.getOrNull(index - 1)
}
