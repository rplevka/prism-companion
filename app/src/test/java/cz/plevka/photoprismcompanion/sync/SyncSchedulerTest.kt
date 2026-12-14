package cz.plevka.photoprismcompanion.sync

import cz.plevka.photoprismcompanion.data.prefs.ScheduleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SyncSchedulerTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, zone) // Monday

    @Test
    fun picksLaterTimeToday() {
        val config = ScheduleConfig(enabled = true, days = setOf(1), times = listOf("09:00", "18:00"))
        assertEquals(
            ZonedDateTime.of(2026, 12, 14, 18, 0, 0, 0, zone),
            SyncScheduler.nextRun(now, config)
        )
    }

    @Test
    fun picksNextSelectedDay() {
        val config = ScheduleConfig(enabled = true, days = setOf(3), times = listOf("02:00"))
        assertEquals(
            ZonedDateTime.of(2026, 12, 16, 2, 0, 0, 0, zone),
            SyncScheduler.nextRun(now, config)
        )
    }

    @Test
    fun disabledScheduleReturnsNull() {
        assertNull(SyncScheduler.nextRun(now, ScheduleConfig(enabled = false)))
    }

    @Test
    fun emptyTimesReturnsNull() {
        assertNull(SyncScheduler.nextRun(now, ScheduleConfig(enabled = true, times = emptyList())))
    }
}
