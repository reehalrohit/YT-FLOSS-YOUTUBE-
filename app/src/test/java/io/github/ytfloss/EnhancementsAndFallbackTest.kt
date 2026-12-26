package io.github.ytfloss

import io.github.ytfloss.data.community.BackupHistoryItem
import io.github.ytfloss.data.community.BackupPlaylist
import io.github.ytfloss.data.community.BackupSavedVideo
import io.github.ytfloss.data.community.BackupSubscription
import io.github.ytfloss.data.community.FullBackupCodec
import io.github.ytfloss.data.community.FullBackupPayload
import io.github.ytfloss.data.community.LocalRecommendationEngine
import io.github.ytfloss.data.community.LrclibClient
import io.github.ytfloss.data.community.UpdateChecker
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.StreamOption
import io.github.ytfloss.data.model.VideoItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancementsAndFallbackTest {

    private fun fakeDetails(engine: StreamEngine, videoStreams: List<StreamOption> = emptyList()) = StreamDetails(
        id = "aqz-KE-bpKQ",
        url = "https://youtube.com/watch?v=aqz-KE-bpKQ",
        title = "Sample",
        description = "",
        channelName = "Channel",
        channelUrl = "",
        channelAvatarUrl = null,
        subscriberCount = -1L,
        thumbnailUrl = null,
        viewCount = 100L,
        likeCount = 10L,
        uploadedText = "",
        durationSeconds = 120L,
        isLive = false,
        videoStreams = videoStreams,
        resolvedBy = engine,
    )

    @Test
    fun parseLrc_parsesSyncedLinesInOrder() {
        val raw = """
            [00:15.50]Second line
            [00:02.10]First line
            [01:05.000]Third line
            [00:30.00]
        """.trimIndent()

        val lines = LrclibClient.parseLrc(raw)
        assertEquals(3, lines.size)
        assertEquals(2_100L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(15_500L, lines[1].timeMs)
        assertEquals(65_000L, lines[2].timeMs)
    }

    @Test
    fun cleanTrackTitle_removesOfficialVideoNoise() {
        assertEquals("Midnight City", LrclibClient.cleanTrackTitle("Midnight City (Official Music Video)"))
        assertEquals("Dreams", LrclibClient.cleanTrackTitle("Dreams [4K Remastered]"))
    }

    @Test
    fun updateChecker_comparesSemverProperly() {
        assertTrue(UpdateChecker.isNewerVersion("0.1.2", "v0.2.0"))
        assertTrue(UpdateChecker.isNewerVersion("0.1.2", "v0.1.10"))
        assertFalse(UpdateChecker.isNewerVersion("0.2.0", "v0.2.0"))
        assertFalse(UpdateChecker.isNewerVersion("0.2.1", "v0.2.0"))
    }

    @Test
    fun localRecommendationEngine_boostsSubscribedAndLikedTopics() {
        val subs = listOf(SubscriptionEntity("https://youtube.com/@kotlin", "Kotlin Official", avatarUrl = null))
        val history = listOf(
            VideoItem("old1", "u1", "Jetpack Compose Tips", "Android Dev"),
        )
        val liked = listOf(
            VideoItem("lk1", "u2", "Kotlin Coroutines Deep Dive", "Kotlin Official"),
        )
        val candidates = listOf(
            VideoItem("c1", "u3", "Cooking Pasta Recipe", "Chef Channel"),
            VideoItem("c2", "u4", "Kotlin Compose Flows Tutorial", "Kotlin Official"),
            VideoItem("old1", "u1", "Jetpack Compose Tips", "Android Dev"),
        )
        val ranked = LocalRecommendationEngine.rankVideos(candidates, history, liked, subs)
        assertEquals("c2", ranked.first().id)

        val profile = LocalRecommendationEngine.buildTasteProfile(history, liked, subs)
        assertTrue(profile.totalSignals == 3)
        assertEquals("Kotlin Official", profile.topChannels.first().first)
    }

    @Test
    fun fullBackupCodec_roundTripsSubscriptionsHistorySavedAndPlaylists() {
        val payload = FullBackupPayload(
            subscriptions = listOf(BackupSubscription("https://youtube.com/@blender", "Blender")),
            savedVideos = listOf(BackupSavedVideo("v1", "watch_later", "https://youtu.be/v1", "Big Buck Bunny", "Blender")),
            history = listOf(BackupHistoryItem("v1", "https://youtu.be/v1", "Big Buck Bunny", "Blender", positionMs = 45_000L)),
            playlists = listOf(BackupPlaylist("Favorites", "Best clips", listOf(BackupSavedVideo("v1", "playlist", "https://youtu.be/v1", "Big Buck Bunny", "Blender")))),
        )
        val encoded = FullBackupCodec.encode(payload)
        val decoded = FullBackupCodec.decode(encoded).getOrThrow()
        assertEquals(1, decoded.subscriptions.size)
        assertEquals(45_000L, decoded.history.first().positionMs)
        assertEquals("Favorites", decoded.playlists.first().name)
    }

    @Test
    fun bestPlaybackSource_pairsVideoOnly1080pWithBestAudio() {
        val details = fakeDetails(
            StreamEngine.NEWPIPE,
            videoStreams = listOf(
                StreamOption("https://v/1080", "1080p", "MP4", height = 1080, isVideoOnly = true),
                StreamOption("https://v/720", "720p", "MP4", height = 720, isVideoOnly = false),
            ),
        ).copy(
            audioStreams = listOf(
                StreamOption("https://a/128", "128k", "M4A", bitrateKbps = 128, isAudioOnly = true),
                StreamOption("https://a/256", "256k", "M4A", bitrateKbps = 256, isAudioOnly = true),
            ),
        )

        val (vUrl, aUrl) = details.bestPlaybackSource(preferredHeight = 1080, audioOnly = false)
        assertEquals("https://v/1080", vUrl)
        assertEquals("https://a/256", aUrl)
    }

    @Test
    fun resolveWithFallback_autoFallsBackFromNewPipeToYtDlp() = runTest {
        val ytDetails = fakeDetails(
            StreamEngine.YTDLP,
            videoStreams = listOf(StreamOption("https://yt/720", "720p", "MP4", height = 720)),
        )
        val result = MediaRepository.resolveWithFallback(
            preferredEngine = StreamEngine.AUTO,
            fetchNewPipe = { error("NewPipe blocked") },
            fetchYtDlp = { ytDetails },
        )
        assertTrue(result.isSuccess)
        assertEquals(StreamEngine.YTDLP, result.getOrNull()?.resolvedBy)
    }
}
