package cz.plevka.photoprismcompanion.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cz.plevka.photoprismcompanion.data.prefs.SettingsStore

class SyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext).load()
        if (settings.sourceTreeUri.isBlank()) return Result.failure()
        return try {
            SyncRunner.run(applicationContext, settings)
            Result.success()
        } catch (t: Throwable) {
            Result.retry()
        }
    }
}
