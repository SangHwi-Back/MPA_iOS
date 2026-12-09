// [NO AC] Spec: specs/home/SCREEN_SPEC.md
@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.mpa_android.viewmodel

import kotlin.uuid.Uuid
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private val CHAT_CREATED: Instant = Instant.parse("2026-10-27T12:40:00Z")

private fun chatJournal() = Journal(
    day = LocalDate.of(2026, 10, 27),
    createdAt = CHAT_CREATED,
    body = "",
)

private class ChatFakeRepository(initial: List<Journal>) : JournalRepository {
    override val journals = MutableStateFlow(initial)
    override suspend fun save(journal: Journal) { journals.value = journals.value + journal }
    override suspend fun delete(id: Uuid) { journals.value = journals.value.filterNot { it.id == id } }
}

private class ChatFakeGenerator : HomeAIGenerator {
    var advice: Result<AIText> = Result.success(AIText(text = "조언", engine = AIEngine.GEMINI_NANO, generatedAt = CHAT_CREATED))
    var prompt: Result<String> = Result.success("질문")
    override suspend fun advice(sourceIds: List<Uuid>, isShort: Boolean, engine: AIEngine): AIText = advice.getOrThrow()
    override suspend fun writingPrompt(engine: AIEngine): String = prompt.getOrThrow()
    override suspend fun weeklySummary(sourceIds: List<Uuid>, engine: AIEngine): AIText = advice.getOrThrow()
}

class HomeViewModelChatFailedTest {
    private val dispatcher = StandardTestDispatcher()
    private val generator = ChatFakeGenerator()
    private lateinit var viewModel: HomeViewModel
    private val state get() = viewModel.uiState.value

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun TestScope.open() {
        viewModel = HomeViewModel(JournalUseCase(ChatFakeRepository(listOf(chatJournal()))), aiUseCase = HomeAIUseCase(generator, InMemoryHomeAITextStore()))
        advanceUntilIdle()
        // Nothing is asked for until the connection is known.
        viewModel.setAIStatus(HomeAIStatus.Available(AIEngine.GEMINI_NANO))
        advanceUntilIdle()
    }

    @Test
    fun quotaFailureShowsChatFailed() = runTest(dispatcher) {
        generator.advice = Result.failure(AIChatException.QuotaExceeded(null, null))
        generator.prompt = Result.failure(AIChatException.QuotaExceeded(null, null))
        open()

        assertEquals(AIChatException.Reason.QUOTA_EXCEEDED, state.chatFailure?.reason)
        assertEquals(HomeAIPhase.Failed, state.advicePhase)
    }

    @Test
    fun unknownErrorIsFailed() = runTest(dispatcher) {
        generator.advice = Result.failure(IllegalStateException())
        generator.prompt = Result.failure(IllegalStateException())
        open()

        assertEquals(AIChatException.Reason.FAILED, state.chatFailure?.reason)
    }

    @Test
    fun successClearsFailure() = runTest(dispatcher) {
        generator.advice = Result.failure(AIChatException.Offline())
        open()

        generator.advice = Result.success(AIText(text = "조언", engine = AIEngine.GEMINI_NANO, generatedAt = CHAT_CREATED))
        viewModel.generateAdvice()
        advanceUntilIdle()

        assertNull(state.chatFailure)
    }

    @Test
    fun connectionChangeClearsFailure() = runTest(dispatcher) {
        generator.advice = Result.failure(AIChatException.QuotaExceeded(null, null))
        generator.prompt = Result.failure(AIChatException.QuotaExceeded(null, null))
        open()

        generator.prompt = Result.success("질문")
        viewModel.setAIStatus(HomeAIStatus.KeyError(AIEngine.GEMINI_NANO))
        advanceUntilIdle()

        assertNull(state.chatFailure)
        assertEquals(HomeAIStatus.KeyError(AIEngine.GEMINI_NANO), state.aiStatus)
    }

    @Test
    fun invalidKeyShowsKeyErrorWarning() = runTest(dispatcher) {
        generator.advice = Result.failure(AIChatException.InvalidKey(""))
        generator.prompt = Result.failure(AIChatException.InvalidKey(""))
        open()

        generator.prompt = Result.success("질문")
        viewModel.setAIStatus(HomeAIStatus.KeyError(AIEngine.GEMINI_NANO))
        advanceUntilIdle()

        assertNull(state.chatFailure)
        assertEquals(AIChatException.Reason.INVALID_KEY, state.aiException?.reason)
        assertEquals(HomeAIPhase.Idle, state.advicePhase)
    }
}
