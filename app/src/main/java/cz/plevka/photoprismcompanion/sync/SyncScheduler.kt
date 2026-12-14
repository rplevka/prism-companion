package cz.plevka.photoprismcompanion.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import cz.plevka.photoprismcompanion.data.prefs.ScheduleConfig
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

object SyncScheduler {
    private const val UNIQUE_SCHEDULE = "photoprism_schedule"
    private const val UNIQUE_NOW = "photoprism_sync_now"
    private const val LEGACY_WORK = "photoprism_sync"
    const val KEY_SCHEDULED = "scheduled"

    fun cancelLegacy(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(LEGACY_WORK)
    }

    fun scheduleNext(context: Context, config: ScheduleConfig) {
        cancelLegacy(context)
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_SCHEDULE)
        enqueueSchedule(context, config, ExistingWorkPolicy.REPLACE)
    }

    fun scheduleAfterRun(context: Context, config: ScheduleConfig) {
        enqueueSchedule(context, config, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    fun syncNow(context: Context) {
        cancelLegacy(context)
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_SCHEDULE)
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(wiFiConstraints())
            .setInputData(workDataOf(KEY_SCHEDULED to false))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_NOW,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_SCHEDULE)
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NOW)
    }

    fun nextRun(now: ZonedDateTime, config: ScheduleConfig): ZonedDateTime? {
        if (!config.enabled) return null
        val times = config.times
            .mapNotNull { runCatching { LocalTime.parse(it.trim()) }.getOrNull() }
            .sorted()
        if (times.isEmpty() || config.days.isEmpty()) return null

        for (offset in 0..8) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek.value !in config.days) continue
            for (time in times) {
                val candidate = date.atTime(time).atZone(now.zone)
                if (candidate.isAfter(now)) return candidate
            }
        }
        return null
    }

    private fun enqueueSchedule(
        context: Context,
        config: ScheduleConfig,
        policy: ExistingWorkPolicy
    ) {
        if (!config.enabled) return
        val next = nextRun(ZonedDateTime.now(), config) ?: return
        val delay = Duration.between(Instant.now(), next.toInstant())
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInitialDelay(if (delay.isNegative) Duration.ZERO else delay)
            .setConstraints(wiFiConstraints())
            .setInputData(workDataOf(KEY_SCHEDULED to true))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_SCHEDULE,
            policy,
            request
        )
    }

    private fun wiFiConstraints(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .build()
}
