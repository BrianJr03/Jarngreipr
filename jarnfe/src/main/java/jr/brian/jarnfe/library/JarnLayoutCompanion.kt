package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jr.brian.jarnfe.look.rememberJarnDisplay

/**
 * A layout's own content for the bottom screen's Now tab. [content] gets the same settled
 * selection Now shows, so it never changes while the Stage is still scrolling.
 */
@Stable
internal class JarnLayoutCompanion(
    val layoutId: String,
    val content: @Composable (selection: LibrarySelection) -> Unit,
)

/**
 * The companion of the layout on the Stage right now. The Stage and the Deck are separate windows
 * in one process, so the offer crosses between them here rather than through composition. The
 * newest offer wins, and withdrawing it falls back to the one before, so a crossfade between two
 * layouts never leaves the wrong companion behind.
 */
internal object JarnCompanionSlot {
    private val offers = ArrayList<JarnLayoutCompanion>()

    var current by mutableStateOf<JarnLayoutCompanion?>(null)
        private set

    fun offer(companion: JarnLayoutCompanion) {
        offers.remove(companion)
        offers += companion
        current = companion
    }

    fun withdraw(companion: JarnLayoutCompanion) {
        offers.remove(companion)
        current = offers.lastOrNull()
    }
}

/**
 * Called by a layout on the Stage while it is showing. The Deck's Now tab shows the companion while
 * the Layout companion setting is on. Pass the same instance across recompositions.
 */
@Composable
internal fun OfferLayoutCompanion(companion: JarnLayoutCompanion) {
    DisposableEffect(companion) {
        JarnCompanionSlot.offer(companion)
        onDispose { JarnCompanionSlot.withdraw(companion) }
    }
}

/** The companion Now shows instead of its own content, or null to keep Now as it is. */
internal fun jarnShownCompanion(settingOn: Boolean, offered: JarnLayoutCompanion?): JarnLayoutCompanion? =
    offered.takeIf { settingOn }

/** The Deck's Now tab: the active layout's companion when the setting is on, otherwise Now itself. */
@Composable
internal fun NowTabContent(selection: LibrarySelection, preview: NowVideoPreview = NowVideoPreview.Off) {
    val companion = jarnShownCompanion(rememberJarnDisplay().layoutCompanion, JarnCompanionSlot.current)
    if (companion == null) {
        LibraryNowPanel(selection, preview)
    } else {
        LayoutCompanionPanel(companion, selection)
    }
}

@Composable
private fun LayoutCompanionPanel(companion: JarnLayoutCompanion, selection: LibrarySelection) {
    val settled = rememberSettledSelection(selection)
    NowFocusKeeper(settled) {
        key(companion.layoutId) { companion.content(settled) }
    }
    ResumeMissingDialog()
}
