package cz.plevka.photoprismcompanion.data.ledger

import android.content.Context
import cz.plevka.photoprismcompanion.data.smb.SmbClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object LedgerBackup {
    suspend fun backup(
        context: Context,
        db: LedgerDatabase,
        smb: SmbClient,
        deviceName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = createSnapshot(context, db)
            try {
                smb.put(remotePath(deviceName)) { snapshot.inputStream() }.getOrThrow()
            } finally {
                snapshot.delete()
            }
        }
    }

    suspend fun restoreIfEmpty(
        context: Context,
        db: LedgerDatabase,
        smb: SmbClient,
        deviceName: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (db.uploadHistoryDao().count() > 0) return@withContext false
        val temp = File(context.cacheDir, "ledger-restore.db")
        val result = smb.get(remotePath(deviceName)) { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        if (result.isFailure) {
            temp.delete()
            return@withContext false
        }

        db.close()
        val dbFile = context.getDatabasePath("ledger.db")
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
        temp.copyTo(dbFile, overwrite = true)
        temp.delete()
        true
    }

    private fun createSnapshot(context: Context, db: LedgerDatabase): File {
        val snapshot = File(context.cacheDir, "ledger-snapshot.db")
        snapshot.delete()
        val quoted = snapshot.absolutePath.replace("'", "''")
        try {
            db.openHelper.writableDatabase.execSQL("VACUUM INTO '$quoted'")
        } catch (_: Exception) {
            db.close()
            context.getDatabasePath("ledger.db").copyTo(snapshot, overwrite = true)
        }
        return snapshot
    }

    private fun remotePath(deviceName: String): String =
        "_state/$deviceName/ledger.db"
}
