package com.example.mpa_android.data

import kotlin.uuid.Uuid
import com.example.mpa_android.data.local.JournalDao
import com.example.mpa_android.model.Journal
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface JournalRepository {
    val journals: Flow<List<Journal>>
    suspend fun save(journal: Journal)
    suspend fun delete(id: Uuid)
}

class JournalRepositoryImpl @Inject constructor(
    private val dao: JournalDao,
) : JournalRepository {

    override val journals: Flow<List<Journal>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(journal: Journal) {
        val (entity, photos, keywords) = journal.toEntities()
        dao.upsert(entity, photos, keywords)
    }

    override suspend fun delete(id: Uuid) {
        dao.deleteJournal(id.toString())
    }
}
