package jr.brian.jarnfe.library

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themekit.withThemeArt

/** Talanah's systems panel: a logo up to this tall, or the name in its place, then the name and stats. */
private val CardFileLogoMaxHeight = 56.dp
private val CardFileMarkNameSize = 56.sp
private val CardFileMarkNameLine = 58.sp
private val CardFileNameSize = 32.sp
private val CardFileNameLine = 34.sp
private val CardFileStatSize = 14.sp
private val CardFileStatLine = 18.sp
private val CardFilePlaytimeSize = 12.sp
private val CardFilePlaytimeLine = 16.sp

/** The game played most recently in [systemId], from the Recent list, or null when none of its games is there. */
internal fun JarnLibraryState.lastPlayedIn(systemId: String): JarnLibraryGame? =
    recent.items.firstOrNull { it.systemId == systemId }

/**
 * The top of the Card File side panel for a [system]: its logo (or its name large, in accent, when
 * it has none), its name, its game count, the [lastPlayed] game and how long it has been played,
 * each line left out when there is nothing to say.
 */
@Composable
internal fun ColumnScope.LibraryCardFileSystemPanel(system: JarnLibrarySystem, lastPlayed: JarnLibraryGame?) {
    val colors = JarnTheme.colors
    CardFileSystemMark(system)
    JarnText(system.title, cardFilePanelStyle(CardFileNameSize, CardFileNameLine, FontWeight.SemiBold), colors.textHigh, maxLines = 1)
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

/** The system's logo up to 56dp tall, or its name at 56sp in accent when there is no logo or it fails to load. */
@Composable
private fun CardFileSystemMark(shown: JarnLibrarySystem) {
    val system = shown.withThemeArt()
    var logoFailed by remember(system.logoPath) { mutableStateOf(false) }
    val logo = system.logoPath?.takeUnless { it.isBlank() || logoFailed }
    if (logo == null) {
        JarnText(
            text = system.title,
            style = cardFilePanelStyle(CardFileMarkNameSize, CardFileMarkNameLine, FontWeight.Bold),
            color = JarnTheme.colors.accent,
            maxLines = 1,
        )
    } else {
        AsyncImage(
            model = stillImageBuilder(LocalContext.current, logo).build(),
            contentDescription = system.title,
            modifier = Modifier.fillMaxWidth().heightIn(max = CardFileLogoMaxHeight).padding(bottom = JarnTheme.space.xs),
            alignment = Alignment.CenterStart,
            contentScale = ContentScale.Fit,
            onError = { logoFailed = true },
        )
    }
}

/** The theme's condensed heading face at a set size and weight. */
@Composable
private fun cardFilePanelStyle(size: TextUnit, line: TextUnit, weight: FontWeight) =
    JarnTheme.type.heading.copy(fontSize = size, lineHeight = line, fontWeight = weight)

@Composable
private fun cardFileStatStyle(size: TextUnit, line: TextUnit) =
    JarnTheme.type.label.copy(fontSize = size, lineHeight = line)
