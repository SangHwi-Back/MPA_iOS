// [NO AC]
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.AIProvider
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URL
import kotlin.let
import kotlin.time.Duration.Companion.milliseconds

/** One turn of a conversation, in the shape of Ollama's /api/chat. */
data class AIChatMessage(val role: Role, val content: String) {
    enum class Role(val value: String) { SYSTEM("system"), USER("user"), ASSISTANT("assistant") }

    companion object {
        fun system(content: String) = AIChatMessage(Role.SYSTEM, content)
        fun user(content: String) = AIChatMessage(Role.USER, content)
        fun assistant(content: String) = AIChatMessage(Role.ASSISTANT, content)
    }
}

sealed class AIChatException(val reason: Reason) : Exception(reason.name) {
    /** 401/403, or Gemini's 400 API_KEY_INVALID. The connection should become KeyError. */
    data class InvalidKey(val body: String) : AIChatException(Reason.INVALID_KEY)
    /** [retryDelay] is in seconds. Both are null when the provider does not send them. */
    data class QuotaExceeded(val referenceUrl: URL?, val retryDelay: Long?) : AIChatException(Reason.QUOTA_EXCEEDED)
    class Offline(cause: IOException? = null) : AIChatException(Reason.OFFLINE) {
        init { cause?.let(::initCause) }
    }
    /** The provider refused to answer for safety reasons. */
    data class Blocked(val body: String) : AIChatException(Reason.BLOCKED)
    /** Server error, bad request, or a response without text. */
    data class Failed(val body: String) : AIChatException(Reason.FAILED)

    enum class Reason { INVALID_KEY, QUOTA_EXCEEDED, OFFLINE, BLOCKED, FAILED }
}

/** Sends a conversation and returns the reply text. Not streamed. */
fun interface AIChatClient {
    /** Throws [AIChatException]. */
    suspend fun chat(messages: List<AIChatMessage>): String
}

/** Model names change often. Check the provider's model list before release. */
val AIProvider.defaultChatModel: String
    get() = when (this) {
        AIProvider.GEMINI -> "gemini-3.8-flash"
        AIProvider.OPENAI -> "gpt-5.4-mini"
    }

fun AIProvider.chatClient(key: String, client: OkHttpClient): AIChatClient = when (this) {
    AIProvider.GEMINI -> GeminiChatClient(key, defaultChatModel, AIChatTransport(client))
    AIProvider.OPENAI -> OpenAIChatClient(key, defaultChatModel, AIChatTransport(client))
}

// ---- HTTP ----

/**
 * Sends the request, retrying once after 429 or 5xx, and maps the status to [AIChatException].
 *
 * The reply is not streamed, so nothing arrives until the model has written all of it, often after
 * more than OkHttp's default 10 s read timeout. Only [callTimeoutMillis] limits the wait.
 */
class AIChatTransport(
    client: OkHttpClient,
    private val retryDelayMillis: Long = 1_000,
    callTimeoutMillis: Long = 60_000,
) {
    private val client = client.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(callTimeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    suspend fun send(request: Request): String {
        val first = sendOnce(request)
        when (first) {
            is Outcome.Success -> return first.body
            is Outcome.Failure -> if (!first.retryable) throw first.error
        }
        delay(retryDelayMillis.milliseconds)
        when (val second = sendOnce(request, first)) {
            is Outcome.Success -> return second.body
            is Outcome.Failure -> throw second.error
        }
    }

    private sealed interface Outcome {
        data class Success(val body: String) : Outcome
        data class Failure(val error: AIChatException, val retryable: Boolean) : Outcome
    }

    private suspend fun sendOnce(request: Request, prevOutcome: Outcome? = null): Outcome = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val code = response.code
                when {
                    code in 200..299 -> Outcome.Success(body)
                    code == 401 || code == 403 || code == 400 && body.contains("API_KEY_INVALID") ->
                        Outcome.Failure(AIChatException.InvalidKey(body), retryable = false)
                    code == 429 -> Outcome.Failure(quotaExceeded(body, response.header("Retry-After")), retryable = prevOutcome == null)
                    code in 500..599 -> Outcome.Failure(AIChatException.Failed(body), retryable = prevOutcome == null)
                    else -> Outcome.Failure(AIChatException.Failed(body), retryable = false)
                }
            }
        } catch (e: SocketTimeoutException) {
            // The read timeout is off, so this is the connect or write timeout: the request did not get through.
            Outcome.Failure(AIChatException.Offline(e), retryable = false)
        } catch (e: InterruptedIOException) {
            // The call timeout: the provider was reached but did not answer in time, so it is not offline.
            Outcome.Failure(AIChatException.Failed(e.toString()), retryable = false)
        } catch (e: IOException) {
            Outcome.Failure(AIChatException.Offline(e), retryable = false)
        }
    }
}

