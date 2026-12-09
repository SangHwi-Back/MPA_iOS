package com.example.mpa_android.usecase

import com.example.mpa_android.data.JournalRepository
import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.data.ai.AIJournalSource
import com.example.mpa_android.model.AnalysisState
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.model.JournalKeywordGenerator
import com.example.mpa_android.model.StubJournalKeywordGenerator
import com.example.mpa_android.model.chatFailureReason
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The rules of stored journals: one entry per day, keyword extraction, and finding the entries an AI text reads.
 *
 * One instance is shared by Home, 기록 and detail, so all follow the same journals.
 * Keyword extraction runs in its own scope so it finishes after the editor closes; for the same reason
 * its failures live here, not in a view model. The entry stays saved when extraction fails; detail offers a reload.
 */
@Singleton
class JournalUseCase(
    private val repository: JournalRepository,
    private val keywordGenerator: JournalKeywordGenerator,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(repository: JournalRepository, keywordGenerator: JournalKeywordGenerator) :
        this(repository, keywordGenerator, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    /** For previews and tests: extraction is the stub. */
    constructor(repository: JournalRepository) : this(repository, StubJournalKeywordGenerator())

    /** Every stored journal. */
    val journals: Flow<List<Journal>> = repository.journals

    suspend fun save(journal: Journal) = repository.save(journal)

    suspend fun delete(id: Uuid) = repository.delete(id)

    /**
     * The entry of [day] in [current] with [title] and [body] written into it, or a new entry when that day has none.
     * Not stored: the caller saves it, so it can hand the entry back at once.
     */
    fun upsert(current: List<Journal>, day: LocalDate, title: String, body: String, prompt: String?): Journal =
        current.firstOrNull { it.day == day }?.copy(title = title, body = body)
            ?: Journal(day = day, createdAt = Clock.System.now(), title = title, body = body, prompt = prompt)

    // ---- Keywords ----

    private val _keywordFailures = MutableStateFlow<Map<Uuid, AIChatException.Reason>>(emptyMap())

    /**
     * Why the last extraction of an entry failed (journal 3.3). A call result: kept only while the app runs,
     * never stored with the entry. Cleared when a reload starts.
     */
    val keywordFailures: StateFlow<Map<Uuid, AIChatException.Reason>> = _keywordFailures.asStateFlow()

    /** Saves [journal], then replaces every keyword with a fresh extraction from its title and body. */
    fun reloadKeywords(journal: Journal): Job = scope.launch {
        _keywordFailures.update { it - journal.id }
        repository.save(journal.copy(analysisState = AnalysisState.Analyzing))
        val result = runCatching { keywordGenerator.keywords(journal.title, journal.body) }
        result.exceptionOrNull()?.let { error -> _keywordFailures.update { it + (journal.id to error.chatFailureReason) } }
        val extracted = result.getOrNull()
        // Apply to the stored entry, which may have changed while waiting.
        val latest = repository.journals.first().firstOrNull { it.id == journal.id } ?: return@launch
        repository.save(
            if (extracted == null) latest.copy(analysisState = AnalysisState.Failed) else latest.withKeywords(extracted),
        )
    }

    /** Extraction without storing, for the editor's reload of text that is not saved yet. */
    suspend fun keywords(title: String, body: String): List<JournalKeyword> = keywordGenerator.keywords(title, body)

    // ---- AI sources ----

    /** The stored entries with [ids], in that order, as the AI reads them. Unknown ids are skipped. */
    suspend fun sources(ids: List<Uuid>): List<AIJournalSource> {
        val all = repository.journals.first()
        return ids.mapNotNull { id -> all.firstOrNull { it.id == id }?.let(::AIJournalSource) }
    }
}
