package jr.brian.jarnfe.themes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jr.brian.frontend.look.themes.EsdeThemeFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Scrolling past a row doesn't start a read; resting on it this long does. */
internal const val ESDE_PREVIEW_DEBOUNCE_MS = 400L

/**
 * The live preview for the focused theme in Import from ES-DE (#600). A theme already read shows
 * at once; any other is read after [debounceMs], and moving on cancels that. The last preview
 * stays up while the next one loads. No focus shows nothing, so the preview falls back to the
 * player's own layout; that waits one dispatch, so moving between rows never flashes it.
 */
internal class JarnEsdeFocusPreview(
    private val reads: JarnEsdeThemeReads,
    private val scope: CoroutineScope,
    private val debounceMs: Long = ESDE_PREVIEW_DEBOUNCE_MS,
) {
    var shown by mutableStateOf<JarnThemeEntry?>(null)
        private set

    /** The theme being read for the first time, for the preview's Loading line. */
    var loading by mutableStateOf<EsdeThemeFolder?>(null)
        private set

    private var focused: EsdeThemeFolder? = null
    private var job: Job? = null

    fun focus(theme: EsdeThemeFolder?) {
        if (theme == focused) return
        focused = theme
        job?.cancel()
        loading = null
        if (theme == null) {
            job = scope.launch { shown = null }
            return
        }
        job = scope.launch {
            reads.cachedPreview(theme)?.let {
                shown = it
                return@launch
            }
            loading = theme
            try {
                delay(debounceMs)
                shown = reads.preview(theme)
            } finally {
                if (loading === theme) loading = null
            }
        }
    }

    /** [theme] lost focus. Only clears when nothing else took it first. */
    fun blur(theme: EsdeThemeFolder) {
        if (theme == focused) focus(null)
    }
}

/** The theme Import from ES-DE is reading for the live preview, by name, so the preview can say so. */
internal object JarnEsdePreviewLoading {
    var name by mutableStateOf<String?>(null)
}

/** The reads for one Look, library and ES-DE settings, kept while the app runs so reopening the list is instant. */
internal object JarnEsdeThemeReadsCache {
    private var key: Any? = null
    private var reads: JarnEsdeThemeReads? = null

    fun get(key: Any, create: () -> JarnEsdeThemeReads): JarnEsdeThemeReads =
        reads?.takeIf { this.key == key } ?: create().also {
            this.key = key
            reads = it
        }
}
