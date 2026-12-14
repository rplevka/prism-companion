package cz.plevka.photoprismcompanion.data.ledger

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncRunDao {
    @Insert
    suspend fun insert(run: SyncRun): Long

    @Query(
        "UPDATE sync_runs SET processed = :processed, uploaded = :uploaded, " +
            "skipped = :skipped, failed = :failed, total = :total WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        processed: Int,
        uploaded: Int,
        skipped: Int,
        failed: Int,
        total: Int
    )

    @Query(
        "UPDATE sync_runs SET finishedAt = :finishedAt, status = :status, " +
            "processed = :processed, uploaded = :uploaded, skipped = :skipped, " +
            "failed = :failed, total = :total, error = :error WHERE id = :id"
    )
    suspend fun finish(
        id: Long,
        finishedAt: Long,
        status: String,
        processed: Int,
        uploaded: Int,
        skipped: Int,
        failed: Int,
        total: Int,
        error: String?
    )

    @Query("SELECT * FROM sync_runs WHERE pairId = :pairId ORDER BY startedAt DESC LIMIT 1")
    fun latestForPair(pairId: String): Flow<SyncRun?>

    @Query("SELECT * FROM sync_runs ORDER BY startedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<SyncRun>>

    @Query("DELETE FROM sync_runs WHERE startedAt < :cutoff")
    suspend fun prune(cutoff: Long)
}
