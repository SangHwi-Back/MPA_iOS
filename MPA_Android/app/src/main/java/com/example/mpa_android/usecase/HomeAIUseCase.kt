package com.example.mpa_android.usecase

import com.example.mpa_android.data.HomeAITextKind
import com.example.mpa_android.data.HomeAITextStore
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIFeedback
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.model.HomeAIStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.uuid.Uuid

/**
 * Manages AI text generation, storage, and caching logic.
 *
 * Responsibilities:
 * - Generate AI texts (advice, prompt, summary)
 * - Cache generated texts to avoid redundant API calls
 * - Track generation failures and status
 * - Manage cancellation of ongoing requests
 */
class HomeAIUseCase @Inject constructor(
    private val generator: HomeAIGenerator,
    private val textStore: HomeAITextStore,
) {
    private val _aiTexts = MutableStateFlow<Map<HomeAITextKind, AIText>>(emptyMap())
    val aiTexts: StateFlow<Map<HomeAITextKind, AIText>> = _aiTexts.asStateFlow()

    private var adviceFailures = 0
    private var summaryFailures = 0

    /** Restores saved texts from storage on initialization. */
    suspend fun restore() {
        _aiTexts.value = runCatching { textStore.all() }.getOrDefault(emptyMap())
    }

    /** Checks if a saved text can be reused based on freshness and engine compatibility. */
    fun getFittingText(
        kind: HomeAITextKind,
        aiStatus: HomeAIStatus,
        today: LocalDate,
        sourceIds: List<Uuid>,
        thisWeekEntryIds: List<Uuid>,
    ): AIText? {
        val text = _aiTexts.value[kind] ?: return null
        val engine = aiStatus.engine ?: return null
        if (text.engine != engine) return null

        val isToday = text.generatedAt.toJavaInstant()
            .atZone(ZoneId.systemDefault())
            .toLocalDate() == today

        val sources = text.sourceJournalIds.toSet()
        val fits = when (kind) {
            HomeAITextKind.ADVICE -> isToday && sources == sourceIds.toSet()
            HomeAITextKind.PROMPT -> isToday
            HomeAITextKind.SUMMARY -> sources.isNotEmpty() && sources == thisWeekEntryIds.toSet()
        }
        return text.takeIf { fits }
    }

    /** Generates advice text with the given source entries. */
    suspend fun generateAdvice(
        sourceIds: List<Uuid>,
        isShort: Boolean,
        engine: AIEngine,
    ): Result<AIText> {
        return runCatching {
            val text = generator.advice(sourceIds, isShort = isShort, engine = engine)
            adviceFailures = 0
            remember(HomeAITextKind.ADVICE, text)
            text
        }.onFailure { error ->
            if (error !is CancellationException) {
                adviceFailures += 1
            }
        }
    }

    /** Generates a writing prompt. */
    suspend fun generatePrompt(engine: AIEngine): Result<AIText> {
        return runCatching {
            val prompt = generator.writingPrompt(engine)
            val text = AIText(
                text = prompt,
                engine = engine,
                generatedAt = Clock.System.now()
            )
            remember(HomeAITextKind.PROMPT, text)
            text
        }
    }

    /** Generates a weekly summary for the given entries. */
    suspend fun generateSummary(
        sourceIds: List<Uuid>,
        engine: AIEngine,
    ): Result<AIText> {
        return runCatching {
            val text = generator.weeklySummary(sourceIds, engine)
            summaryFailures = 0
            remember(HomeAITextKind.SUMMARY, text)
            text
        }.onFailure { error ->
            if (error !is CancellationException) {
                summaryFailures += 1
            }
        }
    }

    /** Updates the feedback for an advice text. */
    suspend fun updateFeedback(
        feedback: AIFeedback,
        engine: AIEngine,
    ): AIText? {
        val current = _aiTexts.value[HomeAITextKind.ADVICE] ?: return null
        val updated = current.copy(
            feedback = if (current.feedback == feedback) null else feedback
        )
        remember(HomeAITextKind.ADVICE, updated)
        return updated
    }

    /** Clears failure counters when connection changes. */
    fun resetFailures() {
        adviceFailures = 0
        summaryFailures = 0
    }

    /** Checks if the advice should be in resting state due to repeated failures. */
    fun isAdviceResting(): Boolean = adviceFailures >= MAX_FAILURES

    /** Checks if the summary should be in resting state due to repeated failures. */
    fun isSummaryResting(): Boolean = summaryFailures >= MAX_FAILURES

    private suspend fun remember(kind: HomeAITextKind, text: AIText) {
        _aiTexts.update { it + (kind to text) }
        textStore.save(kind, text)
    }

    companion object {
        const val MAX_FAILURES = 3
    }
}