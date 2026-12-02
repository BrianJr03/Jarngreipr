package jr.brian.jarnfe.spotlight

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SAMPLE_SIZE = 16
private const val CACHE_SIZE = 64

/** An app's TV banner, when it has one, and its icon's mean colour. */
@Immutable
internal data class SpotlightAppArt(val banner: Drawable? = null, val dominant: Color? = null)

/** One entry per package. The icon version and path are in the key, so an updated icon reads again. */
private object SpotlightAppArtCache {
    private val entries = LruCache<String, SpotlightAppArt>(CACHE_SIZE)

    fun key(app: SpotlightItem.App) = "${app.packageName}|${app.iconPath}|${app.iconVersion}"

    fun get(app: SpotlightItem.App): SpotlightAppArt? = entries.get(key(app))

    fun put(app: SpotlightItem.App, art: SpotlightAppArt) {
        entries.put(key(app), art)
    }
}

/** Null while the art is read off the main thread. */
@Composable
internal fun rememberSpotlightAppArt(app: SpotlightItem.App): SpotlightAppArt? {
    val context = LocalContext.current
    val key = SpotlightAppArtCache.key(app)
    val art by produceState(SpotlightAppArtCache.get(app)?.let { key to it }, app) {
        val loaded = SpotlightAppArtCache.get(app) ?: withContext(Dispatchers.Default) {
            loadSpotlightAppArt(context, app).also { SpotlightAppArtCache.put(app, it) }
        }
        value = key to loaded
    }
    return art?.takeIf { it.first == key }?.second
}

private fun loadSpotlightAppArt(context: Context, app: SpotlightItem.App): SpotlightAppArt {
    val banner = runCatching { context.packageManager.getApplicationBanner(app.packageName) }.getOrNull()
    val sample = runCatching { iconSample(app) }.getOrNull()
    val dominant = sample?.let { bitmap ->
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        spotlightAverageColor(pixels)
    }
    return SpotlightAppArt(banner, dominant)
}

/** A copy of the drawable is drawn, so the one on screen never has its bounds changed. */
private fun iconSample(app: SpotlightItem.App): Bitmap? {
    app.iconPath?.let { path ->
        return BitmapFactory.decodeFile(path)?.scale(SAMPLE_SIZE, SAMPLE_SIZE)
    }
    val icon = app.icon ?: return null
    val copy = icon.constantState?.newDrawable()?.mutate() ?: return null
    return copy.toBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888)
}
