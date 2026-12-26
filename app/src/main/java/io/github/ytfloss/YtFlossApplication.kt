package io.github.ytfloss

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import io.github.ytfloss.data.community.CommunityApis
import io.github.ytfloss.data.community.LrclibClient
import io.github.ytfloss.data.community.UpdateChecker
import io.github.ytfloss.data.db.AppDatabase
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.extractor.NewPipeEngine
import io.github.ytfloss.data.extractor.YtDlpEngine
import io.github.ytfloss.data.preferences.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class YtFlossApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var newPipeEngine: NewPipeEngine
        private set
    lateinit var ytDlpEngine: YtDlpEngine
        private set
    lateinit var communityApis: CommunityApis
        private set
    lateinit var lrclibClient: LrclibClient
        private set
    lateinit var updateChecker: UpdateChecker
        private set
    lateinit var mediaRepository: MediaRepository
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()

        database = AppDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        newPipeEngine = NewPipeEngine()
        ytDlpEngine = YtDlpEngine(this)
        communityApis = CommunityApis()
        lrclibClient = LrclibClient()
        updateChecker = UpdateChecker()
        mediaRepository = MediaRepository(
            context = this,
            newPipeEngine = newPipeEngine,
            ytDlpEngine = ytDlpEngine,
            database = database,
        )

        // Warm up NewPipeExtractor immediately; yt-dlp initializes lazily when needed
        appScope.launch {
            runCatching { newPipeEngine.ensureInitialized() }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    getString(R.string.notification_channel_downloads),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_PLAYBACK,
                    getString(R.string.notification_channel_playback),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "downloads"
        const val CHANNEL_PLAYBACK = "playback"
    }
}
