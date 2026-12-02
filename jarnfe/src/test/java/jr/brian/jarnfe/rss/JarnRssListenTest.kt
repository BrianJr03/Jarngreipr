package jr.brian.jarnfe.rss

import android.app.Activity
import android.content.Context
import jr.brian.jarnfe.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnRssListenTest {

    private val feed = "https://a.test/feed"

    private fun item(id: String, audio: String = "", video: String = "") = JarnRssItem(
        id = id,
        feedUrl = feed,
        title = id,
        link = "",
        description = "",
        dateLabel = "",
        imageUrl = "",
        videoUrl = video,
        audioUrl = audio,
    )

    private val podcast = item("ep1", audio = "https://a.test/ep1.mp3")
    private val other = item("ep2", audio = "https://a.test/ep2.mp3")
    private val video = item("vid", video = "https://a.test/v.mp4")
    private val videoWithAudio = item("both", audio = "https://a.test/b.mp3", video = "https://a.test/b.mp4")
    private val text = item("post")

    private fun playing(of: JarnRssItem, isPlaying: Boolean = true, systemMedia: Boolean = false) = JarnRssPlayback(
        title = of.title,
        artist = null,
        imageUrl = null,
        isPlaying = isPlaying,
        isBuffering = false,
        isSystemMedia = systemMedia,
        itemId = of.id,
        feedUrl = of.feedUrl,
        volume = 1f,
    )

    @Test
    fun `A on an audio-only item plays it`() {
        assertEquals(JarnRssPress.Play, jarnRssListPress(podcast, null))
        assertEquals(JarnRssPress.Play, jarnRssListPress(podcast, playing(other)))
    }

    @Test
    fun `A on the playing item pauses it, and plays it again once paused`() {
        assertEquals(JarnRssPress.Pause, jarnRssListPress(podcast, playing(podcast)))
        assertEquals(JarnRssPress.Play, jarnRssListPress(podcast, playing(podcast, isPlaying = false)))
    }

    @Test
    fun `A on video and text items reads them`() {
        assertEquals(JarnRssPress.Read, jarnRssListPress(video, null))
        assertEquals(JarnRssPress.Read, jarnRssListPress(videoWithAudio, playing(videoWithAudio)))
        assertEquals(JarnRssPress.Read, jarnRssListPress(text, null))
    }

    @Test
    fun `media from another app is never the current item`() {
        val system = playing(podcast, systemMedia = true)
        assertFalse(system.isCurrent(podcast))
        assertEquals(JarnRssPress.Play, jarnRssListPress(podcast, system))
    }

    @Test
    fun `the same id in another feed is not the current item`() {
        val elsewhere = playing(podcast).copy(feedUrl = "https://b.test/feed")
        assertFalse(elsewhere.isCurrent(podcast))
    }

    @Test
    fun `press labels match the hints`() {
        assertEquals(R.string.jarnfe_rss_hint_read, JarnRssPress.Read.label())
        assertEquals(R.string.jarnfe_rss_hint_play, JarnRssPress.Play.label())
        assertEquals(R.string.jarnfe_rss_hint_pause, JarnRssPress.Pause.label())
    }

    @Test
    fun `the reader button shows Pause only while its item plays`() {
        assertEquals(JarnRssListenState.Play, jarnRssListenState(podcast, null))
        assertEquals(JarnRssListenState.Play, jarnRssListenState(podcast, playing(other)))
        assertEquals(JarnRssListenState.Pause, jarnRssListenState(podcast, playing(podcast)))
        assertEquals(JarnRssListenState.Play, jarnRssListenState(podcast, playing(podcast, isPlaying = false)))
        assertEquals(JarnRssListenState.Pause, jarnRssListenState(videoWithAudio, playing(videoWithAudio)))
    }

    @Test
    fun `the reader button uses the play and pause icons and labels`() {
        assertEquals(R.drawable.ic_jarn_play, JarnRssListenState.Play.icon)
        assertEquals(R.string.jarnfe_rss_hint_play, JarnRssListenState.Play.label)
        assertEquals(R.drawable.ic_jarn_pause, JarnRssListenState.Pause.icon)
        assertEquals(R.string.jarnfe_rss_hint_pause, JarnRssListenState.Pause.label)
    }

    @Test
    fun `listen starts a new item with the queue`() = runTest {
        val data = FakeData()
        val queue = listOf(podcast, other, text)
        assertTrue(data.listen(podcast, queue, playing(other)))
        assertEquals(listOf(podcast to queue), data.played)
        assertEquals(0, data.toggles)
    }

    @Test
    fun `listen toggles the current item without restarting it`() = runTest {
        val data = FakeData()
        assertTrue(data.listen(podcast, listOf(podcast), playing(podcast)))
        assertTrue(data.listen(podcast, listOf(podcast), playing(podcast, isPlaying = false)))
        assertEquals(2, data.toggles)
        assertTrue(data.played.isEmpty())
    }

    @Test
    fun `listen reports a failed start`() = runTest {
        val data = FakeData(plays = false)
        assertFalse(data.listen(podcast, listOf(podcast), null))
    }

    private class FakeData(private val plays: Boolean = true) : JarnRssData {
        val played = mutableListOf<Pair<JarnRssItem, List<JarnRssItem>>>()
        var toggles = 0

        override val feeds: Flow<List<JarnRssFeed>> = emptyFlow()
        override val items: Flow<List<JarnRssItem>> = emptyFlow()
        override val historyIds: Flow<List<String>> = emptyFlow()
        override val dateStyle: Flow<JarnRssDateStyle> = emptyFlow()
        override val playback: Flow<JarnRssPlayback?> = emptyFlow()
        override val progress: Flow<JarnRssProgress> = emptyFlow()

        override suspend fun playAudio(item: JarnRssItem, queue: List<JarnRssItem>): Boolean {
            played += item to queue
            return plays
        }

        override fun togglePlayPause() {
            toggles++
        }

        override suspend fun addFeed(url: String) = JarnRssAddResult.Failed
        override suspend fun removeFeed(url: String) = Unit
        override suspend fun refreshFeed(url: String) = false
        override suspend fun refreshAll() = false
        override suspend fun setRefreshInterval(url: String, minutes: Int) = Unit
        override suspend fun reorderFeeds(orderedUrls: List<String>) = Unit
        override fun skip(forward: Boolean) = Unit
        override fun seekBy(deltaMs: Long) = Unit
        override fun stepVolume(delta: Float) = Unit
        override fun recordHistory(itemId: String) = Unit
        override fun setDateStyle(style: JarnRssDateStyle) = Unit
        override fun clearPlayPositions() = Unit
        override fun openLink(host: Activity, url: String) = false
        override fun createVideo(context: Context, url: String): JarnRssVideo = error("unused")
    }
}
