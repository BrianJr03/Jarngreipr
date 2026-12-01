package jr.brian.frontend.library.scan

import jr.brian.frontend.library.systems.SystemDef
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared scan filters. Both [FastWalkScanner] (file-system) and the SAF
 * tree scanner apply the same rules so switching between storage
 * backends never changes what counts as a ROM.
 *
 * These values are deliberately a direct port of the equivalents in
 * `:app`'s `RomScanner` — the Phase 2+ engine should see the same
 * library the user sees today once Phase 3 flips the UI across.
 */
internal object ScanRules {

    /** Filenames and directories we always skip because they are never a ROM. */
    val SKIPPED_NAMES: Set<String> = setOf("media", ".DS_Store", "systeminfo.txt")

    /**
     * Extensions the scanner never treats as a ROM even if a system
     * claims them. Save-state files, scraper media sidecars, parse
     * output — anything that lives next to a ROM but is not itself one.
     */
    val ALWAYS_SKIPPED_EXTENSIONS: Set<String> = setOf(
        "txt", "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg",
        "sav", "srm", "state", "auto", "sram", "rtc", "dsv",
        "xml", "cfg", "ini", "log", "bak",
    )

    /** Depth bound on the recursive walk. Real ROM libraries rarely nest deeper than this. */
    const val WALK_MAX_DEPTH: Int = 6

    /**
     * Should the scanner descend into [name]? Hidden entries, SKIPPED_NAMES,
     * and the media directory are all pruned here.
     */
    fun shouldDescend(name: String): Boolean =
        !name.startsWith(".") && name !in SKIPPED_NAMES

    /**
     * Can a successful listing of [path] be trusted to show every file?
     * Shared storage without all-files access hides non-media files
     * while still listing normally, so ROMs would look deleted.
     */
    fun isListingTrusted(path: String, hasAllFilesAccess: () -> Boolean): Boolean =
        SHARED_STORAGE_PREFIXES.none { path.startsWith(it) } || hasAllFilesAccess()

    private val SHARED_STORAGE_PREFIXES = listOf("/storage/", "/sdcard", "/mnt/")

    /**
     * Does [fileName] match an extension this system accepts? Returns false
     * for empty extensions, for globally-skipped extensions, and when the
     * extension isn't in [extensions].
     */
    fun matchesExtension(fileName: String, extensions: Set<String>): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return false
        if (ext in ALWAYS_SKIPPED_EXTENSIONS) return false
        return ext in extensions
    }

    /** Is [name] a game of [def]: a matching extension and not an update or DLC? */
    fun isRom(name: String, def: SystemDef): Boolean =
        matchesExtension(name, def.extensions) && !isUpdateOrDlc(name, def)

    /**
     * Does [name] carry an update/DLC tag (any system) or match one of
     * [SystemDef.skipNamePatterns]? An untagged name is always a game.
     */
    fun isUpdateOrDlc(name: String, def: SystemDef): Boolean =
        UPDATE_DLC_TAG.containsMatchIn(name) ||
            def.skipNamePatterns.any { compiled(it)?.containsMatchIn(name) == true }

    /**
     * A bracketed tag that is only the keyword, or the keyword and a
     * version: `(Update)`, `(Update v1.2)`, `[UPD]`, `[DLC]`, `(Patch 1.01)`.
     * Never a bare word ("Patch Quest") or a longer tag ("(DLC Pack)",
     * "(Patch by X)"), so a renamed or hacked game is never hidden.
     */
    val UPDATE_DLC_TAG: Regex = Regex(
        """[(\[]\s*(?:update|upd|dlc|patch)(?:\s+v?\d[\w.]*)?\s*[)\]]""",
        RegexOption.IGNORE_CASE,
    )

    private val patternCache = ConcurrentHashMap<String, Result<Regex>>()

    /** A catalog pattern that fails to compile matches nothing rather than failing the scan. */
    private fun compiled(pattern: String): Regex? =
        patternCache.getOrPut(pattern) {
            runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }
        }.getOrNull()
}
