package cz.plevka.photoprismcompanion.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import cz.plevka.photoprismcompanion.R
import cz.plevka.photoprismcompanion.sync.SyncProgress
import cz.plevka.photoprismcompanion.sync.SyncResult

object SyncNotifications {
    private const val CHANNEL_ID = "photoprism_sync"
    private const val PROGRESS_ID = 1
    private const val RESULT_ID = 2

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PhotoPrism sync",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Upload progress and results"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun foregroundInfo(context: Context, progress: SyncProgress): ForegroundInfo {
        ensureChannel(context)
        val notification = buildProgress(context, progress)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                PROGRESS_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(PROGRESS_ID, notification)
        }
    }

    fun update(context: Context, progress: SyncProgress) {
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(PROGRESS_ID, buildProgress(context, progress))
        }
    }

    fun complete(context: Context, result: SyncResult) {
        ensureChannel(context)
        val pairErrors = if (result.failedPairs > 0) ", ${result.failedPairs} pair error(s)" else ""
        val text = "Uploaded ${result.uploaded}, skipped ${result.skipped}, failed ${result.failed}$pairErrors"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("PhotoPrism sync finished")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(RESULT_ID, notification) }
    }

    fun failed(context: Context, message: String) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("PhotoPrism sync failed")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(RESULT_ID, notification) }
    }

    private fun buildProgress(context: Context, progress: SyncProgress): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("PhotoPrism sync")
            .setOnlyAlertOnce(true)
            .setOngoing(true)

        if (progress.total <= 0) {
            builder.setContentText(progress.phase.ifBlank { "Preparing..." })
                .setProgress(0, 0, true)
        } else {
            val percent = (progress.processed * 100 / progress.total).coerceIn(0, 100)
            val current = progress.current.substringAfterLast('/').take(40)
            builder.setContentText("${progress.phase.ifBlank { "Uploading" }} ${progress.processed}/${progress.total}")
                .setSubText(current)
                .setProgress(100, percent, false)
        }
        return builder.build()
    }
}
