package jr.brian.jarnfe.themes

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The read-only script that copies ES-DE's downloaded themes into ES-DE/themes. It ships inside
 * the app and is never edited or fetched; Save writes these exact bytes to Downloads.
 */
internal object JarnThemeCopyScript {
    const val ASSET = "jarn_copy_esde_themes.sh"
    const val FILE_NAME = "jarn-copy-esde-themes.sh"

    fun read(context: Context): String =
        context.assets.open(ASSET).use { it.readBytes().toString(Charsets.UTF_8) }

    fun lines(script: String): List<String> = script.removeSuffix("\n").split("\n")
}

/** One script line beside its plain-language explanation. */
internal data class JarnScriptLine(val number: Int, val code: String, val explanation: String)

internal fun jarnScriptLines(script: String, explanations: List<String>): List<JarnScriptLine> =
    JarnThemeCopyScript.lines(script).mapIndexed { index, code ->
        JarnScriptLine(index + 1, code, explanations.getOrElse(index) { "" })
    }

/** Shared by both screens: the deck lists the lines, the stage shows the whole script. */
internal object JarnThemeCopyScriptView {
    var open by mutableStateOf(false)
    var focusedLine by mutableStateOf<Int?>(null)
    var onlyLine by mutableStateOf<Int?>(null)

    /** The deck's Save and Back, so the stage's buttons do the same while it shows the script. */
    val only = JarnOnlyNameEditor()
    var save: () -> Unit = {}
    var close: () -> Unit = {}

    /** Set as the screen closes, so Import from ES-DE opens again under its row. */
    var returnToImport = false

    fun consumeReturnToImport(): Boolean = returnToImport.also { returnToImport = false }
}

internal sealed interface ScriptSaveResult {
    data class Saved(val fileName: String, val replaced: Boolean) : ScriptSaveResult
    data object Failed : ScriptSaveResult
}

/**
 * Writes the script to Downloads through MediaStore, so no storage permission is needed. A copy
 * Jarn saved before is overwritten in place rather than saved again as "name (1).sh".
 */
internal class JarnScriptSaver(
    private val resolver: ContentResolver,
    private val collection: Uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
) {
    suspend fun save(text: String, fileName: String = JarnThemeCopyScript.FILE_NAME): ScriptSaveResult =
        withContext(Dispatchers.IO) {
            runCatching { write(text.toByteArray(Charsets.UTF_8), fileName) }.getOrDefault(ScriptSaveResult.Failed)
        }

    private fun write(bytes: ByteArray, fileName: String): ScriptSaveResult {
        val existing = findExisting(fileName)
        if (existing != null && overwrite(existing, bytes)) {
            return ScriptSaveResult.Saved(displayName(existing) ?: fileName, replaced = true)
        }
        val created = resolver.insert(collection, newEntry(fileName)) ?: return ScriptSaveResult.Failed
        val written = runCatching { overwrite(created, bytes) }.getOrDefault(false)
        if (!written) {
            runCatching { resolver.delete(created, null, null) }
            return ScriptSaveResult.Failed
        }
        resolver.update(created, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return ScriptSaveResult.Saved(displayName(created) ?: fileName, replaced = false)
    }

    private fun findExisting(fileName: String): Uri? {
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val args = arrayOf(fileName, DOWNLOADS_PATH)
        return resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use { cursor ->
            if (cursor.moveToFirst()) ContentUris.withAppendedId(collection, cursor.getLong(0)) else null
        }
    }

    private fun overwrite(uri: Uri, bytes: ByteArray): Boolean {
        val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull() ?: return false
        stream.use { it.write(bytes) }
        return true
    }

    private fun displayName(uri: Uri): String? =
        runCatching {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

    private fun newEntry(fileName: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, SCRIPT_MIME)
        put(MediaStore.MediaColumns.RELATIVE_PATH, DOWNLOADS_PATH)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }

    private companion object {
        val DOWNLOADS_PATH = "${Environment.DIRECTORY_DOWNLOADS}/"

        /** The type MediaStore itself expects for .sh, so it never tacks on a second extension. */
        val SCRIPT_MIME: String
            get() = MimeTypeMap.getSingleton().getMimeTypeFromExtension("sh") ?: "application/octet-stream"
    }
}
