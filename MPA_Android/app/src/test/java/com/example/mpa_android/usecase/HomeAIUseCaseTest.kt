package com.example.mpa_android.usecase

import com.example.mpa_android.data.HomeAITextKind
import com.example.mpa_android.data.HomeAITextStore
import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIFeedback
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.model.HomeAIStatus
import kotlin.uuid.Uuid
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

// ---- Fakes ----

class FakeHomeAIGenerator : HomeAIGenerator {
    var adviceResult: Result<AIText> = Result.success(sampleText("advice"))
    var promptResult: Result<String> = Result.success("prompt")
    var summaryResult: Result<AIText> = Result.success(sampleText("summary"))

    var lastAdviceSourceIds: List<Uuid>? = null
    var lastAdviceIsShort: Boolean? = null
    var lastSummarySourceIds: List<Uuid>? = null

    override suspend fun advice(sourceIds: List<Uuid>, isShort: Boolean, engine: AIEngine): AIText {
        lastAdviceSourceIds = sourceIds
        lastAdviceIsShort = isShort
        return adviceResult.getOrThrow()
    }

    override suspend fun writingPrompt(engine: AIEngine): String = promptResult.getOrThrow()

    override suspend fun weeklySummary(sourceIds: List<Uuid>, engine: AIEngine): AIText {
        lastSummarySourceIds = sourceIds
        return summaryResult.getOrThrow()
    }
}

class FakeHomeAITextStore : HomeAITextStore {
    val stored = mutableMapOf<HomeAITextKind, AIText>()
    var allResult: Result<Map<HomeAITextKind, AIText>> = Result.success(emptyMap())

    override suspend fun all(): Map<HomeAITextKind, AIText> = allResult.getOrThrow()

    override suspend fun save(kind: HomeAITextKind, text: AIText) {
        stored[kind] = text
    }
}

// ---- Helpers ----

private fun sampleText(text: String = "test", engine: AIEngine = AIEngine.GEMINI_API_KEY) =
    AIText(text = text, engine = engine, generatedAt = Clock.System.now())

private fun todayInstant(): Instant =
    LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().let { Instant.fromEpochMilliseconds(it.toEpochMilli()) }

private fun todayText(text: String = "today", engine: AIEngine = AIEngine.GEMINI_API_KEY): AIText {
    return AIText(text = text, engine = engine, generatedAt = todayInstant())
}

// ---- Test ----

class HomeAIUseCaseTest {

    private lateinit var generator: FakeHomeAIGenerator
    private lateinit var store: FakeHomeAITextStore
    private lateinit var useCase: HomeAIUseCase

    @Before
    fun setUp() {
        generator = FakeHomeAIGenerator()
        store = FakeHomeAITextStore()
        useCase = HomeAIUseCase(generator, store)
    }

    // ---- restore ----

    @Test
    fun restoreLoadsTextsFromStore() = runTest {
        val advice = sampleText("saved advice")
        store.allResult = Result.success(mapOf(HomeAITextKind.ADVICE to advice))

        useCase.restore()

        assertEquals(advice, useCase.aiTexts.value[HomeAITextKind.ADVICE])
    }

    @Test
    fun restoreDefaultsToEmptyOnFailure() = runTest {
        store.allResult = Result.failure(RuntimeException("db error"))

        useCase.restore()

        assertTrue(useCase.aiTexts.value.isEmpty())
    }

    // ---- getFittingText ----

    @Test
    fun getFittingTextReturnsNullWhenNoTextStored() = runTest {
        val result = useCase.getFittingText(
            kind = HomeAITextKind.ADVICE,
            aiStatus = HomeAIStatus.Available(AIEngine.GEMINI_API_KEY),
            today = LocalDate.now(),
            sourceIds = listOf(Uuid.random()),
            thisWeekEntryIds = emptyList(),
        )
        assertNull(result)
    }

    @Test
    fun getFittingTextReturnsNullWhenEngineMismatch() = runTest {
        val text = todayText(engine = AIEngine.GEMINI_API_KEY)
        store.allResult = Result.success(mapOf(HomeAITextKind.ADVICE to text))
        useCase.restore()

        val result = useCase.getFittingText(
            kind = HomeAITextKind.ADVICE,
            aiStatus = HomeAIStatus.Available(AIEngine.OPENAI_API_KEY),
            today = LocalDate.now(),
            sourceIds = text.sourceJournalIds,
            thisWeekEntryIds = emptyList(),
        )
        assertNull(result)
    }

    @Test
    fun getFittingTextReturnsTextForPromptIfToday() = runTest {
        val text = todayText()
        store.allResult = Result.success(mapOf(HomeAITextKind.PROMPT to text))
        useCase.restore()

        val result = useCase.getFittingText(
            kind = HomeAITextKind.PROMPT,
            aiStatus = HomeAIStatus.Available(AIEngine.GEMINI_API_KEY),
            today = LocalDate.now(),
            sourceIds = emptyList(),
            thisWeekEntryIds = emptyList(),
        )
        assertNotNull(result)
        assertEquals(text, result)
    }

