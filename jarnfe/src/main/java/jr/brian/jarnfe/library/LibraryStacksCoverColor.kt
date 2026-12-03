package jr.brian.jarnfe.library

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.frontend.look.esde.AndroidEsdeColorSampler
import jr.brian.jarnfe.spotlight.spotlightAverageColor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Covers remembered in memory at once, about two big systems' worth. */
internal const val STACKS_COVER_CACHE_SIZE = 4096

/** The spine title (textHigh) must read at least this well on a cover-coloured spine. */
internal const val STACKS_SPINE_TITLE_CONTRAST = 4.5

/** How much of a cover's colour a spine takes, mixed into the theme's raised colour, before any step down for contrast. */
internal const val STACKS_COVER_MIX = 0.65f

/** How long the shelf rests before the spines in view sample their covers. */
internal const val STACKS_SAMPLE_SETTLE_MS = SHELF_SETTLE_MS

private const val COVER_MIX_STEP = 0.06f
private const val NO_COLOR = 0
private const val STORE_FILE = "stacks_cover_colors.tsv"
private const val STORE_SEPARATOR = '\t'

/**
 * A spine body for a [cover] colour: mixed into the theme's [raised] colour at [STACKS_COVER_MIX],
 * then with less of the cover until the [title] colour reads on it at [STACKS_SPINE_TITLE_CONTRAST].
 * A cover too close to the title colour (white text on a white box) leaves just [raised].
 */
internal fun stacksCoverBody(cover: Color, raised: Color, title: Color): Color {
    var mix = STACKS_COVER_MIX
    while (mix > 0f) {
        val body = lerp(raised, cover, mix)
        if (jarnContrastRatio(title, body) >= STACKS_SPINE_TITLE_CONTRAST) return body
        mix -= COVER_MIX_STEP
    }
    return raised
}

/** A cover's colour as sampled, with the file date it was sampled at. [argb] 0 means no usable colour. */
@Immutable
internal data class StacksCoverSample(val mtime: Long, val argb: Int)

internal fun interface StacksCoverSampler {
    fun sample(path: String): Color?
}

/** The mean colour of a tiny decode of the cover, as Spotlight samples app art. */
internal object AndroidStacksCoverSampler : StacksCoverSampler {
    override fun sample(path: String): Color? = AndroidEsdeColorSampler.pixels(File(path))?.let(::spotlightAverageColor)
}

/** Where sampled colours outlive the process. */
internal interface StacksCoverColorStore {
    fun load(): Map<String, StacksCoverSample>
    fun save(samples: Map<String, StacksCoverSample>)
}

/** One line per cover: colour, file date, path. Small enough to rewrite whole after each batch. */
internal class StacksCoverColorFile(private val file: File) : StacksCoverColorStore {
    override fun load(): Map<String, StacksCoverSample> = runCatching {
        if (!file.exists()) return emptyMap()
        file.readLines().mapNotNull { line ->
            val parts = line.split(STORE_SEPARATOR, limit = 3)
            if (parts.size != 3) return@mapNotNull null
            val argb = parts[0].toIntOrNull() ?: return@mapNotNull null
            val mtime = parts[1].toLongOrNull() ?: return@mapNotNull null
            parts[2] to StacksCoverSample(mtime, argb)
        }.toMap()
    }.getOrDefault(emptyMap())

    override fun save(samples: Map<String, StacksCoverSample>) {
        runCatching {
            val text = samples.entries.joinToString("\n") { (path, sample) -> "${sample.argb}$STORE_SEPARATOR${sample.mtime}$STORE_SEPARATOR$path" }
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(text)
            temp.renameTo(file)
        }
    }
}

/**
 * Each cover's colour, sampled once per file date: a memory LRU of [capacity] covers backed by
 * [store], so a shelf of thousands samples each cover once ever rather than per scroll. [resolve]
 * does the work (off the main thread); the colours it finds show through [colorOf], which spines
 * and the Shelf map read.
 */
@Stable
internal class StacksCoverColors(
    private val sampler: StacksCoverSampler,
    private val store: StacksCoverColorStore?,
    private val mtimeOf: (String) -> Long = { File(it).lastModified() },
    private val capacity: Int = STACKS_COVER_CACHE_SIZE,
) {
    private val lock = Any()
    private val memory = object : LinkedHashMap<String, StacksCoverSample>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, StacksCoverSample>?): Boolean = size > capacity
    }
    private val shown = mutableStateMapOf<String, Color>()
    private var loaded = false

    /** The usable colour sampled for [path], or null until one is (or when it has none). */
    fun colorOf(path: String?): Color? = path?.let { shown[it] }

    /**
     * The colours for [paths]: from memory or [store] while the file date matches, otherwise
     * sampled now. Blocking; call it off the main thread. Missing files are skipped.
     */
    fun resolve(paths: Collection<String>): Map<String, Color?> = synchronized(lock) {
        loadOnce()
        var changed = false
        val found = paths.distinct().mapNotNull { path ->
            val mtime = mtimeOf(path).takeIf { it > 0L } ?: return@mapNotNull null
            val known = memory[path]?.takeIf { it.mtime == mtime }
            val sample = known ?: StacksCoverSample(mtime, sampler.sample(path)?.toArgb() ?: NO_COLOR).also {
                memory[path] = it
                changed = true
            }
            path to sample.argb.takeIf { it != NO_COLOR }?.let(::Color)
        }.toMap()
        if (changed) store?.save(HashMap(memory))
        found
    }

    /** Shows what [resolve] found. Call on the main thread so the spines recompose once per batch. */
    fun publish(found: Map<String, Color?>) {
        found.forEach { (path, color) -> if (color == null) shown.remove(path) else if (shown[path] != color) shown[path] = color }
    }

    suspend fun request(paths: Collection<String>) {
        if (paths.isEmpty()) return
        val found = withContext(Dispatchers.IO) { resolve(paths) }
        publish(found)
    }

    private fun loadOnce() {
        if (loaded) return
        loaded = true
        store?.load()?.forEach { (path, sample) -> memory[path] = sample }
    }
}

/** One cover colour cache for the process, kept in the app's cache folder. */
internal object JarnStacksCoverColors {
    @Volatile
    private var instance: StacksCoverColors? = null

    fun get(context: Context): StacksCoverColors = instance ?: synchronized(this) {
        instance ?: StacksCoverColors(
            sampler = AndroidStacksCoverSampler,
            store = StacksCoverColorFile(File(context.applicationContext.cacheDir, STORE_FILE)),
        ).also { instance = it }
    }
}

@Composable
internal fun rememberStacksCoverColors(): StacksCoverColors {
    val context = LocalContext.current
    return remember(context) { JarnStacksCoverColors.get(context) }
}

/**
 * Asks for the covers in view once the shelf has settled for [STACKS_SAMPLE_SETTLE_MS], never
 * while [rapid] (a fast sweep) or while it still glides. A new [window] or a sweep restarts the wait.
 */
@Composable
internal fun StacksSettledSampling(window: IntRange, rapid: Boolean, scroll: StacksScroll, sample: () -> Unit) {
    val latest by rememberUpdatedState(sample)
    LaunchedEffect(window, rapid) {
        if (rapid) return@LaunchedEffect
        snapshotFlow { scroll.position.isRunning }.first { !it }
        delay(STACKS_SAMPLE_SETTLE_MS)
        latest()
    }
}
