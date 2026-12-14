package cz.plevka.photoprismcompanion.data.ledger

import androidx.room.Entity
import androidx.room.PrimaryKey

const val STATUS_UPLOADED = "uploaded"
const val STATUS_FAILED = "failed"

@Entity(tableName = "upload_history")
data class UploadHistory(
    @PrimaryKey val localPath: String,
    val size: Long,
    val mtime: Long,
    val sha1: String? = null,
    val remotePath: String = "",
    val deviceName: String = "",
    val uploadedAt: Long = 0L,
    val status: String = STATUS_UPLOADED,
    val lastError: String? = null
)
