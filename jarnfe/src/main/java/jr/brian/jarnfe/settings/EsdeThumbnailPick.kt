package jr.brian.jarnfe.settings

import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeView
import jr.brian.jarnfe.library.JarnLibrarySystem
import jr.brian.jarnfe.themekit.themeFile
import jr.brian.jarnfe.themes.JarnThemeEntry
import java.io.File

/** One system as an imported theme draws it: its background and its logo, from the theme's own files. */
internal data class EsdeThumbnailArt(val background: String?, val logo: String?)

/**
 * An imported theme's own files that a card can show: each system's art by system id, and the
 * full-screen picture its Systems view draws for every system ([defaultArt]).
 */
internal data class EsdeThemeArt(val id: String, val systems: Map<String, EsdeThumbnailArt>, val defaultArt: String?) {
    val files: List<String> get() = systems.values.flatMap { listOfNotNull(it.background, it.logo) }

    fun complete(system: String): Boolean = systems[system]?.let { it.background != null && it.logo != null } == true

    fun withoutFiles(generic: Set<String>): EsdeThemeArt = copy(
        systems = systems.mapValues { (_, art) ->
            EsdeThumbnailArt(art.background?.takeUnless { it in generic }, art.logo?.takeUnless { it in generic })
        }.filterValues { it.background != null || it.logo != null },
    )
}

private val NonConsoleSystems = setOf(
    "android", "androidapps", "androidgames", "apps", "steam", "pc", "windows", "desktop", "ports", "kodi",
    "epic", "all", "favorites", "lastplayed", "recent", "collections", "imageviewer", "mediaplayer",
    "emulators", "tools", "utilities", "moonlight",
)

private val CollectionPrefixes = listOf("auto-", "custom-", "collection")

/** A console a theme styles one by one: not apps, a PC store or a collection. */
internal fun isConsoleSystem(id: String): Boolean {
    val key = id.lowercase()
    return key !in NonConsoleSystems && CollectionPrefixes.none { key.startsWith(it) }
}

private fun isDefaultName(path: String): Boolean =
    File(path).nameWithoutExtension.lowercase().trimStart('_').startsWith("default")

private const val FULL_SCREEN = 0.99f

internal fun JarnThemeEntry.esdeThemeArt(): EsdeThemeArt {
    val dir = themeDir
    val systems = theme.spec.systemArt.mapValues { (_, art) ->
        EsdeThumbnailArt(art.background?.let { themeFile(dir, it) }, art.logo?.let { themeFile(dir, it) })
    }.filterValues { it.background != null || it.logo != null }
    val defaultArt = viewSpec(ThemeView.Systems)?.layers.orEmpty()
        .filterIsInstance<ThemeLayer.Picture>()
        .filter { it.rect.width >= FULL_SCREEN && it.rect.height >= FULL_SCREEN }
        .firstNotNullOfOrNull { (it.source as? ThemePicture.File)?.path?.let { path -> themeFile(dir, path) } }
    return EsdeThemeArt(id, systems, defaultArt)
}

/**
 * The files a theme uses for every system alike, so they say nothing about one system: a file named
 * as a default, or one whose bytes another system's file repeats. [read] gives a file's bytes.
 */
internal fun genericFiles(files: List<String>, length: (String) -> Long, read: (String) -> ByteArray?): Set<String> {
    val named = files.filter(::isDefaultName).toSet()
    val repeated = files.distinct().groupBy(length).values.filter { it.size > 1 }.flatMap { sameSize ->
        sameSize.groupBy { read(it)?.contentHashCode() }.filterKeys { it != null }.values.filter { it.size > 1 }.flatten()
    }
    return named + repeated
}

/**
 * The one system every card shows, so they compare like for like: the console most themes draw
 * with both a background and a logo, then with a logo, the player's systems first on a tie. With no
 * theme art at all, the player's first console, so each card can still show its logo.
 */
internal fun esdeCardSystem(themes: List<EsdeThemeArt>, library: List<String>): String? {
    val candidates = (library + themes.flatMap { it.systems.keys }).distinct().filter(::isConsoleSystem)
    val best = candidates.maxWithOrNull(
        compareBy<String>({ id -> themes.count { it.complete(id) } }, { id -> themes.count { it.systems[id]?.logo != null } })
            .thenByDescending { id -> library.indexOf(id).let { if (it < 0) Int.MAX_VALUE else it } },
    )
    val drawn = best?.let { id -> themes.any { it.systems[id] != null } } == true
    return if (drawn) best else library.firstOrNull(::isConsoleSystem)
}

/**
 * A card's picture for [system]: the theme's own background and logo for it, with the theme's own
 * full-screen art and then the player's logo for whatever it doesn't style. Null leaves just the sketch.
 */
internal fun esdeCardArt(theme: EsdeThemeArt, system: String?, libraryLogo: String?): EsdeThumbnailArt? {
    val own = system?.let(theme.systems::get)
    val art = EsdeThumbnailArt(own?.background ?: theme.defaultArt, own?.logo ?: libraryLogo)
    return art.takeIf { it.background != null || it.logo != null }
}

/** Every card's picture by theme id, all showing the same system. */
internal fun esdeCardArts(themes: List<EsdeThemeArt>, library: List<JarnLibrarySystem>): Map<String, EsdeThumbnailArt> {
    val system = esdeCardSystem(themes, library.map { it.id })
    val libraryLogo = library.firstOrNull { it.id == system }?.logoPath
    return themes.mapNotNull { theme -> esdeCardArt(theme, system, libraryLogo)?.let { theme.id to it } }.toMap()
}
