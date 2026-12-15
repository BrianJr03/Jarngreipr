package jr.brian.frontend.library.migrate

import jr.brian.frontend.library.collections.COLLECTION_NAME_MAX_LENGTH

private const val CUSTOM_PREFIX = "custom-"
private const val CFG_SUFFIX = ".cfg"
private const val ROMPATH_TOKEN = "%ROMPATH%"
private const val BOM = "\uFEFF"
private const val SDCARD = "/sdcard"
private const val INTERNAL_STORAGE = "/storage/emulated/0"

/** One line of an ES-DE custom collection, as written. */
internal sealed interface EsdeCollectionEntry {
    /** `%ROMPATH%/<folder>/<relativePath>`: a game under ES-DE's ROMs folder. */
    data class RomPath(val folder: String, val relativePath: String) : EsdeCollectionEntry

    /** A game outside ES-DE's ROMs folder, saved by its full path. */
    data class Absolute(val path: String) : EsdeCollectionEntry

    /** Neither form, so no game can be found for it. */
    data class Unknown(val line: String) : EsdeCollectionEntry
}

/** A collection member: the game's system and its path relative to the system folder. */
internal data class EsdeCollectionKey(val systemId: String, val relativePath: String)

/** A folder games live under: a folder of system folders, or one system's folder when [systemId] is set. */
internal data class EsdeRomRoot(val path: String, val systemId: String? = null)

/**
 * The collection name in an ES-DE file name: `custom-RPGs.cfg` is "RPGs". Null for any other file
 * or a blank name. Cut to the longest name Jarn saves.
 */
internal fun esdeCollectionName(fileName: String): String? {
    if (!fileName.startsWith(CUSTOM_PREFIX) || !fileName.endsWith(CFG_SUFFIX, ignoreCase = true)) return null
    val name = fileName.removePrefix(CUSTOM_PREFIX).dropLast(CFG_SUFFIX.length).trim()
    return name.take(COLLECTION_NAME_MAX_LENGTH).trim().ifEmpty { null }
}

/**
 * One entry per game line, in file order, each once. ES-DE writes `%ROMPATH%/<system>/<path>` for a
 * game under its ROMs folder and the full path for any other. Blank lines, a BOM, Windows line ends
 * and backslashes are all accepted.
 */
internal fun parseEsdeCollection(text: String): List<EsdeCollectionEntry> =
    text.removePrefix(BOM).lineSequence()
        .map { it.trim().replace('\\', '/') }
        .filter { it.isNotEmpty() }
        .map(::entryFor)
        .distinct()
        .toList()

private fun entryFor(line: String): EsdeCollectionEntry {
    if (line.startsWith(ROMPATH_TOKEN, ignoreCase = true)) {
        val path = cleanPath(line.drop(ROMPATH_TOKEN.length)).trimStart('/')
        val folder = path.substringBefore('/', "")
        val relativePath = path.substringAfter('/', "")
        return if (folder.isEmpty() || relativePath.isEmpty()) {
            EsdeCollectionEntry.Unknown(line)
        } else {
            EsdeCollectionEntry.RomPath(folder, relativePath)
        }
    }
    if (line.startsWith("/")) return EsdeCollectionEntry.Absolute(storagePath(cleanPath(line)))
    return EsdeCollectionEntry.Unknown(line)
}

/** The full path ES-DE would open for [entry] with its ROMs folder at [romDir]. Null when unknown. */
internal fun esdeEntryPath(entry: EsdeCollectionEntry, romDir: String?): String? = when (entry) {
    is EsdeCollectionEntry.RomPath -> romDir?.let { "${it.trimEnd('/')}/${entry.folder}/${entry.relativePath}" }
    is EsdeCollectionEntry.Absolute -> entry.path
    is EsdeCollectionEntry.Unknown -> null
}

/**
 * The games [entry] could be, best first, by system and relative path. A `%ROMPATH%` line maps its
 * folder through [systemFor], the way gamelist folders do. A full path is matched against each root
 * it is inside: a system's own folder names the system, and a folder of systems takes the first
 * folder under it.
 */
internal fun esdeCollectionCandidates(
    entry: EsdeCollectionEntry,
    roots: List<EsdeRomRoot>,
    systemFor: (String) -> String?,
): List<EsdeCollectionKey> = when (entry) {
    is EsdeCollectionEntry.RomPath -> listOfNotNull(systemFor(entry.folder)?.let { EsdeCollectionKey(it, entry.relativePath) })
    is EsdeCollectionEntry.Absolute -> roots.mapNotNull { keyUnder(it, entry.path, systemFor) }.distinct()
    is EsdeCollectionEntry.Unknown -> emptyList()
}

private fun keyUnder(root: EsdeRomRoot, path: String, systemFor: (String) -> String?): EsdeCollectionKey? {
    val base = storagePath(cleanPath(root.path)).trimEnd('/')
    if (base.isEmpty() || !path.startsWith("$base/")) return null
    val rest = path.removePrefix("$base/")
    root.systemId?.let { return EsdeCollectionKey(it, rest) }
    val folder = rest.substringBefore('/', "")
    val relativePath = rest.substringAfter('/', "")
    if (folder.isEmpty() || relativePath.isEmpty()) return null
    return systemFor(folder)?.let { EsdeCollectionKey(it, relativePath) }
}

private fun cleanPath(path: String): String = path.replace(Regex("/{2,}"), "/").removeSuffix("/")

/** `/sdcard` is internal storage, which the library names by its full path. */
private fun storagePath(path: String): String = when {
    path == SDCARD -> INTERNAL_STORAGE
    path.startsWith("$SDCARD/") -> INTERNAL_STORAGE + path.removePrefix(SDCARD)
    else -> path
}
