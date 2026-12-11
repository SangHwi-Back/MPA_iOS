package com.example.mpa_android.data

import kotlin.uuid.Uuid
import com.example.mpa_android.data.local.JournalDao
import com.example.mpa_android.model.Journal
import com.example.mpa_android.viewmodel.HomeViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface JournalRepository {
    val journals: Flow<List<Journal>>
    /** Newest [HomeViewModel.RECENT_COUNT] journals by createdAt. Fakes get the default; Room limits in SQL. */
    val recentJournals: Flow<List<Journal>>
        get() = journals.map { it.sortedByDescending(Journal::createdAt).take(HomeViewModel.RECENT_COUNT) }
    /** Adds or updates [journal]. Throws [DayTakenException] when another entry already holds its day. */
    suspend fun save(journal: Journal)
    suspend fun delete(id: Uuid)
}

class JournalRepositoryImpl @Inject constructor(
    private val dao: JournalDao,
) : JournalRepository {

    override val journals: Flow<List<Journal>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override val recentJournals: Flow<List<Journal>> =
        dao.observeRecent(HomeViewModel.RECENT_COUNT).map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(journal: Journal) {
        val (entity, photos, keywords) = journal.toEntities()
        dao.journalIdOn(entity.day, entity.id)?.let { throw DayTakenException(Uuid.parse(it)) }
        dao.upsert(entity, photos, keywords)
    }

    override suspend fun delete(id: Uuid) {
        dao.deleteJournal(id.toString())
    }
}

/** `day` is unique (one entry per day, spec Part A 6). [existingId] is the entry that already holds the day. */
class DayTakenException(val existingId: Uuid) : IllegalStateException("Another journal already holds this day")
