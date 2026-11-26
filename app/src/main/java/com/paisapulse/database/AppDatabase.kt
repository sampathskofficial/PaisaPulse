package com.paisapulse.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [TransactionEntity::class, ProcessedNotificationEntity::class, MerchantRuleEntity::class],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun processedNotificationDao(): ProcessedNotificationDao
    abstract fun merchantRuleDao(): MerchantRuleDao

    companion object {
        const val VERSION = 2
        private const val NAME = "paisapulse.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                // No fallbackToDestructiveMigration(): a missing migration must fail loudly in testing
                // rather than silently wiping the user's financial history.
                .build()
    }
}

/**
 * Explicit schema migrations. Exported schemas live in app/schemas/ - every version bump must add
 * a Migration here (e.g. MIGRATION_1_2) and be covered by a migration test.
 */
object Migrations {

    /** v2: bank-SMS tracking - remember which second channel confirmed a payment. Additive, no data loss. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN pairedSource TEXT")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
