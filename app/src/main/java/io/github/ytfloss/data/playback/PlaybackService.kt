package io.github.ytfloss.data.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.github.ytfloss.MainActivity
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.SubtitleOption

/**
 * Shared ExoPlayer holder so MainViewModel, PlayerView, MergingMediaSource,
 * subtitles, and MediaSessionService (lock-screen/Bluetooth/notification controls)
 * all operate on the exact same tuned player instance with zero binding lag.
 */
object SharedPlayerHolder {
    @Volatile
    private var player: ExoPlayer? = null

    @Volatile
    private var trackSelector: DefaultTrackSelector? = null

    @OptIn(UnstableApi::class)
    fun getOrCreate(context: Context): ExoPlayer {
        return player ?: synchronized(this) {
            player ?: run {
                val appContext = context.applicationContext
                val selector = DefaultTrackSelector(appContext).also { trackSelector = it }

                // Tuned for fast first-frame startup (VOD & live HLS/DASH) and low rebuffer risk
                val loadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ 15_000,
                        /* maxBufferMs = */ 50_000,
                        /* bufferForPlaybackMs = */ 1_500,
                        /* bufferForPlaybackAfterRebufferMs = */ 3_000,
                    )
                    .setBackBuffer(/* backBufferDurationMs = */ 10_000, /* retainBackBufferFromKeyframe = */ true)
                    .build()

                val dataSourceFactory = OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory

                ExoPlayer.Builder(appContext)
                    .setTrackSelector(selector)
                    .setLoadControl(loadControl)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .setSeekParameters(SeekParameters.CLOSEST_SYNC)
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                            .setUsage(C.USAGE_MEDIA)
                            .build(),
                        true,
                    )
                    .setHandleAudioBecomingNoisy(true)
                    .build()
                    .also { player = it }
            }
        }
    }

    /**
     * Caps adaptive HLS/DASH video height according to the user's Wi-Fi / mobile quality setting.
     */
    @OptIn(UnstableApi::class)
    fun applyMaxVideoHeight(maxHeight: Int) {
        val selector = trackSelector ?: return
        val params = selector.buildUponParameters()
        if (maxHeight > 0) {
            params.setMaxVideoSize(Int.MAX_VALUE, maxHeight)
        } else {
            params.clearVideoSizeConstraints()
        }
        selector.setParameters(params)
    }

    /**
     * Builds the correct Media3 MediaSource for HLS, DASH, live streams, progressive VOD,
     * or paired progressive video+audio streams — never wraps HLS/DASH manifests inside
     * ProgressiveMediaSource.
     */
    @OptIn(UnstableApi::class)
    fun buildMediaSource(
        primaryUrl: String,
        pairedAudioUrl: String?,
        subtitle: SubtitleOption?,
        isLive: Boolean,
        metadata: MediaMetadata,
        hlsUrlHint: String? = null,
        dashUrlHint: String? = null,
        context: Context? = null,
    ): MediaSource {
        val isLocalUri = primaryUrl.startsWith("content://", ignoreCase = true) ||
            primaryUrl.startsWith("file://", ignoreCase = true)
        val dataSourceFactory = if (isLocalUri && context != null) {
            androidx.media3.datasource.DefaultDataSource.Factory(
                context.applicationContext,
                OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory,
            )
        } else {
            OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory
        }
        val inferredMime = if (isLocalUri) null else StreamDetails.inferStreamMimeType(
            url = primaryUrl,
            hlsUrlHint = hlsUrlHint,
            dashUrlHint = dashUrlHint,
        )

        val itemBuilder = MediaItem.Builder()
            .setUri(primaryUrl)
            .setMediaMetadata(metadata)

        when (inferredMime) {
            StreamDetails.MIME_HLS -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            StreamDetails.MIME_DASH -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        }

        if (isLive) {
            itemBuilder.setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(4_000L)
                    .setMinOffsetMs(1_500L)
                    .setMaxOffsetMs(30_000L)
                    .setMinPlaybackSpeed(0.97f)
                    .setMaxPlaybackSpeed(1.03f)
                    .build(),
            )
        }

        if (subtitle != null && subtitle.url.isNotBlank()) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(subtitle.mimeType)
                .setLanguage(subtitle.languageCode)
                .setLabel(subtitle.languageName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            itemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }

        val primaryItem = itemBuilder.build()

        // Explicit adaptive manifest factories avoid extension-guessing failures on YouTube URLs
        if (inferredMime == StreamDetails.MIME_HLS) {
            return HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(primaryItem)
        }
        if (inferredMime == StreamDetails.MIME_DASH) {
            return DashMediaSource.Factory(dataSourceFactory)
                .createMediaSource(primaryItem)
        }

        if (!pairedAudioUrl.isNullOrBlank()) {
            val audioMime = StreamDetails.inferStreamMimeType(
                url = pairedAudioUrl,
                hlsUrlHint = hlsUrlHint,
                dashUrlHint = dashUrlHint,
            )
            if (audioMime == null) {
                val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(primaryItem)
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(pairedAudioUrl))
                return MergingMediaSource(videoSource, audioSource)
            }
        }

        return DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(primaryItem)
    }

    fun release() {
        synchronized(this) {
            player?.release()
            player = null
            trackSelector = null
        }
    }
}

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as? io.github.ytfloss.YtFlossApplication
        if (app != null && !app.isOfficialRelease) {
            stopSelf()
            return
        }
        val player = SharedPlayerHolder.getOrCreate(this)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
