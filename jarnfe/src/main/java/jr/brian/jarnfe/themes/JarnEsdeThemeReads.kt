package jr.brian.jarnfe.themes

import androidx.compose.runtime.mutableStateMapOf
import jr.brian.frontend.look.esde.EsdeReadOutcome
import jr.brian.frontend.look.esde.EsdeThemePreview
import jr.brian.frontend.look.themes.EsdeThemeFolder
import jr.brian.frontend.look.themes.EsdeThemeStamp
import jr.brian.jarnfe.library.LibraryBuiltInTheme
import jr.brian.jarnfe.settings.summary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Big themes (CoinOPS has hundreds of XML files) are read this many at a time in the background. */
internal const val ESDE_BACKGROUND_READS = 2
private const val KEPT_READS = 4
private const val KEPT_PREVIEWS = 8
private const val PREVIEW_ID_PREFIX = "esde-preview:"

/** How much of a theme came over, as the import report would count it: [cameOver] of [total] parts. */
internal data class EsdeThemeFit(val cameOver: Int, val total: Int)

/**
 * Reads ES-DE themes in memory for Import from ES-DE: how well each fits (#601) and a preview of
 * the focused one (#600). Results are kept per folder and its stamp, so a theme that changed on
 * disk is read again. One theme is never read twice at once. Nothing is written anywhere.
 *
 * [read] and [preview] are blocking; they run on [io] (a focused theme) or [background] (the
 * rest of the list, bounded so a big theme never takes every core from the UI).
 */
internal class JarnEsdeThemeReads(
    private val stampOf: (File) -> EsdeThemeStamp?,
    private val read: (EsdeThemeFolder) -> EsdeReadOutcome,
    private val preview: (EsdeReadOutcome.Read) -> EsdeThemePreview,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val background: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(ESDE_BACKGROUND_READS),
) {
    private data class Key(val path: String, val stamp: EsdeThemeStamp)

    private val locks = HashMap<String, Mutex>()
    private val cacheLock = Any()
    private val reads = lruMap<Key, EsdeReadOutcome>(KEPT_READS)
    private val previews = lruMap<Key, Result<JarnThemeEntry?>>(KEPT_PREVIEWS)
    private val fitsByKey = HashMap<Key, Result<EsdeThemeFit?>>()
    private val reading = AtomicInteger()

    /** The fit of each theme read so far, by folder. A theme that couldn't be read has none. */
    val fits = mutableStateMapOf<File, EsdeThemeFit>()

    /** How many times a theme was actually read, for tests. */
    val readCount: Int get() = reading.get()

    /** Fits every theme in [themes], [ESDE_BACKGROUND_READS] at a time, skipping ones already known. */
    suspend fun fitAll(themes: List<EsdeThemeFolder>) = coroutineScope {
        themes.forEach { theme -> launch { fit(theme) } }
    }

    suspend fun fit(theme: EsdeThemeFolder) {
        val fit = withContext(background) {
            val key = keyFor(theme) ?: return@withContext null
            locked(key) { fitFor(key, readFor(key, theme)) }
        }
        record(theme, fit)
    }

    /** The preview of [theme] when it is already known for its current stamp, else null. */
    suspend fun cachedPreview(theme: EsdeThemeFolder): JarnThemeEntry? = withContext(io) {
        keyFor(theme)?.let { key -> cached { previews[key] }?.getOrNull() }
    }

    /** [theme] as it would import, drawn from its ES-DE folder, or null when it can't be read. */
    suspend fun preview(theme: EsdeThemeFolder): JarnThemeEntry? {
        var fit: EsdeThemeFit? = null
        val entry = withContext(io) {
            val key = keyFor(theme) ?: return@withContext null
            locked(key) {
                val outcome = readFor(key, theme)
                fit = fitFor(key, outcome)
                cached { previews[key] }?.getOrNull() ?: (outcome as? EsdeReadOutcome.Read)
                    ?.let { esdePreviewEntry(theme, preview(it)) }
                    .also { cached { previews[key] = Result.success(it) } }
            }
        }
        record(theme, fit)
        return entry
    }

    private fun keyFor(theme: EsdeThemeFolder): Key? = stampOf(theme.folder)?.let { Key(theme.folder.path, it) }

    private fun readFor(key: Key, theme: EsdeThemeFolder): EsdeReadOutcome =
        cached { reads[key] } ?: read(theme).also {
            reading.incrementAndGet()
            cached { reads[key] = it }
        }

    private fun fitFor(key: Key, outcome: EsdeReadOutcome): EsdeThemeFit? = cached {
        fitsByKey.getOrPut(key) { Result.success(outcome.fit()) }.getOrNull()
    }

    private inline fun <T> cached(block: () -> T): T = synchronized(cacheLock, block)

    private suspend fun <T> locked(key: Key, block: () -> T): T {
        val lock = synchronized(locks) { locks.getOrPut(key.path) { Mutex() } }
        return lock.withLock { block() }
    }

    private fun record(theme: EsdeThemeFolder, fit: EsdeThemeFit?) {
        if (fit == null) fits.remove(theme.folder) else fits[theme.folder] = fit
    }
}

private fun EsdeReadOutcome.fit(): EsdeThemeFit? =
    (this as? EsdeReadOutcome.Read)?.translation?.report?.summary()?.let { EsdeThemeFit(it.cameOver, it.total) }

/** A preview entry: never installed, so its id can't clash with a real theme. Its files stay in ES-DE's folder. */
internal fun esdePreviewEntry(theme: EsdeThemeFolder, preview: EsdeThemePreview) = JarnThemeEntry(
    id = PREVIEW_ID_PREFIX + theme.folder.path,
    kind = JarnThemeKind.Imported,
    theme = LibraryBuiltInTheme(preview.spec),
    ownColors = !preview.spec.meta.followsLook,
    themeDir = theme.folder,
)

private fun <K, V> lruMap(max: Int): MutableMap<K, V> = object : LinkedHashMap<K, V>(max, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > max
}
