// [NO AC] Spec: specs/home/SCREEN_SPEC.md
@file:OptIn(ExperimentalTime::class)

package com.example.mpa_android.data.ai

import com.android.identity.util.UUID
import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIUnavailableReason
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalCommentGenerator
import com.example.mpa_android.model.JournalKeyword
import com.example.mpa_android.model.JournalKeywordGenerator
import com.example.mpa_android.model.KeywordSource
import com.example.mpa_android.model.engine
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

// ---- Routing ----

/** Where AI text comes from right now. */
sealed interface AIRoute {
    /** On-device AI. Not integrated yet, so the stub generators answer. */
    data object Device : AIRoute
    data class ApiKey(val client: AIChatClient, val engine: AIEngine) : AIRoute
}

fun interface AIRouteProvider {
    fun current(): AIRoute
}

/**
 * Reads the stored key on every request, so connecting, changing or disconnecting in Settings applies at once.
 * A key in keyError still routes to the provider, so a card that is opened again can find out the key works now.
 * While Gemini Nano is on and available, a saved key waits unused (settings 2).
 */
class KeyStoreAIRouteProvider @Inject constructor(
    private val keyStore: AIKeyStore,
    private val client: OkHttpClient,
    private val deviceState: AIDeviceStateProvider = AIDeviceStateProvider { AIUnavailableReason.UNSUPPORTED },
    private val onDevice: OnDeviceAIPreferences = InMemoryOnDeviceAIPreferences(),
) : AIRouteProvider {
    override fun current(): AIRoute {
        if (onDevice.isEnabled && deviceState.current() == null) return AIRoute.Device
        val stored = keyStore.load() ?: return AIRoute.Device
        val provider = stored.connection.provider
        return AIRoute.ApiKey(provider.chatClient(stored.key, client), provider.engine)
    }
}

/** The provider rejected the key (invalid, or over quota). Settings listens and switches to KeyError. */
@Singleton
class AIKeyRejections @Inject constructor() {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events: SharedFlow<Unit> = _events.asSharedFlow()

    fun report() {
        _events.tryEmit(Unit)
    }
}

/** What a prompt may contain about one entry. Photos and captions are never sent. */
data class AIJournalSource(
    val id: UUID,
    val day: LocalDate,
    val title: String,
    val body: String,
    val keywords: List<String>,
) {
    constructor(journal: Journal) : this(
        id = journal.id,
        day = journal.day,
        title = journal.title,
        body = journal.body,
        keywords = journal.visibleKeywords.map { it.name },
    )
}

/** Finds the entries a text is based on. */
fun interface AIJournalLookup {
    suspend fun sources(ids: List<UUID>): List<AIJournalSource>
}

private suspend fun AIRouteProvider.resolve(): AIRoute = withContext(Dispatchers.IO) { current() }

/** Runs the call and reports a rejected key before passing the error on. */
private suspend fun <T> AIKeyRejections.reporting(block: suspend () -> T): T = try {
    block()
} catch (e: AIChatException) {
    if (e.reason == AIChatException.Reason.INVALID_KEY || e.reason == AIChatException.Reason.QUOTA_EXCEEDED) report()
    throw e
}

// ---- Home ----

/** Sends API key engines to the provider and the rest to the device generator. */
class RoutedHomeAIGenerator(
    private val route: AIRouteProvider,
    private val rejections: AIKeyRejections,
    private val lookup: AIJournalLookup,
    private val device: HomeAIGenerator,
    private val now: () -> Instant = { Clock.System.now() },
) : HomeAIGenerator {

    override suspend fun advice(sourceIds: List<UUID>, isShort: Boolean, engine: AIEngine): AIText {
        val target = route.resolve() as? AIRoute.ApiKey ?: return device.advice(sourceIds, isShort, engine)
        val sources = lookup.sources(sourceIds)
        val text = rejections.reporting { target.client.chat(AIPrompts.advice(sources, isShort)) }
        return AIText(AIPrompts.clean(text), target.engine, now(), sources.map { it.id })
    }

    override suspend fun writingPrompt(engine: AIEngine): String {
        val target = route.resolve() as? AIRoute.ApiKey ?: return device.writingPrompt(engine)
        return AIPrompts.clean(rejections.reporting { target.client.chat(AIPrompts.writingPrompt()) })
    }

    override suspend fun weeklySummary(sourceIds: List<UUID>, engine: AIEngine): AIText {
        val target = route.resolve() as? AIRoute.ApiKey ?: return device.weeklySummary(sourceIds, engine)
        val sources = lookup.sources(sourceIds)
        val text = rejections.reporting { target.client.chat(AIPrompts.weeklySummary(sources)) }
        return AIText(AIPrompts.clean(text), target.engine, now(), sources.map { it.id })
    }
}

