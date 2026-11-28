package jr.brian.jarnfe.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What Import from ES-DE shows under its row. The first time a player opens the theme list, the
 * ES-DE theme notice comes first and the list opens once it has gone. Re-imports skip the notice.
 */
@Stable
internal class EsdeImportEntryState(
    private val noticeSeen: () -> Boolean,
    private val markNoticeSeen: () -> Unit,
    returningFromScript: Boolean = false,
) {
    var mode by mutableStateOf<EsdeImportMode?>(null)

    var noticeOpen by mutableStateOf(false)
        private set

    init {
        if (returningFromScript) browse()
    }

    fun toggle() {
        if (mode == null && !noticeOpen) browse() else mode = null
    }

    fun dismissNotice() {
        if (!noticeOpen) return
        markNoticeSeen()
        noticeOpen = false
    }

    fun noticeClosed() {
        if (noticeSeen()) mode = EsdeImportMode.Browse
    }

    private fun browse() {
        if (noticeSeen()) mode = EsdeImportMode.Browse else noticeOpen = true
    }
}
