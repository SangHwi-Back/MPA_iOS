// [NO AC] Spec: specs/home/SCREEN_SPEC.md
@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.mpa_android.viewmodel

import kotlin.uuid.Uuid
import com.example.mpa_android.data.HomeAITextKind
import com.example.mpa_android.data.HomeAITextStore
import com.example.mpa_android.data.InMemoryHomeAITextStore
import com.example.mpa_android.data.JournalRepository
import com.example.mpa_android.usecase.HomeAIUseCase
import com.example.mpa_android.usecase.JournalUseCase
import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.model.HomeAIPhase
import com.example.mpa_android.model.HomeAIStatus
import com.example.mpa_android.model.Journal
import java.time.LocalDate
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private val SAVED_CREATED: Instant = Instant.parse("2026-10-27T12:40:00Z")

private fun savedJournal() = Journal(
    day = LocalDate.of(2026, 10, 27),
    createdAt = SAVED_CREATED,
    body = "",
)

private class SavedFakeRepository(initial: List<Journal>) : JournalRepository {
    override val journals = MutableStateFlow(initial)
    override suspend fun save(journal: Journal) { journals.value = journals.value + journal }
    override suspend fun delete(id: Uuid) { journals.value = journals.value.filterNot { it.id == id } }
}

private class SavedFakeGenerator : HomeAIGenerator {
    var adviceCalls = 0
    var advice: Result<AIText> = Result.success(AIText(text = "조언", engine = AIEngine.GEMINI_NANO, generatedAt = SAVED_CREATED))
    var prompt: Result<String> = Result.success("질문")
    override suspend fun advice(sourceIds: List<Uuid>, isShort: Boolean, engine: AIEngine): AIText {
        adviceCalls++
        return advice.getOrThrow()
    }
    override suspend fun writingPrompt(engine: AIEngine): String = prompt.getOrThrow()
    override suspend fun weeklySummary(sourceIds: List<Uuid>, engine: AIEngine): AIText = advice.getOrThrow()
}

class HomeViewModelSavedTextTest {
    private val dispatcher = StandardTestDispatcher()
    private val generator = SavedFakeGenerator()
    private lateinit var viewModel: HomeViewModel
    private val state get() = viewModel.uiState.value

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun nothingIsAskedWhileStatusIsUnknown() = runTest(dispatcher) {
        val store = InMemoryHomeAITextStore()
        viewModel = HomeViewModel(JournalUseCase(SavedFakeRepository(listOf(savedJournal()))), aiUseCase = HomeAIUseCase(generator, store))
        advanceUntilIdle()

        assertEquals(0, generator.adviceCalls)
        assertEquals(HomeAIStatus.Unknown, state.aiStatus)
    }

    @Test
    fun firstStatusAsksOnce() = runTest(dispatcher) {
        val store = InMemoryHomeAITextStore()
        viewModel = HomeViewModel(JournalUseCase(SavedFakeRepository(listOf(savedJournal()))), aiUseCase = HomeAIUseCase(generator, store))
        advanceUntilIdle()
        viewModel.setAIStatus(HomeAIStatus.Available(AIEngine.GEMINI_NANO))
        advanceUntilIdle()

        assertEquals(1, generator.adviceCalls)
    }

    @Test
    fun savedAdviceIsShownWithoutAsking() = runTest(dispatcher) {
        val journal = savedJournal()
        val saved = AIText(
            text = "저장된 조언",
            engine = AIEngine.GEMINI_NANO,
            generatedAt = kotlin.time.Clock.System.now(),
            sourceJournalIds = listOf(journal.id),
        )
        val store = InMemoryHomeAITextStore(mapOf(HomeAITextKind.ADVICE to saved))
        viewModel = HomeViewModel(JournalUseCase(SavedFakeRepository(listOf(journal))), aiUseCase = HomeAIUseCase(generator, store))
        advanceUntilIdle()
        viewModel.setAIStatus(HomeAIStatus.Available(AIEngine.GEMINI_NANO))
        advanceUntilIdle()

        assertEquals(0, generator.adviceCalls)
        assertEquals(HomeAIPhase.Loaded(saved), state.advicePhase)
    }

    @Test
    fun generatedAdviceIsSaved() = runTest(dispatcher) {
        val store = InMemoryHomeAITextStore()
        viewModel = HomeViewModel(JournalUseCase(SavedFakeRepository(listOf(savedJournal()))), aiUseCase = HomeAIUseCase(generator, store))
        advanceUntilIdle()
        viewModel.setAIStatus(HomeAIStatus.Available(AIEngine.GEMINI_NANO))
        advanceUntilIdle()

        assertEquals("조언", store.all()[HomeAITextKind.ADVICE]?.text)
    }
}
