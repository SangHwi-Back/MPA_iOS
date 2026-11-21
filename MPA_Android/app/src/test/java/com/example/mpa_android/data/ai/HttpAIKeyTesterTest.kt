// [NO AC]
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.AIKeyTestFailure
import com.example.mpa_android.model.AIProvider
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HttpAIKeyTesterTest {
    private lateinit var server: MockWebServer
    private lateinit var tester: HttpAIKeyTester

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        tester = HttpAIKeyTester(OkHttpClient(), server.url("/"), server.url("/"))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun respond(code: Int) = server.enqueue(MockResponse().setResponseCode(code))

    @Test
    fun geminiRequestUsesModelsPathAndKeyHeader() = runTest {
        respond(200)
        assertNull(tester.test("AIzaTEST", AIProvider.GEMINI))

        val request = server.takeRequest()
        assertEquals("/v1beta/models", request.path)
        assertEquals("GET", request.method)
        assertEquals("AIzaTEST", request.getHeader("x-goog-api-key"))
        assertNull(request.getHeader("Authorization"))
    }

    @Test
    fun openAIRequestUsesModelsPathAndBearerHeader() = runTest {
        respond(200)
        assertNull(tester.test("sk-TEST", AIProvider.OPENAI))

        val request = server.takeRequest()
        assertEquals("/v1/models", request.path)
        assertEquals("GET", request.method)
        assertEquals("Bearer sk-TEST", request.getHeader("Authorization"))
        assertNull(request.getHeader("x-goog-api-key"))
    }

    @Test
    fun invalidKeyStatuses() = runTest {
        for (code in listOf(400, 401, 403)) {
            respond(code)
            assertEquals("status $code", AIKeyTestFailure.INVALID_KEY, tester.test("AIzaTEST", AIProvider.GEMINI))
        }
    }

    @Test
    fun rateLimitIsQuotaExceeded() = runTest {
        respond(429)
        assertEquals(AIKeyTestFailure.QUOTA_EXCEEDED, tester.test("AIzaTEST", AIProvider.GEMINI))
    }

    @Test
    fun serverErrorIsOffline() = runTest {
        for (code in listOf(500, 503)) {
            respond(code)
            assertEquals("status $code", AIKeyTestFailure.OFFLINE, tester.test("AIzaTEST", AIProvider.GEMINI))
        }
    }

    @Test
    fun networkErrorIsOffline() = runTest {
        server.shutdown()
        assertEquals(AIKeyTestFailure.OFFLINE, tester.test("AIzaTEST", AIProvider.GEMINI))
    }
}
