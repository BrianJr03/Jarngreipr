package jr.brian.home.data

import android.net.Uri
import android.provider.DocumentsContract
import jr.brian.frontend.library.migrate.EsdeLegacyPrefs
import jr.brian.frontend.library.setup.LibraryFolderForgetter
import jr.brian.home.esde.data.ESDEPreferencesManager
import jr.brian.home.esde.data.clearSafTreeUri
import jr.brian.home.esde.data.removeRomsPath
import jr.brian.home.esde.data.removeSystemFolderMapping
import jr.brian.home.esde.util.documentIdToStoragePath
import javax.inject.Inject
import javax.inject.Singleton

private const val CONTENT_PREFIX = "content://"
private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

/**
 * Forgets a folder removed in Jarn FE's Library settings, so it leaves Classic
 * too and [SourcesSyncService] or the library migration never add it back.
 * SAF trees go first because clearing them doesn't update the observed state,
 * so the sync never sees a half-cleared folder.
 */
@Singleton
class LibraryFolderPrefsCleanup @Inject constructor(
    private val esdePrefs: ESDEPreferencesManager,
    private val legacyPrefs: EsdeLegacyPrefs,
) : LibraryFolderForgetter {

    override fun forget(treeUris: Set<String>, location: String?) {
        val matches = { entry: String -> isRemovedFolder(entry, treeUris, location, ::entryLocation) }
        legacyPrefs.safTreeUris()
            .filterValues(matches)
            .keys
            .forEach(esdePrefs::clearSafTreeUri)
        val state = esdePrefs.state.value
        state.systemFolderMappings
            .filter { matches(it.treeUri) }
            .forEach(esdePrefs::removeSystemFolderMapping)
        state.romsPaths.filter(matches).forEach(esdePrefs::removeRomsPath)
    }

    private fun entryLocation(entry: String): String? {
        if (!entry.startsWith(CONTENT_PREFIX)) return entry.trimEnd('/')
        val uri = runCatching { Uri.parse(entry) }.getOrNull() ?: return null
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) return null
        return runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            ?.let(::documentIdToStoragePath)
            ?.trimEnd('/')
    }
}

/** True for one of [treeUris], or another form of the same folder at [location]. */
internal fun isRemovedFolder(
    entry: String,
    treeUris: Set<String>,
    location: String?,
    entryLocation: (String) -> String?,
): Boolean = entry in treeUris || (location != null && entryLocation(entry) == location)
