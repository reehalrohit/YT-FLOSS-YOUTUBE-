package io.github.ytfloss.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.ThemeOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "yt_floss_settings")

data class UserSettings(
    val streamEngine: StreamEngine = StreamEngine.AUTO,
    val downloadEngine: DownloadEngine = DownloadEngine.YTDLP,
    val preferredQualityHeight: Int = 720,
    val defaultDownloadQuality: String = "1080p",
    val embedSubtitles: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val autoPlayNext: Boolean = true,
    val sponsorBlockEnabled: Boolean = true,
    val rydEnabled: Boolean = true,
    val deArrowEnabled: Boolean = false,
    val theme: ThemeOption = ThemeOption.OLED_BLACK,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val STREAM_ENGINE = stringPreferencesKey("stream_engine")
        val DOWNLOAD_ENGINE = stringPreferencesKey("download_engine")
        val PREFERRED_QUALITY = intPreferencesKey("preferred_quality_height")
        val DOWNLOAD_QUALITY = stringPreferencesKey("default_download_quality")
        val EMBED_SUBS = booleanPreferencesKey("embed_subtitles")
        val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block_enabled")
        val RYD = booleanPreferencesKey("ryd_enabled")
        val DEARROW = booleanPreferencesKey("dearrow_enabled")
        val THEME = stringPreferencesKey("theme")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            streamEngine = prefs[Keys.STREAM_ENGINE]
                ?.let { runCatching { StreamEngine.valueOf(it) }.getOrNull() }
                ?: StreamEngine.AUTO,
            downloadEngine = prefs[Keys.DOWNLOAD_ENGINE]
                ?.let { runCatching { DownloadEngine.valueOf(it) }.getOrNull() }
                ?: DownloadEngine.YTDLP,
            preferredQualityHeight = prefs[Keys.PREFERRED_QUALITY] ?: 720,
            defaultDownloadQuality = prefs[Keys.DOWNLOAD_QUALITY] ?: "1080p",
            embedSubtitles = prefs[Keys.EMBED_SUBS] ?: true,
            backgroundPlayback = prefs[Keys.BACKGROUND_PLAYBACK] ?: true,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            sponsorBlockEnabled = prefs[Keys.SPONSOR_BLOCK] ?: true,
            rydEnabled = prefs[Keys.RYD] ?: true,
            deArrowEnabled = prefs[Keys.DEARROW] ?: false,
            theme = prefs[Keys.THEME]
                ?.let { id -> ThemeOption.entries.firstOrNull { it.id == id } }
                ?: ThemeOption.OLED_BLACK,
        )
    }

    suspend fun setStreamEngine(engine: StreamEngine) {
        context.dataStore.edit { it[Keys.STREAM_ENGINE] = engine.name }
    }

    suspend fun setDownloadEngine(engine: DownloadEngine) {
        context.dataStore.edit { it[Keys.DOWNLOAD_ENGINE] = engine.name }
    }

    suspend fun setPreferredQuality(height: Int) {
        context.dataStore.edit { it[Keys.PREFERRED_QUALITY] = height }
    }

    suspend fun setDefaultDownloadQuality(quality: String) {
        context.dataStore.edit { it[Keys.DOWNLOAD_QUALITY] = quality }
    }

    suspend fun setEmbedSubtitles(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EMBED_SUBS] = enabled }
    }

    suspend fun setBackgroundPlayback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_PLAYBACK] = enabled }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPONSOR_BLOCK] = enabled }
    }

    suspend fun setRydEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RYD] = enabled }
    }

    suspend fun setDeArrowEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEARROW] = enabled }
    }

    suspend fun setTheme(theme: ThemeOption) {
        context.dataStore.edit { it[Keys.THEME] = theme.id }
    }
}
