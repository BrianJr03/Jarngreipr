package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.ThemeShelfSpine
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.wallpaper.rememberJarnIdleMotionAllowed
import kotlinx.coroutines.launch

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
    val spine = rememberCoverSpines(items, content.itemKey, map)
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
        spine = spine,
    )
}

/**
 * Spines in their box colour (see [JarnBoxColors.forItem]): the game's own, its system's own, or
 * the preset its system was given at first sight. An LED box shows Command Panel's accent as it
 * is now (see [rememberStacksLedArgb]). Only a spine with none of those is coloured by
 * its cover, sampled from the cover colour cache once the shelf settles; anything but games keeps
 * the hashed hue. The Shelf map's bars read the same colours. The top band wears the system's real
 * case (see [jarnSystemCase]) with its logo when the library has one.
 */
@Composable
private fun <T : Any> rememberCoverSpines(items: List<T>, itemKey: (T) -> String, map: StacksShelfMap): LibraryStacksSpine<T> {
    val colors = rememberStacksCoverColors()
    val scope = rememberCoroutineScope()
    val systems = JarnLibrary.state.systems.items
    val logoMap = remember(systems) { systems.associate { it.id to it.logoPath } }
    val latestLogos by rememberUpdatedState(logoMap)
    val logos = remember { { latestLogos } }
    val games = remember(items) { items.mapNotNull { item -> (item as? JarnLibraryGame)?.let { itemKey(item) to it } }.toMap() }
    val boxes = rememberJarnBoxColors()
    val led = rememberStacksLedArgb(enabled = boxes?.value?.usesLed == true)
    val seenSystems = remember(systems, items) { stacksSystemIds(systems, items) }
    AssignStacksBoxPresets(seenSystems)
    SideEffect {
        map.coverTint = { key ->
            games[key]?.let { game ->
                boxes?.value?.forItem(game)?.resolved(led.value)?.let { Color(it.argb) } ?: stacksMapCaseColor(game, colors.colorOf(game.artPath))
            }
        }
    }
    return remember(colors, scope, boxes, led) {
        LibraryStacksSpine(
            tint = { item -> colors.colorOf((item as? JarnLibraryGame)?.artPath) },
            sample = { shown ->
                val wanted = shown
                    .filter { boxes?.value?.forItem(it) == null }
                    .mapNotNull { (it as? JarnLibraryGame)?.artPath?.takeIf(String::isNotBlank) }
                if (wanted.isNotEmpty()) scope.launch { colors.request(wanted) }
            },
            caseBand = { item -> stacksCaseBandFor(item, logos) },
            boxColor = { item -> boxes?.value?.forItem(item)?.resolved(led.value) },
        )
    }
}

/**
 * The colour a game's spine body shows, for the Shelf map's bar: its case's body over its sampled
 * [cover], or null for a printed box still waiting for its cover (the bar keeps its hashed hue).
 */
private fun stacksMapCaseColor(game: JarnLibraryGame, cover: Color?): Color? {
    val case = jarnSystemCase(game.systemId)
    if (cover == null && case.body == JarnCaseBody.Cardboard) return null
    return jarnCaseBodyColor(case, cover, fallback = case.band)
}

/** A game's spine wears its system's case; a system's spine wears its own. Other items keep the hashed band. */
private fun stacksCaseBandFor(item: Any, logos: () -> Map<String, String?>): StacksCaseBand? = when (item) {
    is JarnLibraryGame -> StacksCaseBand(jarnSystemCase(item.systemId), logos()[item.systemId], size = jarnCaseItemSize(jarnCaseSize(item.systemId)))
    is JarnLibrarySystem -> StacksCaseBand(jarnSystemCase(item.id), item.logoPath, forGame = false, size = jarnCaseItemSize(jarnCaseSize(item.id)))
    else -> null
}
