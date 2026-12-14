package cz.plevka.photoprismcompanion.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cz.plevka.photoprismcompanion.data.prefs.SettingsStore
import cz.plevka.photoprismcompanion.notify.SyncNotifications

class SyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext).load()
        if (settings.pairs.none { it.enabled && it.sourceTreeUri.isNotBlank() }) {
            return Result.failure()
        }

        SyncNotifications.ensureChannel(applicationContext)
        setForeground(
            SyncNotifications.foregroundInfo(
                applicationContext,
                SyncProgress(0, 0, 0, 0, 0, "", phase = "Starting")
            )
        )

        return try {
            val result = SyncRunner.run(applicationContext, settings) { progress ->
                SyncNotifications.update(applicationContext, progress)
            }
            SyncNotifications.complete(applicationContext, result)
            SyncScheduler.scheduleAfterRun(applicationContext, settings.schedule)
            Result.success()
        } catch (t: Throwable) {
            SyncNotifications.failed(applicationContext, t.message ?: "Unknown error")
            SyncScheduler.scheduleAfterRun(applicationContext, settings.schedule)
            Result.failure()
        }
    }
}
