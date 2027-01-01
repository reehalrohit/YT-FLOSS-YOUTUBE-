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
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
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
import io.github.ytfloss.data.model.StreamBufferPreset
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.data.preferences.SettingsRepository
import java.io.File
import java.net.URI

/**
 * Normalizes disk cache keys so YouTube googlevideo.com streams still hit cache
 * across token/expire refreshes while keeping media identity params intact.
 */
object StreamCacheKey {
    private val EPHEMERAL_PARAMS = setOf(
        "expire", "sig", "signature", "lsig", "n", "pot", "sparams",
        "mh", "mm", "mn", "ms", "mv", "mvi", "pl", "tx", "txp",
        "rn", "rbuf", "cver", "cpn", "ip", "ipbits", "initcwndbps",
    )

    fun buildKey(rawUrl: String): String {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return rawUrl
        val host = uri.host?.lowercase().orEmpty()
        if (!host.endsWith("googlevideo.com")) return rawUrl
        val query = uri.rawQuery ?: return "https://$host${uri.rawPath.orEmpty()}"
        val stableParams = query.split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val k = pair.substring(0, idx)
                if (k.lowercase() in EPHEMERAL_PARAMS) null else pair
            }
            .sorted()
            .joinToString("&")
        return if (stableParams.isEmpty()) {
            "https://$host${uri.rawPath.orEmpty()}"
        } else {
            "https://$host${uri.rawPath.orEmpty()}?$stableParams"
        }
    }
}

/**
 * Process-wide 256 MB LRU disk cache for non-live VOD & Music streams so replays
 * and backward/forward seeks load instantly without re-downloading bytes.
 */
@OptIn(UnstableApi::class)
object StreamCacheHolder {
    const val MAX_CACHE_BYTES: Long = 256L * 1024L * 1024L
    private const val CACHE_DIR_NAME = "media_stream_buffer"

    @Volatile
    private var cache: SimpleCache? = null

    @Synchronized
    fun getOrCreate(context: Context): SimpleCache? {
        cache?.let { return it }
        return runCatching {
            val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
            val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
            SimpleCache(dir, evictor, dbProvider).also { cache = it }
        }.getOrNull()
    }

    @Synchronized
    fun getUsedBytes(context: Context): Long {
        return cache?.cacheSpace ?: runCatching {
            val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    @Synchronized
    fun clear(context: Context) {
        val active = cache
        if (active != null) {
            runCatching {
                active.keys.toList().forEach { key ->
                    runCatching { active.removeResource(key) }
                }
            }
        } else {
            runCatching {
                File(context.applicationContext.cacheDir, CACHE_DIR_NAME).deleteRecursively()
            }
        }
    }

    fun wrapDataSourceFactory(context: Context, upstream: DataSource.Factory): DataSource.Factory {
        val simpleCache = getOrCreate(context) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory(CacheKeyFactory { spec ->
                val raw = spec.key ?: spec.uri.toString()
                StreamCacheKey.buildKey(raw)
            })
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}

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

    @Volatile
    private var activePreset: StreamBufferPreset = StreamBufferPreset.BALANCED

    fun currentBufferPreset(): StreamBufferPreset = activePreset

    @OptIn(UnstableApi::class)
    fun getOrCreate(context: Context): ExoPlayer {
        return player ?: synchronized(this) {
            player ?: run {
                val appContext = context.applicationContext
                val selector = DefaultTrackSelector(appContext).apply {
                    setParameters(
                        buildUponParameters()
                            .setAllowVideoMixedMimeTypeAdaptiveness(true)
                            .setAllowAudioMixedSampleRateAdaptiveness(true)
                            .setAllowMultipleAdaptiveSelections(true)
                            .setExceedVideoConstraintsIfNecessary(true)
                            .setExceedRendererCapabilitiesIfNecessary(false),
                    )
                }.also { trackSelector = it }
                val preset = SettingsRepository.readBufferPresetSync(appContext)
                activePreset = preset

                // User-configurable RAM buffer profile (prioritize time thresholds for steady playback)
                val loadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ preset.minBufferMs,
                        /* maxBufferMs = */ preset.maxBufferMs,
                        /* bufferForPlaybackMs = */ preset.bufferForPlaybackMs,
                        /* bufferForPlaybackAfterRebufferMs = */ preset.bufferForPlaybackAfterRebufferMs,
                    )
                    .setTargetBufferBytes(preset.targetBufferBytes)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .setBackBuffer(/* backBufferDurationMs = */ preset.backBufferDurationMs, /* retainBackBufferFromKeyframe = */ true)
                    .build()

                val dataSourceFactory = OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory

                val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(appContext)
                    .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    .setEnableDecoderFallback(true)
                    .setAllowedVideoJoiningTimeMs(5_000L)

                ExoPlayer.Builder(appContext, renderersFactory)
                    .setTrackSelector(selector)
                    .setLoadControl(loadControl)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .setSeekParameters(SeekParameters.CLOSEST_SYNC)
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .setPauseAtEndOfMediaItems(false)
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
     * local content/file URIs, or paired progressive video+audio streams — optionally backed
     * by the 256 MB LRU disk stream cache for non-live remote streams.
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
        useDiskCache: Boolean = true,
    ): MediaSource {
        val isLocalUri = primaryUrl.startsWith("content://", ignoreCase = true) ||
            primaryUrl.startsWith("file://", ignoreCase = true)
        val dataSourceFactory: DataSource.Factory = when {
            isLocalUri && context != null -> DefaultDataSource.Factory(
                context.applicationContext,
                OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory,
            )
            !isLocalUri && !isLive && useDiskCache && context != null -> StreamCacheHolder.wrapDataSourceFactory(
                context = context.applicationContext,
                upstream = OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory,
            )
            else -> OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory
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
                    .setTargetOffsetMs(5_000L)
                    .setMinOffsetMs(2_000L)
                    .setMaxOffsetMs(35_000L)
                    .setMinPlaybackSpeed(0.95f)
                    .setMaxPlaybackSpeed(1.06f)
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
        val liveRetryPolicy = androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(
            if (isLive) 6 else 3,
        )

        // Explicit adaptive manifest factories avoid extension-guessing failures on YouTube URLs
        if (inferredMime == StreamDetails.MIME_HLS) {
            return HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .setLoadErrorHandlingPolicy(liveRetryPolicy)
                .createMediaSource(primaryItem)
        }
        if (inferredMime == StreamDetails.MIME_DASH) {
            return DashMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(liveRetryPolicy)
                .setFallbackTargetLiveOffsetMs(4_000L)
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
                    .setLoadErrorHandlingPolicy(liveRetryPolicy)
                    .createMediaSource(primaryItem)
                val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .setLoadErrorHandlingPolicy(liveRetryPolicy)
                    .createMediaSource(MediaItem.fromUri(pairedAudioUrl))
                return MergingMediaSource(true, true, videoSource, audioSource)
            }
        }

        return DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(liveRetryPolicy)
            .createMediaSource(primaryItem)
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

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as? io.github.ytfloss.YtFlossApplication
        if (app != null && !app.isOfficialRelease) {
            stopSelf()
            return
        }
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(io.github.ytfloss.YtFlossApplication.CHANNEL_PLAYBACK)
                .setChannelName(io.github.ytfloss.R.string.notification_channel_playback)
                .build(),
        )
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
        val session = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
        mediaSession = session
        addSession(session)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null ||
            !player.playWhenReady ||
            player.mediaItemCount == 0 ||
            player.playbackState == androidx.media3.common.Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.let { session ->
            removeSession(session)
            session.release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