    @Test
    fun getFittingTextReturnsAdviceIfTodayAndSourcesMatch() = runTest {
        val src = Uuid.random()
        val text = AIText(
            text = "advice",
            engine = AIEngine.GEMINI_API_KEY,
            generatedAt = todayInstant(),
            sourceJournalIds = listOf(src),
        )
        store.allResult = Result.success(mapOf(HomeAITextKind.ADVICE to text))
        useCase.restore()

        val result = useCase.getFittingText(
            kind = HomeAITextKind.ADVICE,
            aiStatus = HomeAIStatus.Available(AIEngine.GEMINI_API_KEY),
            today = LocalDate.now(),
            sourceIds = listOf(src),
            thisWeekEntryIds = emptyList(),
        )
        assertNotNull(result)
        assertEquals(text, result)
    }

    @Test
    fun getFittingTextReturnsNullForAdviceIfSourcesChanged() = runTest {
        val oldSrc = Uuid.random()
        val newSrc = Uuid.random()
        val text = AIText(
            text = "advice",
            engine = AIEngine.GEMINI_API_KEY,
            generatedAt = todayInstant(),
            sourceJournalIds = listOf(oldSrc),
        )
        store.allResult = Result.success(mapOf(HomeAITextKind.ADVICE to text))
        useCase.restore()

        val result = useCase.getFittingText(
            kind = HomeAITextKind.ADVICE,
            aiStatus = HomeAIStatus.Available(AIEngine.GEMINI_API_KEY),
            today = LocalDate.now(),
            sourceIds = listOf(newSrc),
            thisWeekEntryIds = emptyList(),
        )
        assertNull(result)
    }

    @Test
    fun getFittingTextReturnsSummaryIfWeekEntriesMatch() = runTest {
        val weekId = Uuid.random()
        val text = AIText(
            text = "summary",
            engine = AIEngine.GEMINI_API_KEY,
            generatedAt = todayInstant(),
            sourceJournalIds = listOf(weekId),
        )
        store.allResult = Result.success(mapOf(HomeAITextKind.SUMMARY to text))
        useCase.restore()

        val result = useCase.getFittingText(
            kind = HomeAITextKind.SUMMARY,
            aiStatus = HomeAIStatus.Available(AIEngine.GEMINI_API_KEY),
            today = LocalDate.now(),
            sourceIds = emptyList(),
            thisWeekEntryIds = listOf(weekId),
        )
        assertNotNull(result)
        assertEquals(text, result)
    }

    @Test
    fun getFittingTextReturnsNullForSummaryIfWeekEntriesChanged() = runTest {
        val oldId = Uuid.random()
        val newId = Uuid.random()
        val text = AIText(
            text = "summary",
            engine = AIEngine.GEMINI_API_KEY,
            generatedAt = todayInstant(),
            sourceJournalIds = listOf(oldId),
        )
        store.allResult = Result.success(mapOf(HomeAITextKind.SUMMARY to text))
        useCase.restore()

        val result = useCase.getFittingText(
            kind = HomeAITextKind.SUMMARY,
            aiStatus = HomeAIStatus.Available(AIEngine.GEMINI_API_KEY),
            today = LocalDate.now(),
            sourceIds = emptyList(),
            thisWeekEntryIds = listOf(newId),
        )
        assertNull(result)
    }

    // ---- generateAdvice ----

    @Test
    fun generateAdviceSuccessStoresAndReturnsText() = runTest {
        val expected = sampleText("good advice")
        generator.adviceResult = Result.success(expected)
        val src = Uuid.random()

        val result = useCase.generateAdvice(listOf(src), isShort = false, engine = AIEngine.GEMINI_API_KEY)

        assertTrue(result.isSuccess)
        assertEquals(expected, result.getOrNull())
        assertEquals(expected, store.stored[HomeAITextKind.ADVICE])
        assertEquals(listOf(src), generator.lastAdviceSourceIds)
        assertEquals(false, generator.lastAdviceIsShort)
    }

    @Test
    fun generateAdvicePassesIsShortCorrectly() = runTest {
        generator.adviceResult = Result.success(sampleText())

        useCase.generateAdvice(emptyList(), isShort = true, engine = AIEngine.GEMINI_API_KEY)

        assertEquals(true, generator.lastAdviceIsShort)
    }

    @Test
    fun generateAdviceFailureIncrementsFailures() = runTest {
        generator.adviceResult = Result.failure(AIChatException.Failed("timeout"))

        val result = useCase.generateAdvice(emptyList(), isShort = false, engine = AIEngine.GEMINI_API_KEY)

        assertTrue(result.isFailure)
        assertFalse(useCase.isAdviceResting())

        useCase.generateAdvice(emptyList(), isShort = false, engine = AIEngine.GEMINI_API_KEY)
        useCase.generateAdvice(emptyList(), isShort = false, engine = AIEngine.GEMINI_API_KEY)

        assertTrue(useCase.isAdviceResting())
    }

