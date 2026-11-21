// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.AIKeyTestFailure
import com.example.mpa_android.model.AIKeyTester
import com.example.mpa_android.model.AIProvider
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Tests a key by listing the provider's models. The request uses no tokens. */
class HttpAIKeyTester(
    client: OkHttpClient,
    private val geminiBaseUrl: HttpUrl = GEMINI_BASE_URL,
    private val openAIBaseUrl: HttpUrl = OPENAI_BASE_URL,
) : AIKeyTester {

    @Inject constructor(client: OkHttpClient) : this(client, GEMINI_BASE_URL, OPENAI_BASE_URL)

    private val client = client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()

    override suspend fun test(key: String, provider: AIProvider): AIKeyTestFailure? = withContext(Dispatchers.IO) {
        try {
            client.newCall(request(key, provider)).execute().use { failure(it.code) }
        } catch (e: IOException) {
            AIKeyTestFailure.OFFLINE
        }
    }

    internal fun request(key: String, provider: AIProvider): Request = when (provider) {
        AIProvider.GEMINI -> Request.Builder()
            .url(geminiBaseUrl.newBuilder().addPathSegments("v1beta/models").build())
            .header("x-goog-api-key", key)
        AIProvider.OPENAI -> Request.Builder()
            .url(openAIBaseUrl.newBuilder().addPathSegments("v1/models").build())
            .header("Authorization", "Bearer $key")
    }.get().build()

    companion object {
        val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/".toHttpUrl()
        val OPENAI_BASE_URL = "https://api.openai.com/".toHttpUrl()

        /**
         * Gemini answers a bad key with 400 (API_KEY_INVALID), OpenAI with 401.
         * Server errors keep the current connection, like being offline.
         */
        fun failure(statusCode: Int): AIKeyTestFailure? = when (statusCode) {
            in 200..299 -> null
            400, 401, 403 -> AIKeyTestFailure.INVALID_KEY
            429 -> AIKeyTestFailure.QUOTA_EXCEEDED
            else -> AIKeyTestFailure.OFFLINE
        }
    }
}
