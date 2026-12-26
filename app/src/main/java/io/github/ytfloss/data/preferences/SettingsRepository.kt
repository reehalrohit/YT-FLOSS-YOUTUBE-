package io.github.ytfloss.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.SponsorAction
import io.github.ytfloss.data.model.StreamBufferPreset
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.ThemeOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "yt_floss_settings")

data class UserSettings(
    // Engines & Quality
    val streamEngine: StreamEngine = StreamEngine.AUTO,
    val downloadEngine: DownloadEngine = DownloadEngine.YTDLP,
    val preferredQualityHeight: Int = 720,
    val mobileQualityHeight: Int = 480,
    val preferredCodec: io.github.ytfloss.data.model.VideoCodecPreference = io.github.ytfloss.data.model.VideoCodecPreference.AUTO,
    val preferredCaptionLang: String = "",
    val streamBufferPreset: StreamBufferPreset = StreamBufferPreset.BALANCED,
    val streamCacheEnabled: Boolean = true,
    val showBufferIndicator: Boolean = true,
    val defaultDownloadQuality: String = "1080p",
    val wifiOnlyDownloads: Boolean = false,
    val embedSubtitles: Boolean = true,
    val downloadEmbedThumbnail: Boolean = true,
    val downloadIncludeChannel: Boolean = false,
    val ytDlpCustomArgs: String = "",
    // Playback & Gestures
    val backgroundPlayback: Boolean = true,
    val autoPlayNext: Boolean = true,
    val autoResumeEnabled: Boolean = true,
    val skipSilenceEnabled: Boolean = false,
    val defaultPlaybackSpeed: Float = 1.0f,
    val seekStepSeconds: Int = 10,
    val enableDoubleTapSeek: Boolean = true,
    val enableSwipeGestures: Boolean = true,
    // Interface & Feed Visibility
    val theme: ThemeOption = ThemeOption.OLED_BLACK,
    val defaultStartTab: String = "home",
    val contentCountry: String = "IN",
    val hideShortsTab: Boolean = false,
    val hideMusicTab: Boolean = false,
    val filterShortsFromFeeds: Boolean = false,
    val showContinueWatching: Boolean = true,
    val compactFeedCards: Boolean = false,
    val hideComments: Boolean = false,
    val hideRelatedVideos: Boolean = false,
    // Community Enhancements
    val sponsorBlockEnabled: Boolean = true,
    val sponsorBlockBaseUrl: String = "https://sponsor.ajay.app",
    val sponsorActionMode: SponsorAction = SponsorAction.AUTO_SKIP,
    val sponsorIntroAction: SponsorAction = SponsorAction.MANUAL_PROMPT,
    val sponsorFillerAction: SponsorAction = SponsorAction.OFF,
    val rydEnabled: Boolean = true,
    val deArrowEnabled: Boolean = false,
    // Privacy, Filters & Updates
    val pauseWatchHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val accountSyncEnabled: Boolean = true,
    val secureScreenEnabled: Boolean = false,
    val blockedKeywords: String = "",
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateTag: String = "",
    // Crash Reporting
    val autoSendCrashReports: Boolean = false,
    val crashReportWebhookUrl: String = "",
    val crashPromptOnLaunch: Boolean = true,
    // Music, Audio Effects & Last.fm
    val eqEnabled: Boolean = false,
    val eqPreset: String = "Flat",
    val eqBandLevels: String = "",
    val bassBoostStrength: Int = 0,
    val crossfadeSeconds: Int = 0,
    val lyricsOffsetMs: Long = 0L,
    val smartReplaceEnabled: Boolean = true,
    val lastFmEnabled: Boolean = false,
    val lastFmUsername: String = "",
) {
    fun actionForCategory(category: String): SponsorAction {
        if (!sponsorBlockEnabled) return SponsorAction.OFF
        return when (category) {
            "intro", "outro", "preview", "interaction" -> sponsorIntroAction
            "filler", "music_offtopic" -> sponsorFillerAction
            else -> sponsorActionMode
        }
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val STREAM_ENGINE = stringPreferencesKey("stream_engine")
        val DOWNLOAD_ENGINE = stringPreferencesKey("download_engine")
        val PREFERRED_QUALITY = intPreferencesKey("preferred_quality_height")
        val MOBILE_QUALITY = intPreferencesKey("mobile_quality_height")
        val PREFERRED_CODEC = stringPreferencesKey("preferred_codec")
        val PREFERRED_CAPTION_LANG = stringPreferencesKey("preferred_caption_lang")
        val STREAM_BUFFER_PRESET = stringPreferencesKey("stream_buffer_preset")
        val STREAM_CACHE_ENABLED = booleanPreferencesKey("stream_cache_enabled")
        val SHOW_BUFFER_INDICATOR = booleanPreferencesKey("show_buffer_indicator")
        val DOWNLOAD_QUALITY = stringPreferencesKey("default_download_quality")
        val WIFI_ONLY_DL = booleanPreferencesKey("wifi_only_downloads")
        val EMBED_SUBS = booleanPreferencesKey("embed_subtitles")
        val DL_EMBED_THUMB = booleanPreferencesKey("download_embed_thumbnail")
        val DL_INCLUDE_CHANNEL = booleanPreferencesKey("download_include_channel")
        val YTDLP_CUSTOM_ARGS = stringPreferencesKey("ytdlp_custom_args")

        val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val AUTO_RESUME = booleanPreferencesKey("auto_resume_enabled")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence_enabled")
        val DEFAULT_SPEED = floatPreferencesKey("default_playback_speed")
        val SEEK_STEP = intPreferencesKey("seek_step_seconds")
        val DOUBLE_TAP_SEEK = booleanPreferencesKey("enable_double_tap_seek")
        val SWIPE_GESTURES = booleanPreferencesKey("enable_swipe_gestures")

        val THEME = stringPreferencesKey("theme")
        val DEFAULT_START_TAB = stringPreferencesKey("default_start_tab")
        val CONTENT_COUNTRY = stringPreferencesKey("content_country")
        val HIDE_SHORTS_TAB = booleanPreferencesKey("hide_shorts_tab")
        val HIDE_MUSIC_TAB = booleanPreferencesKey("hide_music_tab")
        val FILTER_SHORTS_FEEDS = booleanPreferencesKey("filter_shorts_feeds")
        val SHOW_CONTINUE_WATCHING = booleanPreferencesKey("show_continue_watching")
        val COMPACT_FEED_CARDS = booleanPreferencesKey("compact_feed_cards")
        val HIDE_COMMENTS = booleanPreferencesKey("hide_comments")
        val HIDE_RELATED = booleanPreferencesKey("hide_related_videos")

        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block_enabled")
        val SPONSOR_BASE_URL = stringPreferencesKey("sponsor_block_base_url")
        val SPONSOR_ACTION = stringPreferencesKey("sponsor_action_mode")
        val SPONSOR_INTRO_ACTION = stringPreferencesKey("sponsor_intro_action")
        val SPONSOR_FILLER_ACTION = stringPreferencesKey("sponsor_filler_action")
        val RYD = booleanPreferencesKey("ryd_enabled")
        val DEARROW = booleanPreferencesKey("dearrow_enabled")

        val PAUSE_WATCH_HISTORY = booleanPreferencesKey("pause_watch_history")
        val PAUSE_SEARCH_HISTORY = booleanPreferencesKey("pause_search_history")
        val ACCOUNT_SYNC_ENABLED = booleanPreferencesKey("account_sync_enabled")
        val SECURE_SCREEN = booleanPreferencesKey("secure_screen_enabled")
        val BLOCKED_KEYWORDS = stringPreferencesKey("blocked_keywords")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        val AUTO_SEND_CRASH_REPORTS = booleanPreferencesKey("auto_send_crash_reports")
        val CRASH_WEBHOOK_URL = stringPreferencesKey("crash_report_webhook_url")
        val CRASH_PROMPT_ON_LAUNCH = booleanPreferencesKey("crash_prompt_on_launch")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val LYRICS_OFFSET_MS = longPreferencesKey("lyrics_offset_ms")
        val SMART_REPLACE_ENABLED = booleanPreferencesKey("smart_replace_enabled")
        val LASTFM_ENABLED = booleanPreferencesKey("lastfm_enabled")
        val LASTFM_USERNAME = stringPreferencesKey("lastfm_username")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            streamEngine = p[Keys.STREAM_ENGINE]?.let { runCatching { StreamEngine.valueOf(it) }.getOrNull() } ?: StreamEngine.AUTO,
            downloadEngine = p[Keys.DOWNLOAD_ENGINE]?.let { runCatching { DownloadEngine.valueOf(it) }.getOrNull() } ?: DownloadEngine.YTDLP,
            preferredQualityHeight = p[Keys.PREFERRED_QUALITY] ?: 720,
            mobileQualityHeight = p[Keys.MOBILE_QUALITY] ?: 480,
            preferredCodec = p[Keys.PREFERRED_CODEC]?.let {
                runCatching { io.github.ytfloss.data.model.VideoCodecPreference.valueOf(it) }.getOrNull()
            } ?: io.github.ytfloss.data.model.VideoCodecPreference.AUTO,
            preferredCaptionLang = p[Keys.PREFERRED_CAPTION_LANG].orEmpty(),
            streamBufferPreset = p[Keys.STREAM_BUFFER_PRESET]?.let {
                runCatching { StreamBufferPreset.valueOf(it) }.getOrNull()
            } ?: StreamBufferPreset.BALANCED,
            streamCacheEnabled = p[Keys.STREAM_CACHE_ENABLED] ?: true,
            showBufferIndicator = p[Keys.SHOW_BUFFER_INDICATOR] ?: true,
            defaultDownloadQuality = p[Keys.DOWNLOAD_QUALITY] ?: "1080p",
            wifiOnlyDownloads = p[Keys.WIFI_ONLY_DL] ?: false,
            embedSubtitles = p[Keys.EMBED_SUBS] ?: true,
            downloadEmbedThumbnail = p[Keys.DL_EMBED_THUMB] ?: true,
            downloadIncludeChannel = p[Keys.DL_INCLUDE_CHANNEL] ?: false,
            ytDlpCustomArgs = p[Keys.YTDLP_CUSTOM_ARGS].orEmpty(),

            backgroundPlayback = p[Keys.BACKGROUND_PLAYBACK] ?: true,
            autoPlayNext = p[Keys.AUTO_PLAY_NEXT] ?: true,
            autoResumeEnabled = p[Keys.AUTO_RESUME] ?: true,
            skipSilenceEnabled = p[Keys.SKIP_SILENCE] ?: false,
            defaultPlaybackSpeed = p[Keys.DEFAULT_SPEED] ?: 1.0f,
            seekStepSeconds = p[Keys.SEEK_STEP] ?: 10,
            enableDoubleTapSeek = p[Keys.DOUBLE_TAP_SEEK] ?: true,
            enableSwipeGestures = p[Keys.SWIPE_GESTURES] ?: true,

            theme = p[Keys.THEME]?.let { id -> ThemeOption.entries.firstOrNull { it.id == id } } ?: ThemeOption.OLED_BLACK,
            defaultStartTab = p[Keys.DEFAULT_START_TAB] ?: "home",
            contentCountry = p[Keys.CONTENT_COUNTRY] ?: "IN",
            hideShortsTab = p[Keys.HIDE_SHORTS_TAB] ?: false,
            hideMusicTab = p[Keys.HIDE_MUSIC_TAB] ?: false,
            filterShortsFromFeeds = p[Keys.FILTER_SHORTS_FEEDS] ?: false,
            showContinueWatching = p[Keys.SHOW_CONTINUE_WATCHING] ?: true,
            compactFeedCards = p[Keys.COMPACT_FEED_CARDS] ?: false,
            hideComments = p[Keys.HIDE_COMMENTS] ?: false,
            hideRelatedVideos = p[Keys.HIDE_RELATED] ?: false,

            sponsorBlockEnabled = p[Keys.SPONSOR_BLOCK] ?: true,
            sponsorBlockBaseUrl = p[Keys.SPONSOR_BASE_URL] ?: "https://sponsor.ajay.app",
            sponsorActionMode = p[Keys.SPONSOR_ACTION]?.let { runCatching { SponsorAction.valueOf(it) }.getOrNull() } ?: SponsorAction.AUTO_SKIP,
            sponsorIntroAction = p[Keys.SPONSOR_INTRO_ACTION]?.let { runCatching { SponsorAction.valueOf(it) }.getOrNull() } ?: SponsorAction.MANUAL_PROMPT,
            sponsorFillerAction = p[Keys.SPONSOR_FILLER_ACTION]?.let { runCatching { SponsorAction.valueOf(it) }.getOrNull() } ?: SponsorAction.OFF,
            rydEnabled = p[Keys.RYD] ?: true,
            deArrowEnabled = p[Keys.DEARROW] ?: false,

            pauseWatchHistory = p[Keys.PAUSE_WATCH_HISTORY] ?: false,
            pauseSearchHistory = p[Keys.PAUSE_SEARCH_HISTORY] ?: false,
            accountSyncEnabled = p[Keys.ACCOUNT_SYNC_ENABLED] ?: true,
            secureScreenEnabled = p[Keys.SECURE_SCREEN] ?: false,
            blockedKeywords = p[Keys.BLOCKED_KEYWORDS].orEmpty(),
            autoCheckUpdates = p[Keys.AUTO_CHECK_UPDATES] ?: true,
            skippedUpdateTag = p[Keys.SKIPPED_UPDATE_TAG].orEmpty(),
            autoSendCrashReports = p[Keys.AUTO_SEND_CRASH_REPORTS] ?: false,
            crashReportWebhookUrl = p[Keys.CRASH_WEBHOOK_URL].orEmpty(),
            crashPromptOnLaunch = p[Keys.CRASH_PROMPT_ON_LAUNCH] ?: true,

            eqEnabled = p[Keys.EQ_ENABLED] ?: false,
            eqPreset = p[Keys.EQ_PRESET] ?: "Flat",
            eqBandLevels = p[Keys.EQ_BAND_LEVELS].orEmpty(),
            bassBoostStrength = (p[Keys.BASS_BOOST_STRENGTH] ?: 0).coerceIn(0, 1000),
            crossfadeSeconds = (p[Keys.CROSSFADE_SECONDS] ?: 0).coerceIn(0, 12),
            lyricsOffsetMs = p[Keys.LYRICS_OFFSET_MS] ?: 0L,
            smartReplaceEnabled = p[Keys.SMART_REPLACE_ENABLED] ?: true,
            lastFmEnabled = p[Keys.LASTFM_ENABLED] ?: false,
            lastFmUsername = p[Keys.LASTFM_USERNAME].orEmpty(),
        )
    }

    suspend fun setStreamEngine(engine: StreamEngine) { context.dataStore.edit { it[Keys.STREAM_ENGINE] = engine.name } }
    suspend fun setDownloadEngine(engine: DownloadEngine) { context.dataStore.edit { it[Keys.DOWNLOAD_ENGINE] = engine.name } }
    suspend fun setPreferredQuality(height: Int) { context.dataStore.edit { it[Keys.PREFERRED_QUALITY] = height } }
    suspend fun setMobileQuality(height: Int) { context.dataStore.edit { it[Keys.MOBILE_QUALITY] = height } }
    suspend fun setPreferredCodec(codec: io.github.ytfloss.data.model.VideoCodecPreference) { context.dataStore.edit { it[Keys.PREFERRED_CODEC] = codec.name } }
    suspend fun setPreferredCaptionLang(lang: String) { context.dataStore.edit { it[Keys.PREFERRED_CAPTION_LANG] = lang } }
    suspend fun setStreamBufferPreset(preset: StreamBufferPreset) {
        context.dataStore.edit { it[Keys.STREAM_BUFFER_PRESET] = preset.name }
        context.getSharedPreferences(BUFFER_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(BUFFER_PRESET_KEY, preset.name)
            .apply()
    }
    suspend fun setStreamCacheEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.STREAM_CACHE_ENABLED] = enabled } }
    suspend fun setShowBufferIndicator(enabled: Boolean) { context.dataStore.edit { it[Keys.SHOW_BUFFER_INDICATOR] = enabled } }
    suspend fun setWifiOnlyDownloads(enabled: Boolean) { context.dataStore.edit { it[Keys.WIFI_ONLY_DL] = enabled } }
    suspend fun setEmbedSubtitles(enabled: Boolean) { context.dataStore.edit { it[Keys.EMBED_SUBS] = enabled } }
    suspend fun setDownloadEmbedThumbnail(enabled: Boolean) { context.dataStore.edit { it[Keys.DL_EMBED_THUMB] = enabled } }
    suspend fun setDownloadIncludeChannel(enabled: Boolean) { context.dataStore.edit { it[Keys.DL_INCLUDE_CHANNEL] = enabled } }
    suspend fun setYtDlpCustomArgs(args: String) { context.dataStore.edit { it[Keys.YTDLP_CUSTOM_ARGS] = args } }

    suspend fun setBackgroundPlayback(enabled: Boolean) { context.dataStore.edit { it[Keys.BACKGROUND_PLAYBACK] = enabled } }
    suspend fun setAutoPlayNext(enabled: Boolean) { context.dataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled } }
    suspend fun setAutoResumeEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.AUTO_RESUME] = enabled } }
    suspend fun setSkipSilenceEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.SKIP_SILENCE] = enabled } }
    suspend fun setDefaultPlaybackSpeed(speed: Float) { context.dataStore.edit { it[Keys.DEFAULT_SPEED] = speed } }
    suspend fun setSeekStepSeconds(seconds: Int) { context.dataStore.edit { it[Keys.SEEK_STEP] = seconds } }
    suspend fun setEnableDoubleTapSeek(enabled: Boolean) { context.dataStore.edit { it[Keys.DOUBLE_TAP_SEEK] = enabled } }
    suspend fun setEnableSwipeGestures(enabled: Boolean) { context.dataStore.edit { it[Keys.SWIPE_GESTURES] = enabled } }

    suspend fun setTheme(theme: ThemeOption) { context.dataStore.edit { it[Keys.THEME] = theme.id } }
    suspend fun setDefaultStartTab(tab: String) { context.dataStore.edit { it[Keys.DEFAULT_START_TAB] = tab } }
    suspend fun setContentCountry(code: String) { context.dataStore.edit { it[Keys.CONTENT_COUNTRY] = code } }
    suspend fun setHideShortsTab(enabled: Boolean) { context.dataStore.edit { it[Keys.HIDE_SHORTS_TAB] = enabled } }
    suspend fun setHideMusicTab(enabled: Boolean) { context.dataStore.edit { it[Keys.HIDE_MUSIC_TAB] = enabled } }
    suspend fun setFilterShortsFromFeeds(enabled: Boolean) { context.dataStore.edit { it[Keys.FILTER_SHORTS_FEEDS] = enabled } }
    suspend fun setShowContinueWatching(enabled: Boolean) { context.dataStore.edit { it[Keys.SHOW_CONTINUE_WATCHING] = enabled } }
    suspend fun setCompactFeedCards(enabled: Boolean) { context.dataStore.edit { it[Keys.COMPACT_FEED_CARDS] = enabled } }
    suspend fun setHideComments(enabled: Boolean) { context.dataStore.edit { it[Keys.HIDE_COMMENTS] = enabled } }
    suspend fun setHideRelatedVideos(enabled: Boolean) { context.dataStore.edit { it[Keys.HIDE_RELATED] = enabled } }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.SPONSOR_BLOCK] = enabled } }
    suspend fun setSponsorBlockBaseUrl(url: String) { context.dataStore.edit { it[Keys.SPONSOR_BASE_URL] = url } }
    suspend fun setSponsorActionMode(action: SponsorAction) { context.dataStore.edit { it[Keys.SPONSOR_ACTION] = action.name } }
    suspend fun setSponsorIntroAction(action: SponsorAction) { context.dataStore.edit { it[Keys.SPONSOR_INTRO_ACTION] = action.name } }
    suspend fun setSponsorFillerAction(action: SponsorAction) { context.dataStore.edit { it[Keys.SPONSOR_FILLER_ACTION] = action.name } }
    suspend fun setRydEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.RYD] = enabled } }
    suspend fun setDeArrowEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.DEARROW] = enabled } }

    suspend fun setPauseWatchHistory(enabled: Boolean) { context.dataStore.edit { it[Keys.PAUSE_WATCH_HISTORY] = enabled } }
    suspend fun setPauseSearchHistory(enabled: Boolean) { context.dataStore.edit { it[Keys.PAUSE_SEARCH_HISTORY] = enabled } }
    suspend fun setAccountSyncEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.ACCOUNT_SYNC_ENABLED] = enabled } }
    suspend fun setSecureScreenEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.SECURE_SCREEN] = enabled } }
    suspend fun setBlockedKeywords(raw: String) { context.dataStore.edit { it[Keys.BLOCKED_KEYWORDS] = raw } }
    suspend fun setAutoCheckUpdates(enabled: Boolean) { context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled } }
    suspend fun setSkippedUpdateTag(tag: String) { context.dataStore.edit { it[Keys.SKIPPED_UPDATE_TAG] = tag.trim() } }
    suspend fun setAutoSendCrashReports(enabled: Boolean) { context.dataStore.edit { it[Keys.AUTO_SEND_CRASH_REPORTS] = enabled } }
    suspend fun setCrashReportWebhookUrl(url: String) { context.dataStore.edit { it[Keys.CRASH_WEBHOOK_URL] = url.trim() } }
    suspend fun setCrashPromptOnLaunch(enabled: Boolean) { context.dataStore.edit { it[Keys.CRASH_PROMPT_ON_LAUNCH] = enabled } }

    suspend fun setEqEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.EQ_ENABLED] = enabled } }
    suspend fun setEqPreset(preset: String) { context.dataStore.edit { it[Keys.EQ_PRESET] = preset } }
    suspend fun setEqBandLevels(csv: String) { context.dataStore.edit { it[Keys.EQ_BAND_LEVELS] = csv } }
    suspend fun setBassBoostStrength(strength: Int) { context.dataStore.edit { it[Keys.BASS_BOOST_STRENGTH] = strength.coerceIn(0, 1000) } }
    suspend fun setCrossfadeSeconds(seconds: Int) { context.dataStore.edit { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 12) } }
    suspend fun setLyricsOffsetMs(offsetMs: Long) { context.dataStore.edit { it[Keys.LYRICS_OFFSET_MS] = offsetMs.coerceIn(-15_000L, 15_000L) } }
    suspend fun setSmartReplaceEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.SMART_REPLACE_ENABLED] = enabled } }
    suspend fun setLastFmEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.LASTFM_ENABLED] = enabled } }
    suspend fun setLastFmUsername(username: String) { context.dataStore.edit { it[Keys.LASTFM_USERNAME] = username } }

    suspend fun resetAllDefaults() {
        context.dataStore.edit { it.clear() }
        context.getSharedPreferences(BUFFER_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    companion object {
        private const val BUFFER_PREFS_NAME = "yt_floss_buffer_mirror"
        private const val BUFFER_PRESET_KEY = "stream_buffer_preset"

        /**
         * Fast synchronous read used when creating ExoPlayer's DefaultLoadControl
         * before DataStore's async Flow emits.
         */
        fun readBufferPresetSync(context: Context): StreamBufferPreset {
            val raw = context.applicationContext
                .getSharedPreferences(BUFFER_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(BUFFER_PRESET_KEY, null)
            return raw?.let { runCatching { StreamBufferPreset.valueOf(it) }.getOrNull() }
                ?: StreamBufferPreset.BALANCED
        }
    }
}
