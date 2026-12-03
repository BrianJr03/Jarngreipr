package jr.brian.jarnfe.library

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeView
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColorStore
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import jr.brian.jarnfe.themes.JarnActiveTheme
import jr.brian.jarnfe.themes.rememberJarnActiveTheme

/** Implemented by the host Application so :jarnfe never depends on :app. */
interface JarnBoxColorsProvider {
    val jarnBoxColors: JarnBoxColorStore
}

internal fun Context.jarnBoxColorsOrNull(): JarnBoxColorStore? =
    (applicationContext as? JarnBoxColorsProvider)?.jarnBoxColors

/** The player's box colours as they change, or null on a host without them. */
@Composable
internal fun rememberJarnBoxColors(): State<JarnBoxColors>? {
    val context = LocalContext.current
    val store = remember(context) { context.jarnBoxColorsOrNull() } ?: return null
    return store.state.collectAsState()
}

/** The box colour the player chose for [item]: a game's own, else its system's. Null keeps the automatic colour. */
internal fun JarnBoxColors.forItem(item: Any): JarnBoxColor? = when (item) {
    is JarnLibraryGame -> forGame(item.id, item.systemId)
    is JarnLibrarySystem -> forSystem(item.id)
    else -> null
}

/** These colours with the player's [box] on the body and its text colour on the title. The band keeps its branding. */
internal fun StacksSpineColors.withBoxColor(box: JarnBoxColor?): StacksSpineColors =
    if (box == null) this else copy(body = Color(box.argb), title = if (box.darkText) JarnCaseDark else JarnCaseLight)

/** Whether any of [views] draws spines under the active layout, so box colours have somewhere to show. */
internal fun JarnActiveTheme.showsStacks(vararg views: ThemeView): Boolean = views.any { view ->
    (forView(view).viewSpec(view)?.primary as? ThemePrimary.Shelf)?.spine != null
}

/** [JarnActiveTheme.showsStacks] for the layout on screen. */
@Composable
internal fun rememberStacksShowing(vararg views: ThemeView): Boolean = rememberJarnActiveTheme().showsStacks(*views)
