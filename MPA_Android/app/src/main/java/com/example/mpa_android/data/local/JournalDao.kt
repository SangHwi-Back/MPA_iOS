package com.example.mpa_android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalDao {

    @Transaction
    @Query("SELECT * FROM journals ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<JournalWithRelations>>

    @Transaction
    @Query("SELECT * FROM journals ORDER BY createdAt DESC LIMIT :count")
    fun observeRecent(count: Int): Flow<List<JournalWithRelations>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournal(journal: JournalEntity)

    /** The id of the entry other than [excludingId] written on [day], if any. `day` is unique (one entry per day). */
    @Query("SELECT id FROM journals WHERE day = :day AND id != :excludingId LIMIT 1")
    suspend fun journalIdOn(day: String, excludingId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotos(photos: List<JournalPhotoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeywords(keywords: List<JournalKeywordEntity>)

    @Query("DELETE FROM journal_photos WHERE journalId = :journalId")
    suspend fun deletePhotos(journalId: String)

    @Query("DELETE FROM journal_keywords WHERE journalId = :journalId")
    suspend fun deleteKeywords(journalId: String)

    @Query("DELETE FROM journals WHERE id = :journalId")
    suspend fun deleteJournal(journalId: String)

    @Transaction
    suspend fun upsert(journal: JournalEntity, photos: List<JournalPhotoEntity>, keywords: List<JournalKeywordEntity>) {
        insertJournal(journal)
        deletePhotos(journal.id)
        deleteKeywords(journal.id)
        if (photos.isNotEmpty()) insertPhotos(photos)
        if (keywords.isNotEmpty()) insertKeywords(keywords)
    }
}
