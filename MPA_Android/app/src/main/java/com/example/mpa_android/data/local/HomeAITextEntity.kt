package com.example.mpa_android.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** The latest AI text of one home card. [kind] is the key, so each card keeps exactly one row. */
@Entity(tableName = "home_ai_texts")
data class HomeAITextEntity(
    @PrimaryKey val kind: String,
    val text: String,
    val engine: String,
    val generatedAt: String,
    /** Comma separated journal ids. Empty for none. */
    val sourceIds: String,
    val feedback: String?,
)

@Dao
interface HomeAITextDao {

    @Query("SELECT * FROM home_ai_texts")
    suspend fun all(): List<HomeAITextEntity>

    /** Replaces the row of the same kind. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(text: HomeAITextEntity)
}
