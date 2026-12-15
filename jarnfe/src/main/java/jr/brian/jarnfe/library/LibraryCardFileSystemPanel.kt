package jr.brian.jarnfe.library

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R

/** Talanah's systems panel sizing: the stat lines, and the smaller playtime under them. */
private val CardFileStatSize = 14.sp
private val CardFileStatLine = 18.sp
private val CardFilePlaytimeSize = 12.sp
private val CardFilePlaytimeLine = 16.sp

/** The game played most recently in [systemId], from the Recent list, or null when none of its games is there. */
internal fun JarnLibraryState.lastPlayedIn(systemId: String): JarnLibraryGame? =
    recent.items.firstOrNull { it.systemId == systemId }

/**
 * The top of the Card File side panel for a [system]: its game count, the [lastPlayed] game and
 * how long it has been played, each line left out when there is nothing to say. The card itself
 * carries the system's name and logo, so the panel doesn't repeat them.
 */
@Composable
internal fun ColumnScope.LibraryCardFileSystemPanel(system: JarnLibrarySystem, lastPlayed: JarnLibraryGame?) {
    val colors = JarnTheme.colors
    JarnText(gameCountText(system.gameCount), cardFileStatStyle(CardFileStatSize, CardFileStatLine), colors.textMid, maxLines = 1)
    lastPlayed?.let {
        JarnText(
            text = stringResource(R.string.jarnfe_card_file_last_played, heroTitle(it.title)),
            style = cardFileStatStyle(CardFileStatSize, CardFileStatLine),
            color = colors.textHigh,
            maxLines = 1,
        )
    }
    system.playtimeMinutes.takeIf { it > 0 }?.let {
        JarnText(playtimeText(it), cardFileStatStyle(CardFilePlaytimeSize, CardFilePlaytimeLine), colors.textMid, maxLines = 1)
    }
}

/** The top of the Card File side panel for a [collection] among the systems: its count. */
@Composable
internal fun ColumnScope.LibraryCardFileCollectionPanel(collection: JarnCollection) {
    JarnText(gameCountText(collection.gameCount), cardFileStatStyle(CardFileStatSize, CardFileStatLine), JarnTheme.colors.textMid, maxLines = 1)
}

@Composable
private fun cardFileStatStyle(size: TextUnit, line: TextUnit) =
    JarnTheme.type.label.copy(fontSize = size, lineHeight = line)
