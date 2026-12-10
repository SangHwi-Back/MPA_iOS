// [NO AC] Spec: specs/home/SCREEN_SPEC.md
@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.mpa_android.data.ai

import kotlin.uuid.Uuid
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeSamples
import com.example.mpa_android.model.JournalCommentGenerator
import com.example.mpa_android.model.StubHomeAIGenerator
import java.time.LocalDate
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private class FakeChatClient : AIChatClient {
    var reply = "답"
    var error: AIChatException? = null
    val received = mutableListOf<List<AIChatMessage>>()

    override suspend fun chat(messages: List<AIChatMessage>): String {
        received += messages
        error?.let { throw it }
        return reply
    }
}

class RoutedAIGeneratorsTest {
    private val fixedNow = Instant.fromEpochSeconds(1_000)
    private val a = AIJournalSource(Uuid.random(), LocalDate.of(2026, 11, 2), "산책", "공원을 걸었다", listOf("걷기"))
    private val b = AIJournalSource(Uuid.random(), LocalDate.of(2026, 11, 3), "", "회의에서 끝까지 들었다", listOf("경청"))
    private val client = FakeChatClient()
    private val rejections = AIKeyRejections()

    private fun home(route: AIRoute, sources: List<AIJournalSource> = listOf(b, a)) = RoutedHomeAIGenerator(
        route = { route },
        rejections = rejections,
        lookup = { sources },
        device = StubHomeAIGenerator(delayMillis = 0),
        now = { fixedNow },
    )

