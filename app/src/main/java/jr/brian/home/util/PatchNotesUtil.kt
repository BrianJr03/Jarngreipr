package jr.brian.home.util

import android.content.Context
import jr.brian.home.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

object PatchNotesUtil {
    fun getLocalPatchNotes(context: Context): String {
        return try {
            context.resources.openRawResource(R.raw.patch_notes)
                .bufferedReader()
                .use { it.readText() }
        } catch (_: Exception) {
            getFallbackPatchNotes()
        }
    }

    /**
     * Fetch patch notes with smart fallback strategy:
     * 1. Check if local patch notes contain the current version
     * 2. If not, try to fetch from GitHub Releases
     * 3. If GitHub content is empty or fails, use local resource file
     * 4. If that fails, use hardcoded fallback
     *
     * @param context Android context
     * @param currentVersionName Current app version name
     * @param owner GitHub repository owner
     * @param repo GitHub repository name
     * @return Patch notes content
     */
    suspend fun fetchPatchNotesWithFallback(
        context: Context,
        currentVersionName: String,
        owner: String = "BrianJr03",
        repo: String = "Jarngreipr"
    ): String = withContext(Dispatchers.IO) {
        val localNotes = getLocalPatchNotes(context)

        return@withContext if (notesMatchVersion(localNotes, currentVersionName)) {
            localNotes
        } else {
            try {
                val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
                val response = URL(url).readText()
                val githubNotes = JSONObject(response)
                    .optString("body")
                    .trim()
                githubNotes.ifBlank {
                    localNotes
                }
            } catch (_: Exception) {
                localNotes
            }
        }
    }

    internal fun notesMatchVersion(notes: String, versionName: String): Boolean {
        return notes.trimEnd().endsWith(footerVersion(versionName), ignoreCase = true)
    }

    private fun footerVersion(versionName: String): String {
        val isRc = versionName.endsWith("-rc", ignoreCase = true)
        val base = versionName.removeSuffix("-rc").removeSuffix("-RC")
            .removeSuffix("h").removeSuffix("H")
        return if (isRc) "$base-rc" else base
    }

    private fun getFallbackPatchNotes(): String {
        return """
            # Welcome!
            
            ## What's New
            
            ### New Features
            - Improved app performance and stability
            
            ### Bug Fixes
            - Fixed various crashes and issues
          
            ---
        """.trimIndent()
    }
}
