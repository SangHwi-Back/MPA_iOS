// [NO AC] Spec: specs/journal/SCREEN_SPEC.md

package com.example.mpa_android.model

import com.example.mpa_android.data.ai.AIChatException
import kotlin.uuid.Uuid
import java.time.LocalDate
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** The keyword failure line (journal 3.3). Null is a failure whose reason is not known any more. */
val AIChatException.Reason?.keywordFailureMessage: String
    get() = when (this) {
        AIChatException.Reason.INVALID_KEY -> "API 키가 올바르지 않아 키워드를 만들지 못했어요"
        AIChatException.Reason.QUOTA_EXCEEDED -> "AI 요청이 너무 많아요. 잠시 후 다시 불러와 주세요"
        AIChatException.Reason.OFFLINE -> "인터넷에 연결되면 다시 불러와 주세요"
        AIChatException.Reason.BLOCKED -> "AI가 이 일기에서는 키워드를 찾지 않았어요"
        AIChatException.Reason.FAILED, null -> "키워드를 만들지 못했어요"
    }

/** The AI comment failure line (journal 3.8). */
val AIChatException.Reason?.commentFailureMessage: String
    get() = when (this) {
        AIChatException.Reason.INVALID_KEY -> "API 키가 올바르지 않아 AI 한마디를 만들지 못했어요."
        AIChatException.Reason.QUOTA_EXCEEDED -> "AI 요청이 너무 많아요. 잠시 후 다시 시도해 주세요."
        AIChatException.Reason.OFFLINE -> "인터넷에 연결되면 다시 시도해 주세요."
        AIChatException.Reason.BLOCKED -> "AI가 이 일기에는 답하지 않았어요."
        AIChatException.Reason.FAILED, null -> "AI 한마디를 만들지 못했어요."
    }

/** The device AI and unexpected errors count as a plain failure (journal 3.3). */
val Throwable.chatFailureReason: AIChatException.Reason
    get() = (this as? AIChatException)?.reason ?: AIChatException.Reason.FAILED

/** Number of principle color stages (0 = most recent … 4 = oldest). */
const val PRINCIPLE_STAGE_COUNT = 5

/** Principle color stage per keyword, in quintiles of each keyword's last appearance. */
fun List<Journal>.keywordStages(): Map<String, Int> {
    val lastSeen = mutableMapOf<String, LocalDate>()
    forEach { journal ->
        journal.visibleKeywords.forEach { keyword ->
            val current = lastSeen[keyword.name]
            if (current == null || journal.day > current) lastSeen[keyword.name] = journal.day
        }
    }
    val ordered = lastSeen.entries.sortedWith(
        compareByDescending<Map.Entry<String, LocalDate>> { it.value }.thenBy { it.key },
    )
    return ordered.withIndex().associate { (index, entry) -> entry.key to index * PRINCIPLE_STAGE_COUNT / ordered.size }
}

/** Everything the keyword sheet shows for one keyword. */
data class JournalKeywordSummary(
    val name: String,
    val stage: Int,
    /** Entries where the keyword was extracted and not excluded, newest first. */
    val entries: List<Journal>,
    val firstSeen: LocalDate,
    /** True when the keyword is one of the current top principles. */
    val isPrinciple: Boolean,
)

/** Writes the "이 일기에 대한 AI 한마디" text for an entry. Throws when generation fails. */
fun interface JournalCommentGenerator {
    suspend fun comment(journalId: Uuid, title: String, body: String): AIText
}

/** Returns a fixed comment after a short delay. Replace with Gemini Nano or the API key provider. */
class StubJournalCommentGenerator(
    private val engine: AIEngine = AIEngine.GEMINI_NANO,
) : JournalCommentGenerator {
    override suspend fun comment(journalId: Uuid, title: String, body: String): AIText {
        delay(1_200.milliseconds)
        return AIText(
            text = "듣는 쪽을 택하자 문제의 진짜 모양이 보였네요. 다음 회의에는 첫 질문 하나를 미리 적어 가 보는 건 어때요?",
            engine = engine,
            generatedAt = Clock.System.now(),
            sourceJournalIds = listOf(journalId),
        )
    }
}

/** Extracts keywords from an entry when it is first saved, or when the user reloads them. */
fun interface JournalKeywordGenerator {
    /** Most important first. */
    suspend fun keywords(title: String, body: String): List<JournalKeyword>
}

/** Returns fixed keywords after a short delay. Replace with Gemini Nano. */
class StubJournalKeywordGenerator(private val delayMillis: Long = 1_200) : JournalKeywordGenerator {
    override suspend fun keywords(title: String, body: String): List<JournalKeyword> {
        delay(delayMillis.milliseconds)
        return listOf(
            JournalKeyword("경청", KeywordSource.AI, influence = 0.92),
            JournalKeyword("솔직함", KeywordSource.AI, influence = 0.61),
        )
    }
}

/** Local check that swaps the AI comment for the help resource card. */
object JournalSensitiveContent {
    val phrases = listOf("죽고 싶", "죽고싶", "자살", "자해", "사라지고 싶", "살기 싫", "살고 싶지 않")

    fun isSensitive(text: String): Boolean {
        val compact = text.replace(" ", "")
        return phrases.any { compact.contains(it.replace(" ", "")) }
    }
}
