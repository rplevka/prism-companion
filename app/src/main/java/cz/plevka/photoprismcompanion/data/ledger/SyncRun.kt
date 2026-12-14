package cz.plevka.photoprismcompanion.data.ledger

import androidx.room.Entity
import androidx.room.PrimaryKey

const val RUN_RUNNING = "running"
const val RUN_SUCCESS = "success"
const val RUN_PARTIAL = "partial"
const val RUN_FAILED = "failed"

@Entity(tableName = "sync_runs")
data class SyncRun(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pairId: String,
    val pairName: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val status: String = RUN_RUNNING,
    val total: Int = 0,
    val processed: Int = 0,
    val uploaded: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val error: String? = null
)