// ---- Journal ----

class RoutedJournalCommentGenerator(
    private val route: AIRouteProvider,
    private val rejections: AIKeyRejections,
    private val device: JournalCommentGenerator,
    private val now: () -> Instant = { Clock.System.now() },
) : JournalCommentGenerator {

    override suspend fun comment(journalId: UUID, title: String, body: String): AIText {
        val target = route.resolve() as? AIRoute.ApiKey ?: return device.comment(journalId, title, body)
        val text = rejections.reporting { target.client.chat(AIPrompts.comment(title, body)) }
        return AIText(AIPrompts.clean(text), target.engine, now(), listOf(journalId))
    }
}

class RoutedJournalKeywordGenerator(
    private val route: AIRouteProvider,
    private val rejections: AIKeyRejections,
    private val device: JournalKeywordGenerator,
) : JournalKeywordGenerator {

    override suspend fun keywords(title: String, body: String): List<JournalKeyword> {
        val target = route.resolve() as? AIRoute.ApiKey ?: return device.keywords(title, body)
        val text = rejections.reporting { target.client.chat(AIPrompts.keywords(title, body)) }
        return AIPrompts.parseKeywords(text)
    }
}

// ---- Prompts ----

/**
 * The device has no on-device model to shorten entries first, so part of each body is sent
 * (consent sheet: "조언에 꼭 필요할 때만 본문 일부를 보내요").
 */
object AIPrompts {
    const val SOURCE_BODY_LIMIT = 600
    const val COMMENT_BODY_LIMIT = 1_500

    private val TONE = """
        - 한국어 해요체로 써요. 다정하지만 담백하게 써요.
        - 진단, 평가, 훈계는 하지 않아요. 의학·심리 용어를 쓰지 않아요.
        - 일기에 실제로 적힌 내용만 근거로 삼고, 없는 사실을 지어내지 않아요.
        - 따옴표로 감싸거나 목록, 제목, 이모지, 마크다운을 쓰지 않아요. 본문만 출력해요.
    """.trimIndent()

    fun advice(sources: List<AIJournalSource>, isShort: Boolean): List<AIChatMessage> = listOf(
        AIChatMessage.system(
            """
            |당신은 일기 앱의 '오늘의 조언'을 쓰는 도우미예요. 사용자의 최근 일기를 읽고, 반복되는 주제를 짚은 뒤 오늘 해 볼 만한 작은 행동 하나를 제안해요.
            |$TONE
            |- ${if (isShort) "1~2문장, 80자 안팎" else "2~3문장, 120자 안팎"}으로 써요.
            |- 제안은 "~해 보는 건 어때요?"처럼 부드럽게 끝내요.
            |예시: 요즘 일기에 ‘끝까지 듣기’가 자주 보여요. 오늘은 대화 하나를 골라, 상대의 말이 끝난 뒤 질문을 하나만 더 건네 보는 건 어때요?
            """.trimMargin(),
        ),
        AIChatMessage.user("최근 일기예요.\n\n" + entries(sources)),
    )

    fun writingPrompt(): List<AIChatMessage> = listOf(
        AIChatMessage.system(
            """
            |당신은 일기 앱의 '오늘의 글감'을 쓰는 도우미예요. 오늘 일기를 쓰고 싶게 만드는 질문 하나를 만들어요.
            |$TONE
            |- 한 문장, 40자 이내, 물음표로 끝내요.
            |예시: 오늘 누군가의 말을 끝까지 들었던 순간이 있었나요?
            """.trimMargin(),
        ),
        AIChatMessage.user("오늘의 글감 질문 하나를 만들어 주세요."),
    )

