package jr.brian.jarnfe.library

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.library.boxcolor.JarnBoxColor

/**
 * What a spine shows besides the title: an optional short [label] at its foot, such as the
 * system on a mixed list, and its [tint], or null while it has none yet. No scrape has spine art,
 * so a spine without a tint gets a steady hue from its key (see [stacksSpineHue]), mixed into the
 * theme's raised colour. [sample] is asked for the items in view once the shelf settles, so tints
 * can be worked out for them. [caseBand] gives the top band its system's case style; without one
 * the band takes a hue from the key.
 */
internal class LibraryStacksSpine<T>(
    val label: (T) -> String? = { null },
    val tint: ((T) -> Color?)? = null,
    val sample: ((List<T>) -> Unit)? = null,
    val caseBand: ((T) -> StacksCaseBand?)? = null,
    val boxColor: ((T) -> JarnBoxColor?)? = null,
)

/**
 * The library as a shelf of box spines. The focused item turns out to show its cover while its
 * neighbours lean aside, and the shelf glides along under a held direction. It keeps the Shelf's
 * focus contract: Left and Right step (stopping at the ends), a hold past [LETTER_JUMP_HOLD_MS]
 * jumps by letter when [letterJumpEnabled], Up leaves for the tabs and Down is reserved;
 * [onFocused] waits [SHELF_SETTLE_MS] while a direction is held; remembered focus, [jump] and the
 * letter badge behave as on the Shelf. With [letterTabs], tabs mark each [titleKey] group, only
 * while letter jump is on (Name order). [shape] is the theme's spine width and lean. With
 * [idleMotion] (and motion not reduced) the focused cover bobs gently once the shelf settles.
 * Reduced motion drops the lean and lift. With [map] the shelf feeds the Deck's Shelf map.
 * Only the spines on screen are composed, and only the one or two covers turned out. A fast
 * sweep (see [StacksRapid]) turns every cover in and slides spines alone until it settles.
 */
@Composable
internal fun <T : Any> LibraryStacks(
    items: List<T>,
    content: LibraryShelfContent<T>,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
    spine: LibraryStacksSpine<T> = LibraryStacksSpine(),
    idleMotion: Boolean = false,
    refocusSignal: Int = 0,
    jump: LibraryJump? = null,
    onLanded: (String) -> Unit = {},
    letterJumpEnabled: Boolean = true,
    titleKey: (String) -> String = { it },
    shape: StacksShape = StacksShape(),
    letterTabs: Boolean = true,
    showsCaption: Boolean = content.showsCaption,
    map: StacksShelfMap? = null,
) {
    if (items.isEmpty()) return
    var chosenKey by remember { mutableStateOf(focusedKey) }
    var cause by remember { mutableStateOf(StacksCause.Elsewhere) }
    var fast by remember { mutableStateOf(false) }
    var spinning by remember { mutableStateOf(false) }
    var badgeTick by remember { mutableIntStateOf(0) }
    var rapid by remember { mutableStateOf(false) }
    val landing = remember { LibraryJumpLanding() }
    val pacer = remember { LetterJumpPacer() }
    val center = shelfCenterIndex(items, content.itemKey, chosenKey, focusedKey)
    val centerKey = content.itemKey(items[center])
    val scroll = remember { StacksScroll(center.toFloat()) }
    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requesterFor(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val groupAt = { index: Int -> letterJumpGroup(content.itemTitle(items[index]), titleKey) }

    fun choose(index: Int, why: StacksCause) {
        cause = why
        chosenKey = content.itemKey(items[index])
    }

    ShelfFollowsLibrary(focusedKey, items, content.itemKey, fast || spinning) { key ->
        if (key != chosenKey) {
            cause = StacksCause.Elsewhere
            chosenKey = key
        }
    }
    ShelfReportsFocus(centerKey, fast, spinning, onFocused)
    ShelfTakesFocus(centerKey, refocusSignal, spinning) { requesterFor(centerKey) }
    StacksFollowsCenter(scroll, center, cause, spinning)
    StacksFloat(scroll, idleMotion && !JarnTheme.motion.reduced)
    StacksRapid(center, scroll, rapid) { rapid = it }
    var heldKey by remember { mutableStateOf(centerKey) }
    SideEffect { if (!rapid) heldKey = centerKey }
    val coverIndex = if (rapid) items.indexOfFirst { content.itemKey(it) == heldKey }.takeIf { it >= 0 } ?: center else center
    StacksJump(
        jump = jump,
        scroll = scroll,
        targetIndex = items.indexOfFirst { content.itemKey(it) == jump?.gameId },
        count = items.size,
        landing = landing,
        choose = { choose(it, StacksCause.Letter) },
        setSpinning = { spinning = it },
        onLanded = onLanded,
    )

    fun moveBy(delta: Int, event: KeyEvent) {
        val pace = if (letterJumpEnabled) pacer.pace(event) else LetterJumpPace.Step
        when (pace) {
            LetterJumpPace.Step -> choose(stacksStep(center, delta, items.size), StacksCause.Step)
            LetterJumpPace.Jump -> letterJumpTarget(items.size, center, delta > 0, groupAt)?.let { choose(it, StacksCause.Letter) }
            LetterJumpPace.Wait -> Unit
        }
    }

    val latestStep by rememberUpdatedState { delta: Int -> choose(stacksStep(center, delta, items.size), StacksCause.Step) }
    val onKey: (KeyEvent) -> Boolean = { event ->
        handleShelfKey(event, vertical = false, onFast = { repeat ->
            fast = repeat
            if (repeat) badgeTick++
        }, onStep = { delta -> moveBy(delta, event) })
    }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .libraryJumpStopper(landing)
            .onPreviewKeyEvent(onKey)
            .focusProperties { onEnter = { requesterFor(centerKey).requestFocus() } }
            .focusGroup(),
    ) {
        val metrics = rememberStacksMetrics(maxWidth, maxHeight, showsCaption, shape, letterTabs, LocalDensity.current)
        map?.let {
            StacksMapFeed(it, items, content.itemKey, groupAt.takeIf { letterJumpEnabled }, metrics, center, scroll) { index, eased ->
                choose(index, if (eased) StacksCause.Letter else StacksCause.Elsewhere)
            }
        }
        LibraryShelfWash(items[coverIndex], content)
        StacksRow(
            items = items,
            content = content,
            spine = spine,
            scroll = scroll,
            metrics = metrics,
            center = center,
            coverIndex = coverIndex,
            rapid = rapid,
            tabs = if (letterTabs && letterJumpEnabled) groupAt else null,
            requesterFor = ::requesterFor,
            onPick = { index -> if (index == center) content.onOpen(items[index]) else choose(index, StacksCause.Step) },
            modifier = Modifier.shelfSwipe(vertical = false, { metrics.stepPx }) { delta -> latestStep(delta) },
        )
        if (letterTabs && letterJumpEnabled) StacksBigLetter(groupAt(center), scroll, metrics)
        if (showsCaption) StacksCaption(items[center], content, metrics)
        LibraryShelfBadge(titleKey(content.itemTitle(items[center])), badgeTick, fast)
    }
}
