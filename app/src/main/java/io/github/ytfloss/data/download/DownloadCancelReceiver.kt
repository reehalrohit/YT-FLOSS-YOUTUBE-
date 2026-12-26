package io.github.ytfloss.data.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ytfloss.YtFlossApplication

class DownloadCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(DownloadWorker.KEY_TASK_ID) ?: return
        val app = context.applicationContext as? YtFlossApplication
        app?.ytDlpEngine?.cancel(taskId)
        DownloadWorker.cancel(context, taskId)
    }
}