    fun weeklySummary(sources: List<AIJournalSource>): List<AIChatMessage> = listOf(
        AIChatMessage.system(
            """
            |당신은 일기 앱의 '이번 주 요약'을 쓰는 도우미예요. 이번 주 일기들에 공통으로 보이는 흐름과 변화를 관찰해서 정리해요. 조언은 하지 않아요.
            |$TONE
            |- 2문장, 120자 안팎으로 써요.
            |예시: 네 편의 일기 중 세 편이 ‘듣기’와 ‘걷기’로 하루를 정리했어요. 주 초반보다 문장이 차분해졌어요.
            """.trimMargin(),
        ),
        AIChatMessage.user("이번 주 일기예요.\n\n" + entries(sources)),
    )

    const val MAX_KEYWORDS = 5

    fun keywords(title: String, body: String): List<AIChatMessage> = listOf(
        AIChatMessage.system(
            """
            |당신은 일기 앱에서 일기 한 편의 키워드를 뽑는 도우미예요. 글쓴이가 이 일기에서 실천하거나 고민한 가치·태도를 나타내는 낱말을 골라요.
            |- 1~${MAX_KEYWORDS}개, 중요한 것부터 한 줄에 하나씩 써요.
            |- 각 키워드는 2~4글자 한국어 명사로 써요.
            |- 일기에 실제로 적힌 내용만 근거로 삼아요.
            |- 번호, 기호, 설명 없이 키워드만 출력해요.
            |예시:
            |경청
            |솔직함
            """.trimMargin(),
        ),
        AIChatMessage.user("제목: ${title.ifEmpty { "(없음)" }}\n본문:\n${excerpt(body, COMMENT_BODY_LIMIT)}"),
    )

    private const val KEYWORD_JUNK = "#-*•·\"'“”‘’`.)"

    /** One keyword per line (commas also accepted). Drops numbering, bullets, "#" and quotes, and duplicates. */
    fun parseKeywords(text: String): List<JournalKeyword> = text
        .split('\n', ',')
        .map { piece -> piece.trim { it.isWhitespace() || it.isDigit() || it in KEYWORD_JUNK } }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(MAX_KEYWORDS)
        .mapIndexed { index, name -> JournalKeyword(name, KeywordSource.AI, influence = 1.0 - index * 0.15) }

    fun comment(title: String, body: String): List<AIChatMessage> = listOf(
        AIChatMessage.system(
            """
            |당신은 일기 앱의 'AI 한마디'를 쓰는 도우미예요. 일기 한 편을 읽고, 글쓴이가 한 선택이나 마음을 한 문장으로 알아봐 주고, 다음에 해 볼 작은 행동을 한 문장으로 제안해요.
            |$TONE
            |- 2문장, 100자 안팎으로 써요.
            |예시: 듣는 쪽을 택하자 문제의 진짜 모양이 보였네요. 다음 회의에는 첫 질문 하나를 미리 적어 가 보는 건 어때요?
            """.trimMargin(),
        ),
        AIChatMessage.user("제목: ${title.ifEmpty { "(없음)" }}\n본문:\n${excerpt(body, COMMENT_BODY_LIMIT)}"),
    )

    /** Oldest first, so the model reads them in the order they were written. */
    fun entries(sources: List<AIJournalSource>): String = sources.sortedBy { it.day }.joinToString("\n\n") { source ->
        buildList {
            add("[${dayText(source.day)}] ${source.title.ifEmpty { "(제목 없음)" }}")
            if (source.keywords.isNotEmpty()) add("키워드: ${source.keywords.joinToString(", ")}")
            add(excerpt(source.body, SOURCE_BODY_LIMIT))
        }.joinToString("\n")
    }

    fun excerpt(text: String, limit: Int): String {
        val trimmed = text.trim()
        return if (trimmed.length > limit) trimmed.take(limit) + "…" else trimmed
    }

    /** Drops surrounding whitespace and quotes the model sometimes adds. */
    fun clean(text: String): String {
        var result = text.trim()
        val quotes = listOf('"' to '"', '“' to '”', '‘' to '’', '\'' to '\'')
        for ((open, close) in quotes) {
            if (result.length >= 2 && result.first() == open && result.last() == close) {
                result = result.substring(1, result.length - 1).trim()
            }
        }
        return result
    }

    private fun dayText(day: LocalDate): String =
        "${day.monthValue}월 ${day.dayOfMonth}일 ${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)}"
}