    @Test
    fun generateAdviceSuccessResetsFailureCounter() = runTest {
        generator.adviceResult = Result.failure(AIChatException.Failed("timeout"))
        useCase.generateAdvice(emptyList(), isShort = false, engine = AIEngine.GEMINI_API_KEY)
        useCase.generateAdvice(emptyList(), isShort = false, engine = AIEngine.GEMINI_API_KEY)

        generator.adviceResult = Result.success(sampleText())
        useCase.generateAdvice(emptyList(), isShort = false, engine = AIEngine.GEMINI_API_KEY)

        assertFalse(useCase.isAdviceResting())
    }

    // ---- generatePrompt ----

    @Test
    fun generatePromptSuccessStoresAndReturnsText() = runTest {
        generator.promptResult = Result.success("what did you dream?")

        val result = useCase.generatePrompt(AIEngine.GEMINI_API_KEY)

        assertTrue(result.isSuccess)
        assertEquals("what did you dream?", result.getOrNull()?.text)
        assertEquals("what did you dream?", store.stored[HomeAITextKind.PROMPT]?.text)
        assertEquals(AIEngine.GEMINI_API_KEY, store.stored[HomeAITextKind.PROMPT]?.engine)
    }

    @Test
    fun generatePromptFailureReturnsFailure() = runTest {
        generator.promptResult = Result.failure(AIChatException.Failed("network"))

        val result = useCase.generatePrompt(AIEngine.GEMINI_API_KEY)

        assertTrue(result.isFailure)
        assertNull(store.stored[HomeAITextKind.PROMPT])
    }

    // ---- generateSummary ----

    @Test
    fun generateSummarySuccessStoresAndReturnsText() = runTest {
        val expected = sampleText("week recap")
        generator.summaryResult = Result.success(expected)
        val weekSrc = Uuid.random()

        val result = useCase.generateSummary(listOf(weekSrc), AIEngine.GEMINI_API_KEY)

        assertTrue(result.isSuccess)
        assertEquals(expected, result.getOrNull())
        assertEquals(expected, store.stored[HomeAITextKind.SUMMARY])
        assertEquals(listOf(weekSrc), generator.lastSummarySourceIds)
    }

    @Test
    fun generateSummaryFailureIncrementsFailures() = runTest {
        generator.summaryResult = Result.failure(AIChatException.Failed("timeout"))

        useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)
        useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)

        assertFalse(useCase.isSummaryResting())

        useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)

        assertTrue(useCase.isSummaryResting())
    }

    @Test
    fun generateSummarySuccessResetsFailureCounter() = runTest {
        generator.summaryResult = Result.failure(AIChatException.Failed("timeout"))
        useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)
        useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)

        generator.summaryResult = Result.success(sampleText())
        useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)

        assertFalse(useCase.isSummaryResting())
    }

    // ---- updateFeedback ----

    @Test
    fun updateFeedbackSetsAndClearsFeedback() = runTest {
        val text = sampleText("advice")
        store.allResult = Result.success(mapOf(HomeAITextKind.ADVICE to text))
        useCase.restore()

        val liked = useCase.updateFeedback(AIFeedback.HELPFUL, AIEngine.GEMINI_API_KEY)
        assertEquals(AIFeedback.HELPFUL, liked?.feedback)

        val cleared = useCase.updateFeedback(AIFeedback.HELPFUL, AIEngine.GEMINI_API_KEY)
        assertNull(cleared?.feedback)
    }

    @Test
    fun updateFeedbackReturnsNullWhenNoAdviceStored() = runTest {
        val result = useCase.updateFeedback(AIFeedback.HELPFUL, AIEngine.GEMINI_API_KEY)
        assertNull(result)
    }

    @Test
    fun updateFeedbackPersistsToStore() = runTest {
        val text = sampleText("advice")
        store.allResult = Result.success(mapOf(HomeAITextKind.ADVICE to text))
        useCase.restore()

        useCase.updateFeedback(AIFeedback.HELPFUL, AIEngine.GEMINI_API_KEY)

        assertEquals(AIFeedback.HELPFUL, store.stored[HomeAITextKind.ADVICE]?.feedback)
    }

    // ---- resetFailures ----

    @Test
    fun resetFailuresClearsBothCounters() = runTest {
        generator.adviceResult = Result.failure(AIChatException.Failed("e"))
        generator.summaryResult = Result.failure(AIChatException.Failed("e"))

        repeat(HomeAIUseCase.MAX_FAILURES) {
            useCase.generateAdvice(emptyList(), false, AIEngine.GEMINI_API_KEY)
            useCase.generateSummary(emptyList(), AIEngine.GEMINI_API_KEY)
        }
        assertTrue(useCase.isAdviceResting())
        assertTrue(useCase.isSummaryResting())

        useCase.resetFailures()

        assertFalse(useCase.isAdviceResting())
        assertFalse(useCase.isSummaryResting())
    }
}