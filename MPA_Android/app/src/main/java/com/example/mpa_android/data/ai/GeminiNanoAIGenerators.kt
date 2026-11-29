// [NO AC] Spec: specs/journal/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.model.JournalKeywordGenerator
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest

class GeminiNanoUnavailableException : Exception("Gemini Nano is not available on this device")

/**
 * Extracts keywords with the on-device Gemini Nano model (ML Kit GenAI Prompt API).
 * Uses the same prompt and parser as the API key route.
 */
class GeminiNanoJournalKeywordGenerator(
    private val model: GenerativeModel = Generation.getClient(),
) : JournalKeywordGenerator {

    override suspend fun keywords(title: String, body: String): List<JournalKeyword> {
        if (model.checkStatus() != FeatureStatus.AVAILABLE) throw GeminiNanoUnavailableException()
        val messages = AIPrompts.keywords(title, body)
        val instructions = messages.filter { it.role == AIChatMessage.Role.SYSTEM }.joinToString("\n") { it.content }
        val prompt = messages.filter { it.role == AIChatMessage.Role.USER }.joinToString("\n") { it.content }

        // Some devices have no system prompt support, so the instructions go in front of the prompt there.
        val request = if (Feature.SYSTEM_PROMPT in model.getAvailableFeatures()) {
            generateContentRequest(SystemInstruction(instructions), TextPart(prompt)) {}
        } else {
            generateContentRequest(TextPart("$instructions\n\n$prompt")) {}
        }
        val text = model.generateContent(request).candidates.firstOrNull()?.text.orEmpty()
        return AIPrompts.parseKeywords(text)
    }
}
