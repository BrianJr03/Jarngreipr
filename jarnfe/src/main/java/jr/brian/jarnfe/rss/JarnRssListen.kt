package jr.brian.jarnfe.rss

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import jr.brian.jarnfe.R
import jr.brian.jarnfe.shell.JarnNotices
import kotlinx.coroutines.launch

/** What pressing A on an article does. */
internal enum class JarnRssPress { Read, Play, Pause }

/** The Play or Pause control for an item with audio. */
internal enum class JarnRssListenState(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    Play(R.string.jarnfe_rss_hint_play, R.drawable.ic_jarn_play),
    Pause(R.string.jarnfe_rss_hint_pause, R.drawable.ic_jarn_pause),
}

/** True when [item] is the episode in the RSS player, not media from another app. */
internal fun JarnRssPlayback?.isCurrent(item: JarnRssItem): Boolean =
    this != null && !isSystemMedia && itemId == item.id && feedUrl == item.feedUrl

/** Audio-only items play straight from the list; anything with video opens the reader. */
internal val JarnRssItem.playsFromList: Boolean get() = hasAudio && !hasVideo

internal fun jarnRssListenState(item: JarnRssItem, playback: JarnRssPlayback?): JarnRssListenState =
    if (playback.isCurrent(item) && playback?.isPlaying == true) JarnRssListenState.Pause else JarnRssListenState.Play

internal fun jarnRssListPress(item: JarnRssItem, playback: JarnRssPlayback?): JarnRssPress = when {
    !item.playsFromList -> JarnRssPress.Read
    jarnRssListenState(item, playback) == JarnRssListenState.Pause -> JarnRssPress.Pause
    else -> JarnRssPress.Play
}

@StringRes
internal fun JarnRssPress.label(): Int = when (this) {
    JarnRssPress.Read -> R.string.jarnfe_rss_hint_read
    JarnRssPress.Play -> R.string.jarnfe_rss_hint_play
    JarnRssPress.Pause -> R.string.jarnfe_rss_hint_pause
}

/**
 * Pauses or resumes [item] when it is already in the player, otherwise starts it with [queue] as
 * the skip order. Returns false only when it could not start.
 */
internal suspend fun JarnRssData.listen(
    item: JarnRssItem,
    queue: List<JarnRssItem>,
    playback: JarnRssPlayback?,
): Boolean {
    if (playback.isCurrent(item)) {
        togglePlayPause()
        return true
    }
    return playAudio(item, queue)
}

internal fun interface JarnRssListener {
    fun listen(item: JarnRssItem, queue: List<JarnRssItem>, playback: JarnRssPlayback?)
}

/** [JarnRssData.listen] for a press, showing the failure notice when the item will not play. */
@Composable
internal fun rememberJarnRssListener(data: JarnRssData): JarnRssListener {
    val scope = rememberCoroutineScope()
    return remember(data, scope) {
        JarnRssListener { item, queue, playback ->
            scope.launch {
                if (!data.listen(item, queue, playback)) JarnNotices.show(R.string.jarnfe_rss_notice_play_failed)
            }
        }
    }
}
