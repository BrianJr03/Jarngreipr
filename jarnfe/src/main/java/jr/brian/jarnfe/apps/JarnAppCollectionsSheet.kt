package jr.brian.jarnfe.apps

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.core.ui.focus.JarnRevealScrollTop
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.canvas.CanvasModalSheet
import jr.brian.jarnfe.canvas.CanvasSheetListMaxHeight
import jr.brian.jarnfe.launch.CollectionPickerPage
import jr.brian.jarnfe.launch.rememberMemberCollections
import jr.brian.jarnfe.library.JarnCollectionMember
import jr.brian.jarnfe.library.JarnCollectionSource
import jr.brian.jarnfe.library.JarnLibrary

/** The options menu's way into the picker, showing how many collections hold the app. */
@Composable
internal fun JarnAppCollectionsRow(
    packageName: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    source: JarnCollectionSource = JarnLibrary.source.collections,
) {
    val count = rememberMemberCollections(source, JarnCollectionMember.App(packageName))?.size
    JarnValueRow(
        label = stringResource(R.string.jarnfe_app_add_to_collection),
        value = count?.toString().orEmpty(),
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
    )
}

/** The game picker for an app: New collection first, then a check per collection. B goes back. */
@Composable
internal fun JarnAppCollectionsSheet(
    packageName: String,
    onClose: () -> Unit,
    source: JarnCollectionSource = JarnLibrary.source.collections,
) {
    val first = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val member = remember(packageName) { JarnCollectionMember.App(packageName) }
    CanvasModalSheet(stringResource(R.string.jarnfe_section_collections), first, onClose) {
        JarnRevealScrollTop(scroll) {
            CollectionPickerPage(
                member = member,
                firstFocus = first,
                source = source,
                listModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = CanvasSheetListMaxHeight)
                    .verticalScroll(scroll)
                    .padding(vertical = JarnTheme.space.focusEdge),
                heading = { JarnAppCollectionsSupporting() },
            )
        }
    }
}

@Composable
private fun JarnAppCollectionsSupporting() {
    JarnText(
        text = stringResource(R.string.jarnfe_app_collections_supporting),
        style = JarnTheme.type.body,
        color = JarnTheme.colors.textMid,
        maxLines = 3,
    )
}

