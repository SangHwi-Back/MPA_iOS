// [NO AC] Spec: specs/journal/SCREEN_SPEC.md
@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package com.example.mpa_android.data

import com.android.identity.util.UUID
import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.AIPrompts
import com.example.mpa_android.data.ai.AIRoute
import com.example.mpa_android.data.ai.RoutedJournalKeywordGenerator
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AnalysisState
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.model.KeywordSource
import java.time.LocalDate
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private class KeywordFakeRepository(initial: List<Journal>) : JournalRepository {
    private val state = MutableStateFlow(initial)
    override val journals: Flow<List<Journal>> = state
    val current: List<Journal> get() = state.value

    override suspend fun save(journal: Journal) {
        val list = state.value
        state.value = if (list.any { it.id == journal.id }) {
            list.map { if (it.id == journal.id) journal else it }
        } else {
            list + journal
        }
    }

    override suspend fun delete(id: UUID) {
        state.value = state.value.filterNot { it.id == id }
    }
}

private val CREATED = Instant.fromEpochSeconds(1_000)

private fun ai(name: String, influence: Double = 0.9) = JournalKeyword(name, KeywordSource.AI, influence)

private fun entry() = Journal(
    day = LocalDate.of(2026, 10, 27),
    createdAt = CREATED,
    title = "t",
    body = "b",
    keywords = listOf(JournalKeyword("기존", KeywordSource.USER, 1.0)),
)

class JournalKeywordTest {

    // ---- parseKeywords ----

    @Test
    fun parseKeywordsHandlesMixedLines() {
        val result = AIPrompts.parseKeywords("1. 경청\n- 솔직함\n#용기\n\n경청")
        assertEquals(listOf("경청", "솔직함", "용기"), result.map { it.name })
        assertTrue(result.all { it.source == KeywordSource.AI })
        assertEquals(1.0, result.first().influence, 0.0)
    }

    @Test
    fun parseKeywordsAcceptsCommas() {
        assertEquals(listOf("경청", "솔직함"), AIPrompts.parseKeywords("\"경청\", 솔직함").map { it.name })
    }

    @Test
    fun parseKeywordsKeepsFive() {
        val result = AIPrompts.parseKeywords("가가\n나나\n다다\n라라\n마마\n바바\n사사")
        assertEquals(listOf("가가", "나나", "다다", "라라", "마마"), result.map { it.name })
    }

    // ---- Journal.withKeywords ----

    @Test
    fun withKeywordsReplacesEverything() {
        val journal = Journal(
            day = LocalDate.of(2026, 10, 27),
            createdAt = CREATED,
            keywords = listOf(
                JournalKeyword("직접", KeywordSource.USER, 1.0),
                JournalKeyword("제외", KeywordSource.AI, 0.5, isExcluded = true),
            ),
        )
        val updated = journal.withKeywords(listOf(ai("경청")), CREATED)

        assertEquals(listOf("경청"), updated.keywords.map { it.name })
        assertEquals(AnalysisState.Analyzed(CREATED), updated.analysisState)
    }

    // ---- JournalKeywordUpdater ----

    @Test
    fun reloadStoresKeywords() = runTest {
        val repository = KeywordFakeRepository(listOf(entry()))
        val updater = JournalKeywordUpdater(repository, { _, _ -> listOf(ai("경청")) }, this)

        updater.reload(repository.current.first())
        advanceUntilIdle()

        val stored = repository.current.first()
        assertEquals(listOf("경청"), stored.keywords.map { it.name })
        assertTrue(stored.analysisState is AnalysisState.Analyzed)
    }

    @Test
    fun reloadFailureKeepsKeywords() = runTest {
        val repository = KeywordFakeRepository(listOf(entry()))
        val updater = JournalKeywordUpdater(
            repository,
            { _, _ -> throw AIChatException(AIChatException.Reason.OFFLINE) },
            this,
        )

        updater.reload(repository.current.first())
        advanceUntilIdle()

        val stored = repository.current.first()
        assertEquals(AnalysisState.Failed, stored.analysisState)
        assertEquals(listOf("기존"), stored.keywords.map { it.name })
    }

    @Test
    fun reloadKeepsEditsMadeWhileWaiting() = runTest {
        val repository = KeywordFakeRepository(listOf(entry()))
        val updater = JournalKeywordUpdater(
            repository,
            { _, _ ->
                repository.save(repository.current.first().copy(title = "바뀜"))
                listOf(ai("경청"))
            },
            this,
        )

        updater.reload(repository.current.first())
        advanceUntilIdle()

        val stored = repository.current.first()
        assertEquals("바뀜", stored.title)
        assertEquals(listOf("경청"), stored.keywords.map { it.name })
    }

    // ---- RoutedJournalKeywordGenerator ----

    @Test
    fun routedApiKeyParsesReply() = runTest {
        val generator = RoutedJournalKeywordGenerator(
            { AIRoute.ApiKey({ "경청\n솔직함" }, AIEngine.GEMINI_API_KEY) },
            AIKeyRejections(),
            { _, _ -> emptyList() },
        )

        assertEquals(listOf("경청", "솔직함"), generator.keywords("t", "b").map { it.name })
    }

    @Test
    fun routedDeviceUsesDevice() = runTest {
        val generator = RoutedJournalKeywordGenerator({ AIRoute.Device }, AIKeyRejections(), { _, _ -> listOf(ai("기기")) })

        assertEquals(listOf("기기"), generator.keywords("t", "b").map { it.name })
    }

    @Test
    fun routedInvalidKeyReportsAndRethrows() = runTest {
        val rejections = AIKeyRejections()
        val reports = mutableListOf<Unit>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { rejections.events.collect { reports += it } }
        val generator = RoutedJournalKeywordGenerator(
            { AIRoute.ApiKey({ throw AIChatException(AIChatException.Reason.INVALID_KEY) }, AIEngine.GEMINI_API_KEY) },
            rejections,
            { _, _ -> emptyList() },
        )

        try {
            generator.keywords("t", "b")
            fail("Expected INVALID_KEY")
        } catch (e: AIChatException) {
            assertEquals(AIChatException.Reason.INVALID_KEY, e.reason)
        }
        assertEquals(1, reports.size)
        job.cancel()
    }
}
