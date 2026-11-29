package jr.brian.jarnfe.settings

import android.content.Context
import jr.brian.jarnfe.R

/**
 * Puts this release's new features above [patchNotes], as Markdown, for both What's New views.
 * The highlights only show in the release they were written for, so a later version never
 * shows stale ones.
 */
fun jarnWithWhatsNewHighlights(context: Context, patchNotes: String): String {
    val res = context.resources
    val release = res.getString(R.string.jarnfe_whats_new_highlights_release)
    if (!isHighlightsRelease(context.installedVersionName(), release)) return patchNotes
    val highlights = jarnWhatsNewHighlightsMarkdown(
        title = res.getString(R.string.jarnfe_whats_new_highlights_title),
        items = res.getStringArray(R.array.jarnfe_whats_new_highlights).toList(),
    )
    return if (highlights.isEmpty()) patchNotes else "$highlights\n\n$patchNotes"
}

private fun Context.installedVersionName(): String =
    runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()

internal fun jarnWhatsNewHighlightsMarkdown(title: String, items: List<String>): String {
    if (items.isEmpty()) return ""
    return buildString {
        append("**").append(title).append("**")
        items.forEach { append("\n- ").append(it) }
    }
}

/** True when [versionName] (like 4.4.0, 4.4.1h-rc or 4.4.0-debug) is in [release] (like 4.4). */
internal fun isHighlightsRelease(versionName: String, release: String): Boolean {
    val wanted = release.trim().split('.').filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return false
    val parts = versionName.trim().split('.', '-', 'h').take(wanted.size)
    return parts == wanted
}
