// [NO AC] Spec: specs/journal/SCREEN_SPEC.md

package com.example.mpa_android.data

import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.model.AnalysisState
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.model.JournalKeywordGenerator
import com.example.mpa_android.model.chatFailureReason
import kotlin.uuid.Uuid
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Extracts and stores keywords. Runs in its own scope so it finishes after the editor closes.
 * The entry stays saved when extraction fails; detail offers a reload.
 */
@Singleton
class JournalKeywordUpdater(
    private val repository: JournalRepository,
    private val generator: JournalKeywordGenerator,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(repository: JournalRepository, generator: JournalKeywordGenerator) :
        this(repository, generator, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    private val _failures = MutableStateFlow<Map<Uuid, AIChatException.Reason>>(emptyMap())

    /**
     * Why the last extraction of an entry failed (journal 3.3). A call result: kept only while the app runs,
     * never stored with the entry. Cleared when a reload starts.
     */
    val failures: StateFlow<Map<Uuid, AIChatException.Reason>> = _failures.asStateFlow()

    /** Saves [journal], then replaces every keyword with a fresh extraction from its title and body. */
    fun reload(journal: Journal): Job = scope.launch {
        _failures.update { it - journal.id }
        repository.save(journal.copy(analysisState = AnalysisState.Analyzing))
        val result = runCatching { generator.keywords(journal.title, journal.body) }
        result.exceptionOrNull()?.let { error -> _failures.update { it + (journal.id to error.chatFailureReason) } }
        val extracted = result.getOrNull()
        // Apply to the stored entry, which may have changed while waiting.
        val latest = repository.journals.first().firstOrNull { it.id == journal.id } ?: return@launch
        repository.save(
            if (extracted == null) latest.copy(analysisState = AnalysisState.Failed) else latest.withKeywords(extracted),
        )
    }

    /** Extraction without storing, for the editor's reload of text that is not saved yet. */
    suspend fun keywords(title: String, body: String): List<JournalKeyword> = generator.keywords(title, body)
}
