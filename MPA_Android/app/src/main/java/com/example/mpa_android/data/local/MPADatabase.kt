package com.example.mpa_android.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [JournalEntity::class, JournalPhotoEntity::class, JournalKeywordEntity::class, HomeAITextEntity::class],
    version = 2,
)
abstract class MPADatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao
    abstract fun homeAITextDao(): HomeAITextDao

    companion object {
        /** Adds the table of the home AI cards' last texts. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `home_ai_texts` (`kind` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                        "`engine` TEXT NOT NULL, `generatedAt` TEXT NOT NULL, `sourceIds` TEXT NOT NULL, " +
                        "`feedback` TEXT, PRIMARY KEY(`kind`))",
                )
            }
        }
    }
}
