package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import jr.brian.core.model.theme.ThemeShelfSpine
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.wallpaper.rememberJarnIdleMotionAllowed

/** A theme's spine shelf: the spine [shape] and whether [letterTabs] mark each letter. */
@Immutable
internal data class LibraryStacksLook(val shape: StacksShape = StacksShape(), val letterTabs: Boolean = true)

internal fun libraryStacksLook(spine: ThemeShelfSpine): LibraryStacksLook =
    LibraryStacksLook(stacksShape(spine.restWidth, spine.lean), spine.letterTabs)

/**
 * A shelf whose theme asks for spines, drawn as [LibraryStacks] with the shelf's own wiring. The
 * focused cover bobs only while idle motion is allowed (see [rememberJarnIdleMotionAllowed]). A
 * shelf of games offers the Deck its Shelf map, and while that shows on the Deck the line under
 * the shelf hides, since the map repeats it.
 */
@Composable
internal fun <T : Any> LibraryShelfAsStacks(
    items: List<T>,
    content: LibraryShelfContent<T>,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    modifier: Modifier,
    refocusSignal: Int,
    jump: LibraryJump?,
    onLanded: (String) -> Unit,
    letterJumpEnabled: Boolean,
    titleKey: (String) -> String,
    geometry: LibraryShelfGeometry,
    look: LibraryStacksLook,
) {
    val idleMotion by rememberJarnIdleMotionAllowed()
    val map = remember { StacksShelfMap() }
    val offersMap = items.firstOrNull() is JarnLibraryGame
    if (offersMap) OfferStacksCompanion(map)
    val companionShown = offersMap && rememberJarnDisplay().layoutCompanion
    LibraryStacks(
        items = items,
        content = content,
        focusedKey = focusedKey,
        onFocused = onFocused,
        modifier = modifier,
        idleMotion = idleMotion,
        refocusSignal = refocusSignal,
        jump = jump,
        onLanded = onLanded,
        letterJumpEnabled = letterJumpEnabled,
        titleKey = titleKey,
        shape = look.shape,
        letterTabs = look.letterTabs,
        showsCaption = content.showsCaption && geometry.showsCaption && !companionShown,
        map = map.takeIf { offersMap },
    )
}
