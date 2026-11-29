package jr.brian.jarnfe.themes

import jr.brian.frontend.look.themes.EsdeThemeFreshness
import jr.brian.frontend.look.themes.EsdeThemeFreshnessResult
import jr.brian.frontend.look.themes.EsdeThemeStamp
import jr.brian.frontend.look.themes.readEsdeImportRecord
import jr.brian.frontend.look.themes.readEsdeThemeStamp
import java.io.File

/** Whether an ES-DE theme already has a layout in Jarn, and whether ES-DE's copy changed since. */
internal enum class EsdeImportedState { Imported, UpdateAvailable }

/**
 * The state of each ES-DE folder imported into [entries], keyed by the folder's path as the import
 * record saved it. A folder imported more than once reads as up to date when any copy is.
 */
internal fun esdeImportedStates(
    entries: List<JarnThemeEntry>,
    readStamp: (File) -> EsdeThemeStamp? = ::readEsdeThemeStamp,
): Map<String, EsdeImportedState> =
    entries.asSequence()
        .filter { it.fromEsde }
        .mapNotNull { entry -> entry.themeDir?.let(::readEsdeImportRecord) }
        .groupBy({ it.sourceFolder }) { record ->
            when (EsdeThemeFreshness.compare(record, readStamp)) {
                is EsdeThemeFreshnessResult.Updated -> EsdeImportedState.UpdateAvailable
                EsdeThemeFreshnessResult.Unchanged, EsdeThemeFreshnessResult.SourceMissing -> EsdeImportedState.Imported
            }
        }
        .mapValues { (_, states) -> states.min() }
