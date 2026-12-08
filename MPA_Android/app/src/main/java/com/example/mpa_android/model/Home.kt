package com.example.mpa_android.model

import androidx.room.util.newStringBuilder
import com.example.mpa_android.data.ai.AIChatException
import kotlin.uuid.Uuid
import java.time.LocalDate
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

val AIProvider.engine: AIEngine
    get() = when (this) {
        AIProvider.GEMINI -> AIEngine.GEMINI_API_KEY
        AIProvider.OPENAI -> AIEngine.OPENAI_API_KEY
    }

private const val AIChatExceptionInvalidKeyHomeMessage      = "API 키가 올바르지 않아요."
private const val AIChatExceptionQuotaExceededHomeMessage   = "AI 요청이 너무 많아요. 잠시 후 다시 시도해 주세요."
private const val AIChatExceptionOfflineHomeMessage         = "인터넷에 연결되면 다시 시도해 주세요."
private const val AIChatExceptionBlockedHomeMessage         = "AI가 이 내용에는 답하지 않았어요."
private const val AIChatExceptionFailedHomeMessage          = "AI 요청이 실패했어요. 잠시 후 다시 시도해 주세요."

private const val AIChatExceptionInvalidKeyHomeWarningText  = "키 에러"
private const val AIChatExceptionQuotaExceededHomeWarningText = "요청 초과"

private const val AIChatExceptionInvalidKeyHomeWarningLabel = "API 키 오류"
private const val AIChatExceptionQuotaExceededHomeWarningLabel = "AI 요청 초과"
private const val AIChatExceptionOfflineHomeWarningLabel = "인터넷 연결 끊김"
private const val AIChatExceptionBlockedHomeWarningLabel = "AI가 답변을 거부함"
private const val AIChatExceptionFailedHomeWarningLabel = "AI 요청 실패"
/** One line in the warning dialog of a failed call (3.12). The response body is never read, so no retry time. */
val AIChatException.Reason.homeAlertMessage: String
    get() = when (this) {
        AIChatException.Reason.INVALID_KEY -> AIChatExceptionInvalidKeyHomeMessage
        AIChatException.Reason.QUOTA_EXCEEDED -> AIChatExceptionQuotaExceededHomeMessage
        AIChatException.Reason.OFFLINE -> AIChatExceptionOfflineHomeMessage
        AIChatException.Reason.BLOCKED -> AIChatExceptionBlockedHomeMessage
        AIChatException.Reason.FAILED -> AIChatExceptionFailedHomeMessage
    }

val AIChatException.homeAlertMessage: String
    get() = when (this) {
        is AIChatException.InvalidKey -> AIChatExceptionInvalidKeyHomeMessage
        is AIChatException.QuotaExceeded -> buildString {
            append(AIChatExceptionQuotaExceededHomeMessage)
            retryDelay?.seconds?.toComponents { hours, minutes, _, _ ->
                append("\n재시도까지 ")
                if (hours > 0) append("${hours}시간 ")
                append("${minutes.coerceAtLeast(1)}분")
            }
            referenceUrl?.let { append("\n자세한 정보: $it") }
        }
        is AIChatException.Offline -> AIChatExceptionOfflineHomeMessage
        is AIChatException.Blocked -> AIChatExceptionBlockedHomeMessage
        is AIChatException.Failed -> AIChatExceptionFailedHomeMessage
    }

/** Text inside the warning button (3.12). Null for an icon-only circle. */
val AIChatException.Reason.homeWarningText: String?
    get() = when (this) {
        AIChatException.Reason.INVALID_KEY -> AIChatExceptionInvalidKeyHomeWarningText
        AIChatException.Reason.QUOTA_EXCEEDED -> AIChatExceptionQuotaExceededHomeWarningText
        AIChatException.Reason.OFFLINE, AIChatException.Reason.BLOCKED, AIChatException.Reason.FAILED -> null
    }

val AIChatException.homeWarningText: String?
    get() = when (this) {
        is AIChatException.InvalidKey -> AIChatExceptionInvalidKeyHomeWarningText
        is AIChatException.QuotaExceeded -> AIChatExceptionQuotaExceededHomeWarningText
        else -> null
    }

/** Accessibility label of the warning button (3.12). */
val AIChatException.Reason.homeWarningLabel: String
    get() = when (this) {
        AIChatException.Reason.INVALID_KEY -> AIChatExceptionInvalidKeyHomeWarningLabel
        AIChatException.Reason.QUOTA_EXCEEDED -> AIChatExceptionQuotaExceededHomeWarningLabel
        AIChatException.Reason.OFFLINE -> AIChatExceptionOfflineHomeWarningLabel
        AIChatException.Reason.BLOCKED -> AIChatExceptionBlockedHomeWarningLabel
        AIChatException.Reason.FAILED -> AIChatExceptionFailedHomeWarningLabel
    }
