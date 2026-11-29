package jr.brian.frontend.look.esde

import jr.brian.frontend.library.systems.SystemCatalog
import jr.brian.frontend.library.systems.SystemDef

private const val FULL_SCREEN = "1 1"
private val LOGO_NAMES = setOf("logo", "systemlogo", "syslogo", "consolelogo", "platformlogo", "gamesystemlogo", "logosystem")
private val BACKGROUND_NAMES = setOf("background", "backdrop", "systembackground")

/** An image named as the system's logo: `logo`, `system-logo`, `Syslogo`, `systemlogo2`. */
internal fun isEsdeLogoName(name: String): Boolean =
    name.lowercase().filter(Char::isLetterOrDigit).trimEnd(Char::isDigit) in LOGO_NAMES

/**
 * A system carousel showing artwork rather than logos: its per-system picture isn't a logo file
 * and the view has its own logo image beside it (Horizon, shinretro).
 */
internal fun isEsdeArtworkCarousel(staticImage: String?, systemView: List<Pair<EsdeElementKey, Map<String, String>>>): Boolean {
    if (staticImage.isNullOrBlank() || "logo" in staticImage.lowercase()) return false
    return systemView.any { (key, props) ->
        key.type == "image" && isEsdeLogoName(key.name) && props["path"]?.let { it.isNotBlank() && it != staticImage } == true
    }
}

/**
 * ES-DE system folders that are a variant of another system (hacks, regional sets). When the
 * theme has nothing for the variant, the parent's art stands in, as ES-DE itself does.
 */
private val VARIANT_SUFFIXES = listOf("hacks", "h", "na", "jp", "eu", "us", "widescreen")

/** Theme-relative candidate files for one player system's art, best first. */
data class EsdeSystemArtCandidates(
    val jarnSystemId: String,
    val esdeName: String,
    val logo: List<String>,
    val background: List<String>,
)

/** Which of Jarn's type roles a theme font would fill: titles and headings, or body and labels. */
enum class EsdeFontRole { Display, Body }

/** A theme-relative font path and the role it would fill, before the glyph check. */
data class EsdeFontCandidate(val role: EsdeFontRole, val path: String)

/**
 * Finds each player system's logo and background in an ES-DE theme and maps the ES-DE folder
 * name to a Jarn system through [SystemCatalog.findByFolderAlias]. A variant system with nothing
 * of its own (`snesh`) borrows its parent's (`snes`) by swapping the name in the path.
 */
internal object EsdeArtFallback {

    fun systemArt(model: EsdeThemeModel, catalog: SystemCatalog): Pair<List<EsdeSystemArtCandidates>, List<String>> {
        val unknown = mutableListOf<String>()
        val sharedFills = model.sharedTintedPaths()
        val sharedFiles = model.sharedImagePaths()
        val art = model.systems.values.mapNotNull { system ->
            val ref = system.system
            val def = catalog.findByFolderAlias(ref.name) ?: catalog.findByFolderAlias(ref.theme)
            val parent = parentOf(ref, catalog)
            val target = def ?: parent?.second
            if (target == null) {
                unknown += ref.name
                return@mapNotNull null
            }
            val own = system.elements()
            EsdeSystemArtCandidates(
                jarnSystemId = target.id,
                esdeName = ref.name,
                logo = own.logoPaths().withParent(ref, parent?.first),
                background = own.backgroundPaths(sharedFills, sharedFiles).withParent(ref, parent?.first),
            )
        }
        return art to unknown
    }

    /** Body text from the game list's list, display text from the system view or any other text. */
    fun fonts(model: EsdeThemeModel): List<EsdeFontCandidate> {
        val elements = model.allElements()
        val body = elements.filter { it.view == EsdeView.Gamelist && it.key.type == "textlist" }.fontPaths() +
            elements.filter { it.key.type == "textlist" }.fontPaths()
        val display = elements.filter { it.view == EsdeView.System && it.key.type != "textlist" }.fontPaths() +
            elements.filter { it.key.type == "text" }.fontPaths()
        return (body.distinct().map { EsdeFontCandidate(EsdeFontRole.Body, it) } +
            display.distinct().map { EsdeFontCandidate(EsdeFontRole.Display, it) }).distinct()
    }

    private fun parentOf(ref: EsdeSystemRef, catalog: SystemCatalog): Pair<String, SystemDef>? =
        VARIANT_SUFFIXES.asSequence()
            .filter { ref.theme.length > it.length && ref.theme.endsWith(it) }
            .map { ref.theme.removeSuffix(it).trimEnd('_', '-') }
            .mapNotNull { name -> catalog.findByFolderAlias(name)?.let { name to it } }
            .firstOrNull()

