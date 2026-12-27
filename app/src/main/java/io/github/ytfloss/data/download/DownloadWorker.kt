package io.github.ytfloss.data.download

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.ytfloss.R
import io.github.ytfloss.YtFlossApplication
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.DownloadStatus
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Resilient foreground WorkManager worker executing yt-dlp (+ FFmpeg) or
 * NewPipe Direct HTTP downloads with live notification progress updates,
 * inline Cancel action, and MediaStore indexing on completion.
 */
class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val app = appContext.applicationContext as YtFlossApplication
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return Result.failure()
        val url = inputData.getString(KEY_URL) ?: return Result.failure()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val mode = runCatching { DownloadMode.valueOf(inputData.getString(KEY_MODE).orEmpty()) }
            .getOrDefault(DownloadMode.VIDEO)
        val qualityLabel = inputData.getString(KEY_QUALITY) ?: "720p"
        val engine = runCatching { DownloadEngine.valueOf(inputData.getString(KEY_ENGINE).orEmpty()) }
            .getOrDefault(DownloadEngine.YTDLP)
        val embedSubs = inputData.getBoolean(KEY_EMBED_SUBS, true)
        val embedThumb = inputData.getBoolean(KEY_EMBED_THUMB, true)
        val channelName = inputData.getString(KEY_CHANNEL_NAME).orEmpty()
        val customArgs = inputData.getString(KEY_CUSTOM_ARGS).orEmpty()
        val notificationId = taskId.hashCode() and 0x7fffffff

        val dao = app.database.downloadDao()
        val dbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        setForeground(createForegroundInfo(notificationId, taskId, title, 0))
        dao.updateState(taskId, DownloadStatus.RUNNING.name, 0f, -1L, null, null)

        return try {
            var lastDbWriteMs = 0L
            var maxReportedProgress = 0f
            val runYtDlp: suspend () -> kotlin.Result<String> = {
                app.ytDlpEngine.download(
                    processId = taskId,
                    url = url,
                    title = title,
                    mode = mode,
                    qualityLabel = qualityLabel,
                    embedSubtitles = embedSubs,
                    embedThumbnail = embedThumb,
                    channelName = channelName,
                    customArgs = customArgs,
                ) { progress, eta ->
                    if (progress > maxReportedProgress) maxReportedProgress = progress
                    val reported = maxReportedProgress
                    val now = System.currentTimeMillis()
                    if (reported < 0.99f && (now - lastDbWriteMs) < 450L) return@download
                    lastDbWriteMs = now
                    val pct = (reported * 100).toInt().coerceIn(0, 100)
                    notifyProgress(notificationId, taskId, title, pct, Formatters.formatEta(eta))
                    dbScope.launch {
                        dao.updateState(taskId, DownloadStatus.RUNNING.name, reported, eta, null, null)
                    }
                }
            }

            val result = when (engine) {
                DownloadEngine.YTDLP -> runYtDlp()

                DownloadEngine.NEWPIPE -> {
                    val npResult = downloadViaNewPipe(url, title, mode, qualityLabel) { progress ->
                        if (progress > maxReportedProgress) maxReportedProgress = progress
                        val reported = maxReportedProgress
                        val now = System.currentTimeMillis()
                        if (reported < 0.99f && (now - lastDbWriteMs) < 450L) return@downloadViaNewPipe
                        lastDbWriteMs = now
                        val pct = (reported * 100).toInt().coerceIn(0, 100)
                        notifyProgress(notificationId, taskId, title, pct, "")
                        dbScope.launch {
                            dao.updateState(taskId, DownloadStatus.RUNNING.name, reported, -1L, null, null)
                        }
                    }
                    val npErr = npResult.exceptionOrNull()
                    val shouldFallbackToYtDlp = npResult.isFailure && npErr != null &&
                        npErr !is CancellationException &&
                        (
                            npErr.message?.contains("No muxed video stream", ignoreCase = true) == true ||
                                npErr.message?.contains("No direct audio stream", ignoreCase = true) == true ||
                                npErr.message?.contains("HTTP 403", ignoreCase = true) == true
                            )
                    if (shouldFallbackToYtDlp) {
                        maxReportedProgress = 0f
                        dao.updateEngine(taskId, DownloadEngine.YTDLP.name)
                        dao.updateState(taskId, DownloadStatus.RUNNING.name, 0f, -1L, null, null)
                        notifyProgress(notificationId, taskId, title, 0, "Switching to yt-dlp…")
                        runYtDlp()
                    } else {
                        npResult
                    }
                }
            }

            result.onSuccess { path ->
                indexInMediaStore(path)
                dao.updateState(taskId, DownloadStatus.COMPLETED.name, 1f, 0L, path, null)
                notifyCompleted(notificationId, title, success = true)
            }.onFailure { err ->
                dao.updateState(taskId, DownloadStatus.FAILED.name, 0f, -1L, null, err.message ?: "Download failed")
                notifyCompleted(notificationId, title, success = false, error = err.message)
            }

            if (result.isSuccess) Result.success() else Result.failure()
        } catch (_: CancellationException) {
            app.ytDlpEngine.cancel(taskId)
            dao.updateState(taskId, DownloadStatus.CANCELLED.name, 0f, -1L, null, null)
            notificationManager.cancel(notificationId)
            Result.failure()
        } finally {
            dbScope.cancel()
        }
    }

    private fun indexInMediaStore(path: String) {
        val file = File(path)
        if (!file.exists() || !file.isFile) return
        runCatching {
            MediaScannerConnection.scanFile(
                applicationContext,
                arrayOf(file.absolutePath),
                arrayOf(Formatters.mimeTypeForPath(file.absolutePath)),
                null,
            )
        }
    }

    private suspend fun downloadViaNewPipe(
        url: String,
        title: String,
        mode: DownloadMode,
        qualityLabel: String,
        onProgress: (Float) -> Unit,
    ): kotlin.Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val details = app.newPipeEngine.getStreamDetails(url)
            val maxHeight = qualityLabel.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 720
            val stream = if (mode == DownloadMode.AUDIO) {
                details.audioStreams.filter { !it.isHls && !it.isDash }.maxByOrNull { it.bitrateKbps }
                    ?: error("No direct audio stream found by NewPipe; switching to yt-dlp")
            } else {
                val muxed = details.videoStreams.filter { !it.isVideoOnly && !it.isHls && !it.isDash }
                muxed.filter { it.height in 1..maxHeight }.maxByOrNull { it.height }
                    ?: muxed.maxByOrNull { it.height }
                    ?: error("No muxed video stream found; switching to yt-dlp + FFmpeg")
            }

            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "YTFloss",
            ).apply { if (!exists() && !mkdirs()) error("Cannot create Downloads/YTFloss folder") }

            val ext = stream.format.lowercase().ifBlank { if (mode == DownloadMode.AUDIO) "m4a" else "mp4" }
            val outFile = File(dir, "${Formatters.sanitizeFileName(title)}.$ext")
            val client = OkHttpNewPipeDownloader.sharedPlaybackClient
            val req = Request.Builder()
                .url(stream.url)
                .header("User-Agent", OkHttpNewPipeDownloader.USER_AGENT)
                .build()

            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty response body")
                val total = body.contentLength()
                var downloaded = 0L
                var lastReport = 0L
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            if (isStopped) throw CancellationException()
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0 && (downloaded - lastReport > 256 * 1024 || downloaded == total)) {
                                lastReport = downloaded
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            outFile.absolutePath
        }
    }

    private fun cancelPendingIntent(taskId: String, notificationId: Int): PendingIntent {
        val intent = Intent(applicationContext, DownloadCancelReceiver::class.java).apply {
            putExtra(KEY_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createForegroundInfo(notificationId: Int, taskId: String, title: String, pct: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, YtFlossApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title.ifBlank { "Downloading media" })
            .setContentText("Preparing download…")
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .addAction(0, "Cancel", cancelPendingIntent(taskId, notificationId))
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun notifyProgress(notificationId: Int, taskId: String, title: String, pct: Int, eta: String) {
        val text = if (eta.isNotBlank()) "$pct% • $eta" else "$pct%"
        val notification = NotificationCompat.Builder(applicationContext, YtFlossApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Cancel", cancelPendingIntent(taskId, notificationId))
            .build()
        runCatching { notificationManager.notify(notificationId, notification) }
    }

    private fun notifyCompleted(notificationId: Int, title: String, success: Boolean, error: String? = null) {
        val notification = NotificationCompat.Builder(applicationContext, YtFlossApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(if (success) "Downloaded: $title" else "Download failed: $title")
            .setContentText(if (success) "Saved to Downloads/YTFloss" else (error ?: "Unknown error"))
            .setAutoCancel(true)
            .build()
        runCatching { notificationManager.notify(notificationId, notification) }
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val KEY_URL = "url"
        const val KEY_TITLE = "title"
        const val KEY_MODE = "mode"
        const val KEY_QUALITY = "quality"
        const val KEY_ENGINE = "engine"
        const val KEY_EMBED_SUBS = "embed_subs"
        const val KEY_EMBED_THUMB = "embed_thumb"
        const val KEY_CHANNEL_NAME = "channel_name"
        const val KEY_CUSTOM_ARGS = "custom_args"

        fun enqueue(
            context: Context,
            taskId: String,
            url: String,
            title: String,
            mode: DownloadMode,
            qualityLabel: String,
            engine: DownloadEngine,
            embedSubs: Boolean,
            embedThumb: Boolean = true,
            channelName: String = "",
            customArgs: String = "",
        ) {
            val data = Data.Builder()
                .putString(KEY_TASK_ID, taskId)
                .putString(KEY_URL, url)
                .putString(KEY_TITLE, title)
                .putString(KEY_MODE, mode.name)
                .putString(KEY_QUALITY, qualityLabel)
                .putString(KEY_ENGINE, engine.name)
                .putBoolean(KEY_EMBED_SUBS, embedSubs)
                .putBoolean(KEY_EMBED_THUMB, embedThumb)
                .putString(KEY_CHANNEL_NAME, channelName)
                .putString(KEY_CUSTOM_ARGS, customArgs)
                .build()
            val req = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(data)
                .addTag("download_$taskId")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "download_$taskId",
                ExistingWorkPolicy.REPLACE,
                req,
            )
        }

        fun cancel(context: Context, taskId: String) {
            WorkManager.getInstance(context).cancelUniqueWork("download_$taskId")
        }
    }
}
