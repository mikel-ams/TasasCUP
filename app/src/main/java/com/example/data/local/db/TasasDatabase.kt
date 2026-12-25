package com.example.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RateSnapshotEntity::class,
        RateEntryEntity::class,
        BankRateEntity::class,
        OfficialHistoryEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class TasasDatabase : RoomDatabase() {
    abstract fun tasasDao(): TasasDao

    companion object {
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rate_snapshots_source_isInformalApproximate_informalTimestampEpochMillis_fetchedAtEpochMillis ON rate_snapshots (source, isInformalApproximate, informalTimestampEpochMillis, fetchedAtEpochMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rate_snapshots_informalTimestampEpochMillis ON rate_snapshots (informalTimestampEpochMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rate_snapshots_formalTimestampEpochMillis ON rate_snapshots (formalTimestampEpochMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rate_entries_timestampEpochMillis ON rate_entries (timestampEpochMillis)")
            }
        }

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `official_history_points` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `segment` TEXT NOT NULL,
                        `cup` REAL NOT NULL,
                        `timestampEpochMillis` INTEGER NOT NULL,
                        `source` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_official_history_points_currency_segment_timestampEpochMillis`
                    ON `official_history_points` (`currency`, `segment`, `timestampEpochMillis`)
                    """.trimIndent()
                )
            }
        }
    }
}
