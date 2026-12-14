package cz.plevka.photoprismcompanion.data.ledger

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [UploadHistory::class, SyncRun::class],
    version = 2,
    exportSchema = false
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun uploadHistoryDao(): UploadHistoryDao
    abstract fun syncRunDao(): SyncRunDao

    companion object {
        @Volatile
        private var instance: LedgerDatabase? = null

        fun get(context: Context): LedgerDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "ledger.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sync_runs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`pairId` TEXT NOT NULL, " +
                        "`pairName` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`finishedAt` INTEGER, " +
                        "`status` TEXT NOT NULL, " +
                        "`total` INTEGER NOT NULL, " +
                        "`processed` INTEGER NOT NULL, " +
                        "`uploaded` INTEGER NOT NULL, " +
                        "`skipped` INTEGER NOT NULL, " +
                        "`failed` INTEGER NOT NULL, " +
                        "`error` TEXT)"
                )
            }
        }
    }
}