    private fun EsdeSystemTheme.elements(): List<EsdeElement> = EsdeView.entries.flatMap { view ->
        views[view]?.elements.orEmpty().map { (key, props) -> EsdeElement(view, key, props) }
    }

    /** The theme's own logo images first, then a logo carousel's pictures; an artwork carousel's pictures are backgrounds. */
    private fun List<EsdeElement>.logoPaths(): List<String> {
        val carousels = filter { it.key.type == "carousel" && !isArtworkCarousel(it) }
        return (
            filter { it.key.type == "image" && isEsdeLogoName(it.key.name) }.mapNotNull { it.props["path"] } +
                carousels.filter { it.view == EsdeView.System }.mapNotNull { it.props["staticImage"] } +
                carousels.mapNotNull { it.props["defaultImage"] }
            ).distinct()
    }

    /**
     * Background names first, then full-screen images, then an artwork carousel's pictures. A file
     * every system shares comes after those, and a tinted one every system shares is a fill, not art.
     */
    private fun List<EsdeElement>.backgroundPaths(sharedFills: Set<String>, sharedFiles: Set<String>): List<String> {
        val pictures = (
            filter { it.key.type == "image" && it.key.name.lowercase() in BACKGROUND_NAMES }.mapNotNull { it.props["path"] } +
                filter { it.key.type == "image" && it.props["size"] == FULL_SCREEN && isUnderEverythingSmaller(it) }.mapNotNull { it.props["path"] }
            ).distinct().filterNot { it in sharedFills }
        val (own, shared) = pictures.partition { it !in sharedFiles }
        val artwork = filter { it.key.type == "carousel" && isArtworkCarousel(it) }
            .flatMap { listOfNotNull(it.props["staticImage"], it.props["defaultImage"]) }
        return (own + artwork + shared).distinct()
    }

    private fun List<EsdeElement>.isArtworkCarousel(carousel: EsdeElement): Boolean =
        isEsdeArtworkCarousel(carousel.props["staticImage"], filter { it.view == EsdeView.System }.map { it.key to it.props })

    private fun List<EsdeElement>.isUnderEverythingSmaller(element: EsdeElement): Boolean = !isOverlayFrame(
        frame = element,
        others = this,
        z = { esdeZIndex(it.key.type, it.props) },
        isPartOf = { other, frame ->
            other.view == frame.view && other.key != frame.key && isEsdeLayerType(other.key.type) && other.props["size"]?.trim() != FULL_SCREEN
        },
    )

    /** Paths of tinted images that are the same file on every system that has the element. */
    private fun EsdeThemeModel.sharedTintedPaths(): Set<String> = allElements()
        .filter { it.isTinted() }
        .groupBy { it.view to it.key }
        .values
        .mapNotNull { group -> group.mapNotNull { it.props["path"] }.distinct().singleOrNull() }
        .toSet()

    /** Image paths that are the same file on every system, when there is more than one system. */
    private fun EsdeThemeModel.sharedImagePaths(): Set<String> {
        if (systems.size < 2) return emptySet()
        return allElements()
            .filter { it.key.type == "image" }
            .groupBy { it.view to it.key }
            .values
            .filter { it.size == systems.size }
            .mapNotNull { group -> group.mapNotNull { it.props["path"] }.takeIf { it.size == group.size }?.distinct()?.singleOrNull() }
            .toSet()
    }

    private fun List<EsdeElement>.fontPaths(): List<String> = mapNotNull { it.props["fontPath"] }

    /** Each path, then the same path with the variant's name swapped for its parent's. */
    private fun List<String>.withParent(ref: EsdeSystemRef, parent: String?): List<String> {
        if (parent == null) return this
        val name = Regex("(?<![A-Za-z0-9])${Regex.escape(ref.theme)}(?![A-Za-z0-9])")
        return (this + map { it.replace(name, parent) }).distinct()
    }
}

/**
 * A full-screen picture with smaller parts under it (a cabinet frame over its video) is an
 * overlay, not a background. [isPartOf] says whether an element is a smaller part of [frame].
 */
internal fun <T> isOverlayFrame(frame: T, others: List<T>, z: (T) -> Float, isPartOf: (T, T) -> Boolean): Boolean {
    val frameZ = z(frame)
    return others.any { it !== frame && isPartOf(it, frame) && z(it) < frameZ }
}
