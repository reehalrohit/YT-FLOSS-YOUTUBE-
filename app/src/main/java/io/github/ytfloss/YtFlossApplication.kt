package io.github.ytfloss

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.ytfloss.data.community.CommunityApis
import io.github.ytfloss.data.community.LastFmClient
import io.github.ytfloss.data.community.LrclibClient
import io.github.ytfloss.data.community.UpdateChecker
import io.github.ytfloss.data.community.YouTubeInnerTubeClient
import io.github.ytfloss.data.db.AppDatabase
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.extractor.NewPipeEngine
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.extractor.YtDlpEngine
import io.github.ytfloss.data.playback.AudioEffectsManager
import io.github.ytfloss.data.preferences.SettingsRepository
import io.github.ytfloss.security.CrashReporter
import io.github.ytfloss.security.SignatureVerifier
import io.github.ytfloss.security.YouTubeCookieStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class YtFlossApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var isOfficialRelease: Boolean = false
        private set

    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var cookieStore: YouTubeCookieStore
        private set
    lateinit var innerTubeClient: YouTubeInnerTubeClient
        private set
    lateinit var newPipeEngine: NewPipeEngine
        private set
    lateinit var ytDlpEngine: YtDlpEngine
        private set
    lateinit var communityApis: CommunityApis
        private set
    lateinit var lrclibClient: LrclibClient
        private set
    lateinit var lastFmClient: LastFmClient
        private set
    lateinit var audioEffectsManager: AudioEffectsManager
        private set
    lateinit var updateChecker: UpdateChecker
        private set
    lateinit var mediaRepository: MediaRepository
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        isOfficialRelease = SignatureVerifier.isOfficialBuild(this)
        createNotificationChannels()

        database = AppDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        cookieStore = YouTubeCookieStore(this)
        innerTubeClient = YouTubeInnerTubeClient(cookieStore)
        OkHttpNewPipeDownloader.cookieHeaderProvider = { url -> cookieStore.cookieHeaderForUrl(url) }
        newPipeEngine = NewPipeEngine()
        ytDlpEngine = YtDlpEngine(
            context = this,
            cookiesFileProvider = { cookieStore.getRuntimeNetscapeFile() },
        )
        communityApis = CommunityApis()
        lrclibClient = LrclibClient()
        lastFmClient = LastFmClient(this)
        audioEffectsManager = AudioEffectsManager()
        updateChecker = UpdateChecker()
        mediaRepository = MediaRepository(
            context = this,
            newPipeEngine = newPipeEngine,
            ytDlpEngine = ytDlpEngine,
            database = database,
        )

        // Load encrypted YouTube cookies & warm up NewPipeExtractor on verified builds
        if (isOfficialRelease) {
            appScope.launch {
                runCatching { cookieStore.loadFromDisk() }
                val savedCountry = runCatching {
                    settingsRepository.settingsFlow.first().contentCountry
                }.getOrDefault("IN")
                runCatching { newPipeEngine.ensureInitialized(savedCountry) }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(OkHttpNewPipeDownloader.sharedClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve(IMAGE_CACHE_DIR))
                    .maxSizeBytes(50L * 1024 * 1024) // 50 MB thumbnail cache
                    .build()
            }
            .allowRgb565(true) // Cuts opaque thumbnail bitmap memory in half
            .respectCacheHeaders(false)
            .crossfade(120)
            .build()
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
        const val IMAGE_CACHE_DIR = "image_cache"
    }
}