/** Gemini puts the help link and the wait in `error.details`. Other providers only send `Retry-After`. */
private fun quotaExceeded(body: String, retryAfter: String?): AIChatException.QuotaExceeded {
    val details = getDetails(body) ?: JSONArray()
    var retryDelay: Long? = retryAfter?.toLongOrNull()
    var referenceUrl: URL? = null
    for (i in 0 until details.length()) {
        val detail = details.optJSONObject(i) ?: continue
        when (detail.optString("@type").substringAfterLast('.')) {
            "Help" -> referenceUrl = detail.getReferenceURL()

            "RetryInfo" -> retryDelay = detail.getRetryDelay() ?: retryDelay
        }
    }
    return AIChatException.QuotaExceeded(referenceUrl, retryDelay)
}

private fun getDetails(body: String): JSONArray? =
    runCatching { JSONObject(body).optJSONObject("error")?.optJSONArray("details") }.getOrNull()
private fun JSONObject.getReferenceURL(): URL? = optJSONArray("links")
    ?.optJSONObject(0)
    ?.optString("url")
    ?.let {
        runCatching { URL(it) }.getOrNull()
    }
private fun JSONObject.getRetryDelay(): Long? = optString("retryDelay")
    .removeSuffix("s")
    .toDoubleOrNull()
    ?.toLong()

private val JSON = "application/json".toMediaType()

private inline fun <T> parse(body: String, block: () -> T): T = try {
    block()
} catch (e: JSONException) {
    throw AIChatException.Failed(body)
}

// ---- Gemini ----

/**
 * `POST /v1beta/models/{model}:generateContent`.
 * System messages go to `systemInstruction`, and assistant turns use the role `model`.
 */
class GeminiChatClient(
    private val key: String,
    private val model: String,
    private val transport: AIChatTransport,
    private val baseUrl: HttpUrl = "https://generativelanguage.googleapis.com/".toHttpUrl(),
) : AIChatClient {

    override suspend fun chat(messages: List<AIChatMessage>): String {
        val body = transport.send(request(messages))
        return parse(body) {
            val json = JSONObject(body)
            if (json.optJSONObject("promptFeedback")?.has("blockReason") == true) {
                throw AIChatException.Blocked(body)
            }
            val candidate = json.optJSONArray("candidates")?.optJSONObject(0)
                ?: throw AIChatException.Failed(body)
            if (candidate.optString("finishReason") == "SAFETY") {
                throw AIChatException.Blocked(body)
            }
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            val text = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
            text.ifEmpty { throw AIChatException.Failed(body) }
        }
    }

    internal fun request(messages: List<AIChatMessage>): Request {
        val body = JSONObject()
        val system = messages.filter { it.role == AIChatMessage.Role.SYSTEM }.map { it.content }
        if (system.isNotEmpty()) {
            body.put("systemInstruction", content(null, system.joinToString("\n\n")))
        }
        body.put("contents", JSONArray(messages.filter { it.role != AIChatMessage.Role.SYSTEM }.map {
            content(if (it.role == AIChatMessage.Role.ASSISTANT) "model" else "user", it.content)
        }))
        return Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("v1beta/models").addPathSegment("$model:generateContent").build())
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody(JSON))
            .build()
    }

    private fun content(role: String?, text: String) = JSONObject().apply {
        if (role != null) put("role", role)
        put("parts", JSONArray().put(JSONObject().put("text", text)))
    }
}

// ---- OpenAI ----

/** `POST /v1/chat/completions`. Same message shape as Ollama. */
class OpenAIChatClient(
    private val key: String,
    private val model: String,
    private val transport: AIChatTransport,
    private val baseUrl: HttpUrl = "https://api.openai.com/".toHttpUrl(),
) : AIChatClient {

    override suspend fun chat(messages: List<AIChatMessage>): String {
        val body = transport.send(request(messages))
        return parse(body) {
            val choice = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                ?: throw AIChatException.Failed(body)
            val message = choice.getJSONObject("message")
            val refused = message.has("refusal") && !message.isNull("refusal")
            if (choice.optString("finish_reason") == "content_filter" || refused) {
                throw AIChatException.Blocked(body)
            }
            val text = if (message.isNull("content")) "" else message.optString("content")
            text.ifEmpty { throw AIChatException.Failed(body) }
        }
    }

    internal fun request(messages: List<AIChatMessage>): Request {
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray(messages.map { JSONObject().put("role", it.role.value).put("content", it.content) }))
        return Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("v1/chat/completions").build())
            .header("Authorization", "Bearer $key")
            .post(body.toString().toRequestBody(JSON))
            .build()
    }
}
