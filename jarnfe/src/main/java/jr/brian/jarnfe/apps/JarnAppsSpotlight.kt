package jr.brian.jarnfe.apps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import jr.brian.jarnfe.spotlight.DeckFocusSource
import jr.brian.jarnfe.spotlight.PublishDeckFocus
import jr.brian.jarnfe.spotlight.SpotlightItem
import jr.brian.jarnfe.spotlight.toSpotlightItem

/** Only Pinned and All apps preview, so the expanded Hidden section and its header show nothing. */
internal fun jarnAppsSpotlightItem(sections: JarnAppSections, focusedKey: String?): SpotlightItem {
    val key = focusedKey ?: return SpotlightItem.None
    val app = sections.pinned.firstOrNull { it.packageName == key }
        ?: sections.all.firstOrNull { it.packageName == key }
    return app?.toSpotlightItem() ?: SpotlightItem.None
}

/** Hands the focused app to Spotlight. [focusedKey] is null while focus is off the list. */
@Composable
internal fun PublishAppsSpotlight(sections: JarnAppSections, focusedKey: String?) {
    val item = remember(sections, focusedKey) { jarnAppsSpotlightItem(sections, focusedKey) }
    PublishDeckFocus(DeckFocusSource.Apps, item)
}
