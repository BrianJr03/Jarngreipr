package jr.brian.frontend.library.collections

import android.content.Context
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CollectionArtStore"
private const val ART_DIR = "collection_art"
private const val FALLBACK_EXTENSION = "img"

/**
 * The images on collection cards. A picked image is copied in, so it outlives the picker's grant
 * and the original file. Only files in this store are ever deleted.
 */
@Singleton
class CollectionArtStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val dir: File get() = File(context.filesDir, ART_DIR)

    /** The copy's path, or null when [uri] can't be read. */
    suspend fun import(collectionId: Long, uri: String): String? = withContext(Dispatchers.IO) {
        try {
            val source = uri.toUri()
            val extension = context.contentResolver.getType(source)
                ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?: FALLBACK_EXTENSION
            val target = File(dir.apply { mkdirs() }, "collection_${collectionId}_${System.currentTimeMillis()}.$extension")
            val copied = context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
            if (copied == null) null else target.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't copy a collection image", e)
            null
        }
    }

    /** True when [path] is a file this store still holds, such as one named in a same-device backup. */
    fun holds(path: String?): Boolean = path?.let(::ownFile)?.isFile == true

    fun delete(path: String?) {
        path?.let(::ownFile)?.delete()
    }

    private fun ownFile(path: String): File? =
        File(path).takeIf { it.parentFile?.canonicalPath == dir.canonicalPath }
}
