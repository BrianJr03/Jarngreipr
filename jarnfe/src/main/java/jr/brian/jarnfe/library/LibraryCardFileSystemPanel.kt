package jr.brian.jarnfe.library

import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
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
/** The name starts at 32sp and shrinks a step at a time to 24sp to stay on one line, then wraps. */
private const val CARD_FILE_NAME_LARGEST = 32
private const val CARD_FILE_NAME_SMALLEST = 24
private const val CARD_FILE_NAME_LINE_RATIO = 34f / 32f
private const val CARD_FILE_NAME_WRAPPED_LINES = 2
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
    CardFileSystemName(system.title)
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

/** How the system's name fits the panel: at [size], on [maxLines] lines. */
internal data class CardFileNameFit(val size: Int, val maxLines: Int)

/**
 * The largest size from 32sp down to 24sp at which the name fits on one line ([fitsOnOneLine] says
 * whether it does at a size, in sp), or 24sp on two lines when even that is too wide, so the name
 * shrinks before it ever wraps and wraps before it is ever cut.
 */
internal fun cardFileNameFit(fitsOnOneLine: (Int) -> Boolean): CardFileNameFit =
    (CARD_FILE_NAME_LARGEST downTo CARD_FILE_NAME_SMALLEST).firstOrNull(fitsOnOneLine)?.let { CardFileNameFit(it, 1) }
        ?: CardFileNameFit(CARD_FILE_NAME_SMALLEST, CARD_FILE_NAME_WRAPPED_LINES)

/** The panel's name style at [size] sp. */
@Composable
internal fun cardFileNameStyle(size: Int): TextStyle =
    cardFilePanelStyle(size.sp, (size * CARD_FILE_NAME_LINE_RATIO).sp, FontWeight.SemiBold)

/** Fits [title] to [widthPx] with [measurer] (see [cardFileNameFit]). */
@Composable
internal fun rememberCardFileNameFit(title: String, widthPx: Int, measurer: TextMeasurer): CardFileNameFit {
    val styles = (CARD_FILE_NAME_SMALLEST..CARD_FILE_NAME_LARGEST).associateWith { cardFileNameStyle(it) }
    return remember(title, widthPx, styles) {
        cardFileNameFit { size ->
            !measurer.measure(
                text = title,
                style = styles.getValue(size),
                maxLines = 1,
                softWrap = false,
                constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
            ).hasVisualOverflow
        }
    }
}

/** The system's name across the whole panel, shrunk or wrapped to fit rather than cut short. */
@Composable
private fun CardFileSystemName(title: String) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fit = rememberCardFileNameFit(title, constraints.maxWidth, measurer)
        JarnText(title, cardFileNameStyle(fit.size), JarnTheme.colors.textHigh, maxLines = fit.maxLines)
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
