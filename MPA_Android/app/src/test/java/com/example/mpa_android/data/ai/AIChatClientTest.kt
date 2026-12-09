// [NO AC]
package com.example.mpa_android.data.ai

import com.example.mpa_android.data.ai.AIChatMessage.Companion.assistant
import com.example.mpa_android.data.ai.AIChatMessage.Companion.system
import com.example.mpa_android.data.ai.AIChatMessage.Companion.user
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class AIChatClientTest {
    private lateinit var server: MockWebServer
    private val transport = AIChatTransport(OkHttpClient(), retryDelayMillis = 0)
    private val openAIReply = """{"choices":[{"message":{"content":"ok"},"finish_reason":"stop"}]}"""

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun gemini() = GeminiChatClient("AIzaTEST", "gemini-test", transport, server.url("/"))
    private fun openAI() = OpenAIChatClient("sk-TEST", "gpt-test", transport, server.url("/"))

    private fun respond(code: Int, body: String = "") =
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private suspend fun assertReason(expected: AIChatException.Reason, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected $expected")
        } catch (e: AIChatException) {
            assertEquals(expected, e.reason)
        }
    }

    // ---- Gemini ----

    @Test
    fun geminiRequestAndReply() = runTest {
        respond(200, """{"candidates":[{"content":{"parts":[{"text":"A"},{"text":"B"}]},"finishReason":"STOP"}]}""")
        val reply = gemini().chat(listOf(system("sys"), user("hi"), assistant("hello"), user("again")))

        assertEquals("AB", reply)
        val request = server.takeRequest()
        assertEquals("/v1beta/models/gemini-test:generateContent", request.path)
        assertEquals("POST", request.method)
        assertEquals("AIzaTEST", request.getHeader("x-goog-api-key"))
        val body = JSONObject(request.body.readUtf8())
        val instruction = body.getJSONObject("systemInstruction")
        assertFalse(instruction.has("role"))
        assertEquals("sys", instruction.getJSONArray("parts").getJSONObject(0).getString("text"))
        val contents = body.getJSONArray("contents")
        assertEquals(
            listOf("user" to "hi", "model" to "hello", "user" to "again"),
            (0 until contents.length()).map {
                val content = contents.getJSONObject(it)
                content.getString("role") to content.getJSONArray("parts").getJSONObject(0).getString("text")
            },
        )
    }

    @Test
    fun geminiSafetyIsBlocked() = runTest {
        respond(200, """{"candidates":[{"finishReason":"SAFETY"}]}""")
        assertReason(AIChatException.Reason.BLOCKED) { gemini().chat(listOf(user("hi"))) }
    }

    @Test
    fun geminiInvalidKeyOn400() = runTest {
        respond(400, """{"error":{"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""")
        assertReason(AIChatException.Reason.INVALID_KEY) { gemini().chat(listOf(user("hi"))) }
        assertEquals(1, server.requestCount)
    }

    // ---- OpenAI ----

    @Test
    fun openAIRequestAndReply() = runTest {
        respond(200, openAIReply)
        val reply = openAI().chat(listOf(system("sys"), user("hi")))

        assertEquals("ok", reply)
        val request = server.takeRequest()
        assertEquals("/v1/chat/completions", request.path)
        assertEquals("POST", request.method)
        assertEquals("Bearer sk-TEST", request.getHeader("Authorization"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals("gpt-test", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertEquals(
            listOf("system" to "sys", "user" to "hi"),
            (0 until messages.length()).map {
                messages.getJSONObject(it).getString("role") to messages.getJSONObject(it).getString("content")
            },
        )
    }

    @Test
    fun openAIInvalidKeyOn401() = runTest {
        respond(401, """{"error":{"message":"Incorrect API key"}}""")
        assertReason(AIChatException.Reason.INVALID_KEY) { openAI().chat(listOf(user("hi"))) }
        assertEquals(1, server.requestCount)
    }

    // ---- Retry and errors ----

    @Test
    fun rateLimitRetriesOnceThenSucceeds() = runTest {
        respond(429)
        respond(200, openAIReply)

        assertEquals("ok", openAI().chat(listOf(user("hi"))))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun geminiQuotaReadsHelpLinkAndRetryDelay() = runTest {
        val body = """{"error":{"code":429,"details":[
            {"@type":"type.googleapis.com/google.rpc.Help","links":[{"url":"https://aistudio.google.com/docs/rate-limits"}]},
            {"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"31690s"}]}}"""
        respond(429, body)
        respond(429, body)
        try {
            gemini().chat(listOf(user("hi")))
            fail("Expected QuotaExceeded")
        } catch (e: AIChatException.QuotaExceeded) {
            assertEquals("https://aistudio.google.com/docs/rate-limits", e.referenceUrl.toString())
            assertEquals(31690L, e.retryDelay)
        }
    }

    @Test
    fun quotaWithoutDetailsReadsRetryAfterHeader() = runTest {
        repeat(2) { server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "20").setBody("{}")) }
        try {
            openAI().chat(listOf(user("hi")))
            fail("Expected QuotaExceeded")
        } catch (e: AIChatException.QuotaExceeded) {
            assertEquals(null, e.referenceUrl)
            assertEquals(20L, e.retryDelay)
        }
    }

    @Test
    fun serverErrorFailsAfterOneRetry() = runTest {
        respond(500)
        respond(500)
        assertReason(AIChatException.Reason.FAILED) { openAI().chat(listOf(user("hi"))) }
        assertEquals(2, server.requestCount)
    }

    @Test
    fun otherClientErrorFailsWithoutRetry() = runTest {
        respond(404, """{"error":{"message":"Not found"}}""")
        assertReason(AIChatException.Reason.FAILED) { openAI().chat(listOf(user("hi"))) }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun networkErrorIsOffline() = runTest {
        server.shutdown()
        assertReason(AIChatException.Reason.OFFLINE) { openAI().chat(listOf(user("hi"))) }
    }

    @Test
    fun slowReplyOutlivesTheClientReadTimeout() = runTest {
        val transport = AIChatTransport(OkHttpClient.Builder().readTimeout(100, TimeUnit.MILLISECONDS).build(), retryDelayMillis = 0)
        val client = OpenAIChatClient("sk-TEST", "gpt-test", transport, server.url("/"))
        server.enqueue(MockResponse().setResponseCode(200).setBody(openAIReply).setHeadersDelay(500, TimeUnit.MILLISECONDS))
        assertEquals("ok", client.chat(listOf(user("hi"))))
    }

    @Test
    fun callTimeoutIsFailedNotOffline() = runTest {
        val transport = AIChatTransport(OkHttpClient(), retryDelayMillis = 0, callTimeoutMillis = 200)
        val client = OpenAIChatClient("sk-TEST", "gpt-test", transport, server.url("/"))
        server.enqueue(MockResponse().setResponseCode(200).setBody(openAIReply).setHeadersDelay(2, TimeUnit.SECONDS))
        assertReason(AIChatException.Reason.FAILED) { client.chat(listOf(user("hi"))) }
        assertEquals(1, server.requestCount)
    }
}