val AIChatException.homeWarningLabel: String
    get() = when (this) {
        is AIChatException.InvalidKey -> AIChatExceptionInvalidKeyHomeWarningLabel
        is AIChatException.QuotaExceeded -> AIChatExceptionQuotaExceededHomeWarningLabel
        is AIChatException.Offline -> AIChatExceptionOfflineHomeWarningLabel
        is AIChatException.Blocked -> AIChatExceptionBlockedHomeWarningLabel
        is AIChatException.Failed -> AIChatExceptionFailedHomeWarningLabel
    }

/** Dialog title (3.12). Only the download case gets its own title. */
val AIUnavailableReason.homeAlertTitle: String
    get() = if (this == AIUnavailableReason.DOWNLOADING) "AI를 준비하고 있어요" else "AI 기능을 사용할 수 없어요"

/** Dialog body (3.12): cause sentence + the shared sentence. */
val AIUnavailableReason.homeAlertMessage: String
    get() {
        val cause = when (this) {
            AIUnavailableReason.UNSUPPORTED -> "이 기기는 Gemini Nano를 지원하지 않아요."
            AIUnavailableReason.TURNED_OFF -> "기기 내 AI(Gemini Nano)가 꺼져 있어요."
            AIUnavailableReason.DOWNLOADING -> "AI 모델을 내려받고 있어요. 준비되면 자동으로 켜져요."
            AIUnavailableReason.SWITCHED_OFF -> "설정에서 기기 내장 AI를 꺼 두었어요."
        }
        return "$cause\n일기 쓰기는 그대로 사용할 수 있어요."
    }

/** Which section set the screen shows (Part A 2, state matrix). */
enum class HomeLayout {
    /** No entries yet: "반가워요" + illustration + example questions. */
    FIRST_RUN,
    /** AI available, 1–2 entries: principle progress instead of bubbles. */
    EARLY,
    /** AI available, 3 or more entries. */
    FULL,
    /** No AI: today card + week strip + recent entries. */
    DIARY,
}

/** One bubble in "나의 원칙". */
data class HomePrinciple(
    val name: String,
    /** Number of entries the keyword appears in. */
    val count: Int,
    /** Recency color stage (0 = most recent … 4 = oldest). */
    val stage: Int,
    /** Up to 3 related entries, most influential first. */
    val related: List<Journal>,
)

/** One cell of the 이번 주 strip. */
data class HomeWeekDay(
    val date: LocalDate,
    val hasEntry: Boolean,
    val isToday: Boolean,
    val isFuture: Boolean,
)

/** Writes the AI texts on 오늘. */
interface HomeAIGenerator {
    suspend fun advice(sourceIds: List<Uuid>, isShort: Boolean, engine: AIEngine): AIText
    suspend fun writingPrompt(engine: AIEngine): String
    suspend fun weeklySummary(sourceIds: List<Uuid>, engine: AIEngine): AIText
}

/** Returns the design copy after a short delay. Replace with Gemini Nano or the API key provider. */
class StubHomeAIGenerator(private val delayMillis: Long = 1_200) : HomeAIGenerator {
    private val prompts = listOf(
        HomeSamples.WRITING_PROMPT,
        "오늘 가장 오래 머문 생각은 무엇이었나요?",
        "최근 누군가에게 고마웠던 순간이 있나요?",
    )

    override suspend fun advice(sourceIds: List<Uuid>, isShort: Boolean, engine: AIEngine): AIText {
        delay(delayMillis.milliseconds)
        return AIText(
            text = if (isShort) HomeSamples.SHORT_ADVICE else HomeSamples.ADVICE,
            engine = engine,
            generatedAt = Clock.System.now(),
            sourceJournalIds = sourceIds,
        )
    }

    override suspend fun writingPrompt(engine: AIEngine): String {
        delay((delayMillis / 2).milliseconds)
        return prompts.random()
    }

    override suspend fun weeklySummary(sourceIds: List<Uuid>, engine: AIEngine): AIText {
        delay(delayMillis.milliseconds)
        return AIText(
            text = HomeSamples.WEEKLY_SUMMARY,
            engine = engine,
            generatedAt = Clock.System.now(),
            sourceJournalIds = sourceIds,
        )
    }
}

/** Fixed copy from the design (also used by the previews). */
object HomeSamples {
    const val ADVICE = "요즘 일기에 ‘끝까지 듣기’가 자주 보여요. 오늘은 대화 하나를 골라, 상대의 말이 끝난 뒤 질문을 하나만 더 건네 보는 건 어때요?"
    const val SHORT_ADVICE = "두 일기 모두 걷기로 하루를 정리했네요. 내일도 십 분만 걸어 보는 건 어때요?"
    const val WRITING_PROMPT = "오늘 누군가의 말을 끝까지 들었던 순간이 있었나요?"
    const val WEEKLY_SUMMARY = "네 편의 일기 중 세 편이 ‘듣기’와 ‘걷기’로 하루를 정리했어요. 주 초반보다 문장이 차분해졌어요."
    const val WEEKLY_MOOD = "차분함이 늘었어요"

    /** 3.14, fixed, no ✦. */
    val exampleQuestions = listOf(
        "오늘 가장 오래 머문 생각은 무엇이었나요?",
        "최근 누군가에게 고마웠던 순간이 있나요?",
        "내일의 나에게 한마디 한다면?",
    )
}
