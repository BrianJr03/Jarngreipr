package jr.brian.jarnfe.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.jarnfe.themekit.FocusedItem
import jr.brian.jarnfe.themekit.resolveThemeRating

/**
 * How a theme's card file draws: [behindCount] cards readable behind the front one, [letterTabs]
 * on the first card of each letter, and covers shaped [itemAspect] (width over height).
 */
internal data class LibraryDrumGeometry(
    val behindCount: Int = CARD_FILE_BEHIND,
    val letterTabs: Boolean = true,
    val itemAspect: Float? = null,
)

internal fun libraryDrumGeometry(primary: ThemePrimary.Drum) = LibraryDrumGeometry(
    behindCount = primary.behindCount,
    letterTabs = primary.letterTabs,
    itemAspect = primary.itemAspect,
)

/** A game's card: its cover, year and genre, the start of its description, and its play stats. */
@Composable
internal fun rememberGameCardFileContent(onOpen: (JarnLibraryGame) -> Unit, artAspect: Float?): LibraryCardFileContent<JarnLibraryGame> =
    remember(onOpen, artAspect) {
        LibraryCardFileContent(
            itemKey = JarnLibraryGame::id,
            itemTitle = JarnLibraryGame::title,
            onOpen = onOpen,
            body = { game, size, narrow ->
                LibraryCardFileDetails(
                    size = size,
                    narrow = narrow,
                    chips = gameCardChips(game),
                    blurb = game.metadata.description?.takeIf { it.isNotBlank() },
                    fact = playSummary(game.metadata),
                    artAspect = artAspect,
                    rating = gameCardRating(game),
                ) { LibraryCoverArt(game) }
            },
        )
    }

/** A system's card: its art with the logo on it, and its game count in the header. */
@Composable
internal fun rememberSystemCardFileContent(onOpen: (JarnLibrarySystem) -> Unit, artAspect: Float?): LibraryCardFileContent<JarnLibrarySystem> =
    remember(onOpen, artAspect) {
        LibraryCardFileContent(
            itemKey = JarnLibrarySystem::id,
            itemTitle = JarnLibrarySystem::title,
            onOpen = onOpen,
            body = { system, size, narrow ->
                LibraryCardFileDetails(
                    size = size,
                    narrow = narrow,
                    chips = emptyList(),
                    blurb = null,
                    fact = null,
                    artAspect = artAspect,
                ) { LibrarySystemArt(system, logoAlignment = Alignment.Center) }
            },
            itemTrailing = { system -> gameCountText(system.gameCount) },
        )
    }

/** The game's rating from 0 to 1, as the details layers read it, or null when it has none. */
internal fun gameCardRating(game: JarnLibraryGame): Float? = resolveThemeRating(FocusedItem.Game(game, null))

/** Year and genre, whichever the game has. */
internal fun gameCardChips(game: JarnLibraryGame): List<String> =
    listOfNotNull(releaseYear(game.metadata.releaseDate), game.metadata.genre?.takeIf { it.isNotBlank() })

/**
 * A still card file for the theme picker's preview: the first of [items] in front and the ones
 * after it stacked behind, as the drum rests. Nothing in it takes focus.
 */
@Composable
internal fun <T : Any> LibraryCardFilePreview(
    items: List<T>,
    content: LibraryCardFileContent<T>,
    geometry: LibraryDrumGeometry,
    titleKey: (String) -> String = { it },
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = cardFileLayout(maxWidth.value, maxHeight.value, geometry.behindCount)
        val size = CardFileCardSize(layout.cardWidth.dp, layout.cardHeight.dp)
        val cardHeightPx = with(LocalDensity.current) { size.height.toPx() }
        val shown = items.take(layout.strips + 1)
        val letters = remember(shown) { CardFileLetters(shown.map { letterJumpGroup(content.itemTitle(it), titleKey) }) }
        Box(Modifier.size(size.width, layout.drumHeight.dp)) {
            shown.forEachIndexed { index, item ->
                val slot = cardFileSlot(index.toFloat(), reduced = false, cardHeight = layout.cardHeight, behind = layout.behind)
                val tab = letters.takeIf { geometry.letterTabs && it.startsGroup(index) }
                    ?.let { CardFileTab(it.groups[index], on = it.groups[index] == letters.groups.first()) }
                LibraryCardFileCard(
                    title = content.itemTitle(item),
                    front = index == 0,
                    tab = tab,
                    size = size,
                    dim = { slot.dim },
                    ring = { slot.ring },
                    modifier = Modifier
                        .offset(y = layout.cardTop.dp)
                        .zIndex(-index.toFloat())
                        .cardFileLayer(cardHeightPx) { slot },
                    trailing = content.itemTrailing?.invoke(item),
                ) { content.body(this, item, size, cardFileNarrow(layout.cardWidth)) }
            }
        }
    }
}
