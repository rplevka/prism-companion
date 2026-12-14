package cz.plevka.photoprismcompanion.data.ledger

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface UploadHistoryDao {
    @Query("SELECT * FROM upload_history WHERE localPath = :localPath LIMIT 1")
    fun find(localPath: String): UploadHistory?

    @Upsert
    fun upsert(entry: UploadHistory)

    @Query("DELETE FROM upload_history")
    fun clear()

    @Query("SELECT COUNT(*) FROM upload_history")
    fun count(): Int
}