    private suspend fun assertReason(expected: AIChatException.Reason, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected $expected")
        } catch (e: AIChatException) {
            assertEquals(expected, e.reason)
        }
    }

    /** Counts rejection reports while [block] runs. */
    /** The generators switch to Dispatchers.IO, so [block] runs inline instead of on the test scheduler. */
    private suspend fun kotlinx.coroutines.test.TestScope.countRejections(block: suspend () -> Unit): Int {
        var count = 0
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { rejections.events.collect { count++ } }
        block()
        testScheduler.advanceUntilIdle()
        job.cancel()
        return count
    }

    // ---- Home ----

    @Test
    fun deviceRouteUsesDeviceGenerator() = runTest {
        val text = home(AIRoute.Device).advice(listOf(a.id), isShort = false, engine = AIEngine.GEMINI_NANO)

        assertEquals(HomeSamples.ADVICE, text.text)
        assertEquals(AIEngine.GEMINI_NANO, text.engine)
        assertTrue(client.received.isEmpty())
    }

    @Test
    fun savedKeyIsNotCalledForOnDeviceEngine() = runTest {
        val text = home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY))
            .advice(listOf(a.id), isShort = false, engine = AIEngine.GEMINI_NANO)

        assertEquals(AIEngine.GEMINI_NANO, text.engine)
        assertTrue(client.received.isEmpty())
    }

    @Test
    fun adviceUsesKeyEngineAndSources() = runTest {
        client.reply = "  “오늘은 걸어 보는 건 어때요?”  "
        val text = home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY))
            .advice(listOf(b.id, a.id), isShort = false, engine = AIEngine.GEMINI_API_KEY)

        assertEquals("오늘은 걸어 보는 건 어때요?", text.text)
        assertEquals(AIEngine.GEMINI_API_KEY, text.engine)
        assertEquals(fixedNow, text.generatedAt)
        assertEquals(listOf(b.id, a.id), text.sourceJournalIds)

        val messages = client.received.single()
        assertEquals(AIChatMessage.Role.SYSTEM, messages.first().role)
        val user = messages.last().content
        assertTrue(user.contains("산책"))
        assertTrue(user.contains("(제목 없음)"))
        assertTrue(user.contains("키워드: 경청"))
        assertTrue("Entries go oldest first", user.indexOf("산책") < user.indexOf("회의"))
    }

    @Test
    fun longBodyIsCut() = runTest {
        val long = AIJournalSource(Uuid.random(), LocalDate.of(2026, 11, 4), "긴 일기", "가".repeat(700), emptyList())
        home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY), listOf(long))
            .advice(listOf(long.id), isShort = true, engine = AIEngine.GEMINI_API_KEY)

        val user = client.received.single().last().content
        assertFalse(user.contains("가".repeat(AIPrompts.SOURCE_BODY_LIMIT + 1)))
        assertTrue(user.contains("…"))
    }

    @Test
    fun writingPromptSendsNoJournal() = runTest {
        var lookups = 0
        client.reply = "오늘 가장 오래 머문 생각은 무엇이었나요?\n"
        val generator = RoutedHomeAIGenerator(
            route = { AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY) },
            rejections = rejections,
            lookup = { lookups++; emptyList() },
            device = StubHomeAIGenerator(delayMillis = 0),
        )

        assertEquals("오늘 가장 오래 머문 생각은 무엇이었나요?", generator.writingPrompt(AIEngine.GEMINI_API_KEY))
        assertEquals(0, lookups)
    }

    @Test
    fun weeklySummaryUsesKeyEngineAndSources() = runTest {
        val text = home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY))
            .weeklySummary(listOf(a.id, b.id), AIEngine.GEMINI_API_KEY)

        assertEquals(AIEngine.GEMINI_API_KEY, text.engine)
        assertEquals(listOf(b.id, a.id), text.sourceJournalIds)
    }

    // ---- Key errors ----

    @Test
    fun invalidKeyIsReportedAndRethrown() = runTest {
        client.error = AIChatException.InvalidKey("")
        val generator = home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY))

        val reports = countRejections {
            assertReason(AIChatException.Reason.INVALID_KEY) {
                generator.advice(listOf(a.id), isShort = false, engine = AIEngine.GEMINI_API_KEY)
            }
        }
        assertEquals(1, reports)
    }

    @Test
    fun quotaIsNotReported() = runTest {
        client.error = AIChatException.QuotaExceeded(null, null)
        val generator = home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY))

        val reports = countRejections {
            assertReason(AIChatException.Reason.QUOTA_EXCEEDED) {
                generator.weeklySummary(listOf(a.id), AIEngine.GEMINI_API_KEY)
            }
        }
        assertEquals(0, reports)
    }

    @Test
    fun offlineIsNotReported() = runTest {
        client.error = AIChatException.Offline()
        val generator = home(AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY))

        val reports = countRejections {
            assertReason(AIChatException.Reason.OFFLINE) { generator.writingPrompt(AIEngine.GEMINI_API_KEY) }
        }
        assertEquals(0, reports)
    }

    // ---- Journal ----

    @Test
    fun commentUsesEntryAsSource() = runTest {
        val id = Uuid.random()
        val generator = RoutedJournalCommentGenerator(
            route = { AIRoute.ApiKey(client, AIEngine.GEMINI_API_KEY) },
            rejections = rejections,
            device = { _, _, _ -> error("device not expected") },
        )
        val text = generator.comment(id, title = "", body = "본문")

        assertEquals(AIEngine.GEMINI_API_KEY, text.engine)
        assertEquals(listOf(id), text.sourceJournalIds)
        val user = client.received.single().last().content
        assertTrue(user.contains("제목: (없음)"))
        assertTrue(user.contains("본문"))
    }

    @Test
    fun commentDeviceRoute() = runTest {
        val expected = AIText("기기", AIEngine.GEMINI_NANO, fixedNow, emptyList())
        val device = JournalCommentGenerator { _, _, _ -> expected }
        val generator = RoutedJournalCommentGenerator({ AIRoute.Device }, rejections, device)

        assertEquals(expected, generator.comment(Uuid.random(), "t", "b"))
        assertTrue(client.received.isEmpty())
    }

    // ---- Route provider ----

    @Test
    fun routeFollowsConnection() {
        val provider = AIConnectionRepository(
            com.example.mpa_android.model.AIDeviceStateProvider { com.example.mpa_android.model.AIUnavailableReason.UNSUPPORTED },
            InMemoryAIKeyStore(),
            InMemoryOnDeviceAIPreferences(),
            okhttp3.OkHttpClient(),
            AIKeyRejections(),
        )
        assertEquals(AIRoute.Device, provider.current())

        provider.saveConnection("AIzaabcdefxyz", com.example.mpa_android.model.AIKeyConnection(
            com.example.mpa_android.model.AIProvider.GEMINI, "masked", 1, 1,
        ))
        assertEquals(AIEngine.GEMINI_API_KEY, (provider.current() as AIRoute.ApiKey).engine)

        provider.disconnect()
        assertEquals(AIRoute.Device, provider.current())
    }
}
