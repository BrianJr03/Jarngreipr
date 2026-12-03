package jr.brian.frontend.library.collections

/**
 * The system id an installed app is stored under as a collection member, with its package name as
 * the path. Scanned games only take the shipped catalog's ids, none of which start with `@`.
 */
const val COLLECTION_APP_SYSTEM_ID = "@app"

/**
 * An installed app in a collection, kept while it is uninstalled so it comes back on reinstall.
 * [shownWhenHidden] lists it in this collection while it is hidden on Classic's pages.
 */
data class CollectionAppMember(val collectionId: Long, val packageName: String, val shownWhenHidden: Boolean = false)
