// [NO AC] Spec: specs/journal/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.model.JournalKeywordGenerator
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

class GeminiNanoUnavailableException : Exception("Gemini Nano is not available on this device")

/**
 * Extracts keywords with the on-device Gemini Nano model (ML Kit GenAI Prompt API).
 * Uses the same prompt and parser as the API key route.
 */
class GeminiNanoJournalKeywordGenerator(
    private val model: GenerativeModel = Generation.getClient(),
) : JournalKeywordGenerator {

    override suspend fun keywords(title: String, body: String): List<JournalKeyword> {
        return AIPrompts.parseKeywords(model.reply(AIPrompts.keywords(title, body)))
    }
}

/**
 * Writes the Home texts with the on-device Gemini Nano model.
 * Uses the same prompts as the API key route.
 */
class GeminiNanoHomeAIGenerator(
    private val lookup: AIJournalLookup,
    private val model: GenerativeModel = Generation.getClient(),
    private val now: () -> Instant = { Clock.System.now() },
) : HomeAIGenerator {

    override suspend fun advice(sourceIds: List<Uuid>, isShort: Boolean, engine: AIEngine): AIText {
        val sources = lookup.sources(sourceIds)
        val text = model.reply(AIPrompts.advice(sources, isShort))
        return AIText(AIPrompts.clean(text), engine, now(), sources.map { it.id })
    }

    override suspend fun writingPrompt(engine: AIEngine): String =
        AIPrompts.clean(model.reply(AIPrompts.writingPrompt()))

    override suspend fun weeklySummary(sourceIds: List<Uuid>, engine: AIEngine): AIText {
        val sources = lookup.sources(sourceIds)
        val text = model.reply(AIPrompts.weeklySummary(sources))
        return AIText(AIPrompts.clean(text), engine, now(), sources.map { it.id })
    }
}

/** System messages become the system instruction, user messages the prompt. Throws when the model is not ready. */
private suspend fun GenerativeModel.reply(messages: List<AIChatMessage>): String {
    if (checkStatus() != FeatureStatus.AVAILABLE) throw GeminiNanoUnavailableException()
    val instructions = messages.filter { it.role == AIChatMessage.Role.SYSTEM }.joinToString("\n") { it.content }
    val prompt = messages.filter { it.role == AIChatMessage.Role.USER }.joinToString("\n") { it.content }

    // Some devices have no system prompt support, so the instructions go in front of the prompt there.
    val request = if (Feature.SYSTEM_PROMPT in getAvailableFeatures()) {
        generateContentRequest(SystemInstruction(instructions), TextPart(prompt)) {}
    } else {
        generateContentRequest(TextPart("$instructions\n\n$prompt")) {}
    }
    return generateContent(request).candidates.firstOrNull()?.text.orEmpty()
}
