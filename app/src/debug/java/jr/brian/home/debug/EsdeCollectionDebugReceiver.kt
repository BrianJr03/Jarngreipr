package jr.brian.home.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import jr.brian.frontend.library.collections.CollectionsRepository
import jr.brian.frontend.library.migrate.EsdeCollectionImport
import jr.brian.frontend.library.migrate.EsdeCollectionImportResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "EsdeCollectionDebug"
private const val WORK_DIR = "esde-collection-verify"
private const val RESULT_FILE = "result.txt"
private const val EXTRA_DELETE = "delete"

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface EsdeCollectionDebugEntryPoint {
    fun esdeCollectionImport(): EsdeCollectionImport
    fun collectionsRepository(): CollectionsRepository
}

/**
 * Debug builds only, for scripts/jarnfe-verify/verify-692-esde-collections.sh. Runs just the
 * collections step of "Import from ES-DE" and writes the result to
 * files/esde-collection-verify/result.txt, one `name=value` per line. With a `delete` extra it
 * instead deletes the Jarn collection of that exact name, so the script can clean up after itself.
 */
class EsdeCollectionDebugReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val deps = EntryPointAccessors.fromApplication(app, EsdeCollectionDebugEntryPoint::class.java)
        val deleteName = intent.getStringExtra(EXTRA_DELETE)
        val dir = File(app.filesDir, WORK_DIR).apply { mkdirs() }
        val pending = goAsync()
        scope.launch {
            val text = runCatching {
                if (deleteName == null) deps.esdeCollectionImport().run().describe() else delete(deps.collectionsRepository(), deleteName)
            }.getOrElse { "error=${it.javaClass.simpleName}" }
            Log.i(TAG, text.replace('\n', ' '))
            File(dir, RESULT_FILE).writeText(text)
            pending.finish()
        }
    }
}

private suspend fun delete(collections: CollectionsRepository, name: String): String {
    val id = collections.snapshot().firstOrNull { it.collection.name == name }?.collection?.id
    val deleted = id != null && collections.delete(id)
    return "deleted=$deleted\ndone=ok"
}

private fun EsdeCollectionImportResult.describe(): String = buildString {
    appendLine("collectionsFound=$collectionsFound")
    appendLine("collectionsCreated=$collectionsCreated")
    appendLine("gamesMatched=$gamesMatched")
    appendLine("gamesAdded=$gamesAdded")
    appendLine("gamesNotFound=$gamesNotFound")
    append("done=ok")
}
