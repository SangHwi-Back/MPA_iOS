// [NO AC] Spec: specs/home/SCREEN_SPEC.md

package com.example.mpa_android.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.uuid.Uuid
import com.example.mpa_android.data.HomeAITextKind
import com.example.mpa_android.data.HomeAITextStore
import com.example.mpa_android.data.InMemoryHomeAITextStore
import com.example.mpa_android.data.InMemoryPrincipleStorage
import com.example.mpa_android.data.JournalRepository
import com.example.mpa_android.data.PrincipleStore
import com.example.mpa_android.data.ai.AIChatException
import com.example.mpa_android.model.AIFeedback
import com.example.mpa_android.model.AIText
import com.example.mpa_android.model.HomeAIGenerator
import com.example.mpa_android.model.HomeAIPhase
import com.example.mpa_android.model.HomeAIStatus
import com.example.mpa_android.model.HomeLayout
import com.example.mpa_android.model.HomePrinciple
import com.example.mpa_android.model.HomeWeekDay
import com.example.mpa_android.model.Journal
import com.example.mpa_android.model.JournalSensitiveContent
import com.example.mpa_android.model.PrinciplePreferences
import com.example.mpa_android.model.principleList
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Everything 오늘 shows. Derived values are computed here so the screen and the previews share them. */
data class HomeUiState(
    val entries: List<Journal> = emptyList(),
    /** Pins, hidden principles and renames from the 원칙 tab (spec principle 2). */
    val principlePreferences: PrinciplePreferences = PrinciplePreferences(),
    /** Unknown until the screen passes the connection from settings, so nothing is asked for before that. */
    val aiStatus: HomeAIStatus = HomeAIStatus.Unknown,
    /** Why the last AI call on 오늘 failed (3.12). A call result: never saved, cleared by a success or a connection change. */
    val chatFailure: AIChatException? = null,
    val now: LocalDateTime = LocalDateTime.now(),
    val advicePhase: HomeAIPhase = HomeAIPhase.Idle,
    val promptPhase: HomeAIPhase = HomeAIPhase.Idle,
    val summaryPhase: HomeAIPhase = HomeAIPhase.Idle,
    /** True only while a freshly generated advice is revealed word by word. */
    val revealsAdviceByWord: Boolean = false,
    val isSummaryExpanded: Boolean = false,
    val isAlertPresented: Boolean = false,
    /** Week strip paging (0 = this week, -1 = last week …). */
    val weekOffset: Int = 0,
) {
    val today: LocalDate get() = now.toLocalDate()

    val layout: HomeLayout get() = HomeViewModel.layout(entries.size, aiStatus.isAvailable)

    val greeting: String get() = HomeViewModel.greeting(now.hour, isFirstRun = entries.isEmpty())

    val dateLine: String get() = HomeViewModel.dateLine(today)

    /** The latest entry written for today, if any. */
    val todayEntry: Journal? get() = entries.filter { it.day == today }.maxByOrNull { it.createdAt }

    val principles: List<HomePrinciple> get() = HomeViewModel.principles(entries, principlePreferences)

    val weekDays: List<HomeWeekDay> get() = HomeViewModel.weekDays(today, weekOffset, entries)

    val recentEntries: List<Journal> get() = HomeViewModel.newestFirst(entries).take(HomeViewModel.RECENT_COUNT)

    val thisWeekEntries: List<Journal>
        get() {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return entries.filter { !it.day.isBefore(monday) && !it.day.isAfter(monday.plusDays(6)) }
        }

    /** 3.11: hidden with no entries this week or fewer than 3 entries overall. */
    val showsWeeklySummary: Boolean
        get() = aiStatus.isAvailable && entries.size >= HomeViewModel.PRINCIPLE_THRESHOLD && thisWeekEntries.isNotEmpty()

    /** "10월 26일–30일 · 일기 4개". */
    val weeklyRangeLine: String
        get() {
            val days = thisWeekEntries.map { it.day }
            val first = days.minOrNull() ?: return ""
            val last = days.max()
            return HomeViewModel.rangeText(first, last) + " · 일기 ${thisWeekEntries.size}개"
        }

    /** The entries the next advice is based on: newest 1–3, so 1–2 entries give that many chips. */
    val adviceSourceIds: List<Uuid>
        get() = HomeViewModel.newestFirst(entries).take(HomeViewModel.MAX_ADVICE_SOURCES).map { it.id }

    /** 3.3 / Part B 7: the local check runs on the entries the advice would read. */
    val isSensitive: Boolean
        get() = HomeViewModel.newestFirst(entries).take(HomeViewModel.MAX_ADVICE_SOURCES)
            .any { JournalSensitiveContent.isSensitive(it.title + " " + it.body) }

    /** What the warning button shows (3.12): a failed call first, then a rejected key. Null for none or no AI. */
    val aiException: AIChatException?
        get() = chatFailure ?:
            if (aiStatus is HomeAIStatus.KeyError) AIChatException.InvalidKey("${aiStatus.engine} key not available") else null

    val showsWarning: Boolean get() = aiException != null || aiStatus.showsUnavailableWarning

    /** Entries a text was based on, oldest first (3.4). */
    fun sources(text: AIText?): List<Journal> =
        text?.sourceJournalIds.orEmpty()
            .mapNotNull { id -> entries.firstOrNull { it.id == id } }
            .sortedBy { it.day }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    repository: JournalRepository,
    private val generator: HomeAIGenerator,
    principleStore: PrincipleStore = PrincipleStore(InMemoryPrincipleStorage()),
    private val textStore: HomeAITextStore = InMemoryHomeAITextStore(),
) : ViewModel() {

    private val local = MutableStateFlow(HomeUiState())
    private var adviceFailures = 0
    private var summaryFailures = 0

    /** The last text of each card as stored. Read once at start, then kept in step with the store. */
    private var saved: Map<HomeAITextKind, AIText> = emptyMap()
    private var isRestored = false

    /** One call per card: a new call for a card cancels the one still running. */
    private var adviceJob: Job? = null
    private var promptJob: Job? = null
    private var summaryJob: Job? = null

    /** The entries the shown advice and summary were asked for. */
    private var adviceSources: List<Uuid>? = null
    private var summarySources: List<Uuid>? = null

    val uiState: StateFlow<HomeUiState> = combine(repository.journals, principleStore.preferences, local) { journals, preferences, state ->
        state.copy(entries = journals, principlePreferences = preferences)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    init {
        viewModelScope.launch {
            saved = runCatching { textStore.all() }.getOrDefault(emptyMap())
            isRestored = true
            // New entries change the sources and the progress state, so the cards they change are written again.
            // Read from uiState, so load() already sees the entries it is told about.
            uiState.map { state -> state.entries.map { it.id } }.distinctUntilChanged().collect {
                local.update { it.copy(now = LocalDateTime.now()) }
                load()
            }
        }
    }

    /** A connection change clears a failed call (3.12). An invalid key comes back here as KeyError. */
    fun setAIStatus(status: HomeAIStatus) {
        val previous = local.value.aiStatus
        if (previous == status) return
        if (previous == HomeAIStatus.Unknown) {
            // The first report only says which AI to use. Nothing was asked for yet, so the shown texts stay.
            local.update { it.copy(aiStatus = status) }
        } else {
            adviceJob?.cancel()
            promptJob?.cancel()
            summaryJob?.cancel()
            adviceFailures = 0
            summaryFailures = 0
            local.update {
                it.copy(
                    aiStatus = status,
                    chatFailure = null,
                    advicePhase = HomeAIPhase.Idle,
                    promptPhase = HomeAIPhase.Idle,
                    summaryPhase = HomeAIPhase.Idle,
                )
            }
        }
        load()
    }

    /**
     * The phases right after an update. uiState catches up with local only on the next dispatch,
     * so reading it right after setAIStatus saw the old phase and skipped the reload.
     */
    private val current: HomeUiState get() = local.value.copy(entries = uiState.value.entries)

    /** Shows the saved texts that still fit, then starts every AI card the current layout shows that has nothing yet. */
    fun load() {
        if (!isRestored) return
        showSaved()
        val state = current
        if (state.aiStatus == HomeAIStatus.Unknown || !state.aiStatus.isAvailable || state.entries.isEmpty()) return
        if (state.advicePhase == HomeAIPhase.Idle) generateAdvice()
        if (state.todayEntry == null && state.promptPhase == HomeAIPhase.Idle) nextPrompt()
        if (state.showsWeeklySummary && state.summaryPhase == HomeAIPhase.Idle) generateSummary()
    }

    /** Drops a shown text whose entries changed, and fills a card that has nothing with its saved text. */
    private fun showSaved() {
        val state = current
        if (state.entries.isEmpty()) return
        val summaryIds = state.thisWeekEntries.map { it.id }

        var advice = state.advicePhase
        if (advice is HomeAIPhase.Loaded && adviceSources != state.adviceSourceIds) advice = HomeAIPhase.Idle
        if (advice == HomeAIPhase.Idle) {
            fitting(HomeAITextKind.ADVICE, state)?.let {
                advice = HomeAIPhase.Loaded(it)
                adviceSources = state.adviceSourceIds
            }
        }

        var prompt = state.promptPhase
        if (prompt == HomeAIPhase.Idle) fitting(HomeAITextKind.PROMPT, state)?.let { prompt = HomeAIPhase.Loaded(it) }

        var summary = state.summaryPhase
        if (summary is HomeAIPhase.Loaded && summarySources != summaryIds) summary = HomeAIPhase.Idle
        if (summary == HomeAIPhase.Idle) {
            fitting(HomeAITextKind.SUMMARY, state)?.let {
                summary = HomeAIPhase.Loaded(it)
                summarySources = summaryIds
            }
        }

        local.update { it.copy(advicePhase = advice, promptPhase = prompt, summaryPhase = summary) }
    }

    /**
     * The saved text of a card when it can be shown again instead of asking: written by the AI in use,
     * today for the advice and the question, and for the same entries for the advice and the summary.
     */
    private fun fitting(kind: HomeAITextKind, state: HomeUiState): AIText? {
        val text = saved[kind] ?: return null
        val engine = state.aiStatus.engine
        if (engine != null && text.engine != engine) return null
        val isToday = text.generatedAt.toJavaInstant().atZone(ZoneId.systemDefault()).toLocalDate() == state.today
        val sources = text.sourceJournalIds.toSet()
        val fits = when (kind) {
            HomeAITextKind.ADVICE -> isToday && sources == state.adviceSourceIds.toSet()
            HomeAITextKind.PROMPT -> isToday
            HomeAITextKind.SUMMARY -> sources.isNotEmpty() && sources == state.thisWeekEntries.map { it.id }.toSet()
        }
        return text.takeIf { fits }
    }

    /** Replaces the stored text of a card, so the next launch shows it without asking again. */
    private fun remember(kind: HomeAITextKind, text: AIText) {
        saved = saved + (kind to text)
        viewModelScope.launch { runCatching { textStore.save(kind, text) } }
    }

    fun generateAdvice() {
        val state = current
        // The help card and the key error card replace the advice, so nothing is asked for (3.3, Part B).
        if (state.isSensitive || state.aiStatus is HomeAIStatus.KeyError) return
        val engine = state.aiStatus.engine ?: return
        local.update { it.copy(advicePhase = HomeAIPhase.Loading, revealsAdviceByWord = false) }
        adviceSources = state.adviceSourceIds
        adviceJob?.cancel()
        adviceJob = viewModelScope.launch {
            runCatching {
                generator.advice(state.adviceSourceIds, isShort = state.entries.size < PRINCIPLE_THRESHOLD, engine = engine)
            }.onSuccess { text ->
                adviceFailures = 0
                remember(HomeAITextKind.ADVICE, text)
                local.update {
                    it.copy(advicePhase = HomeAIPhase.Loaded(text), revealsAdviceByWord = true, chatFailure = null)
                }
            }.onFailure { error ->
                if (error is CancellationException) return@onFailure
                adviceFailures += 1
                local.update {
                    it.copy(
                        advicePhase = if (adviceFailures >= MAX_FAILURES) HomeAIPhase.Resting else HomeAIPhase.Failed,
                        chatFailure = failureReason(error),
                    )
                }
            }
        }
    }

    /** ↻: back to the loading state, then a new advice (3.5). */
    fun regenerateAdvice() = generateAdvice()

    /** Fills the chosen thumb; tapping it again clears it (Part B 3). */
    fun toggleFeedback(feedback: AIFeedback) {
        val text = local.value.advicePhase.text ?: return
        val next = text.copy(feedback = if (text.feedback == feedback) null else feedback)
        local.update { it.copy(advicePhase = HomeAIPhase.Loaded(next), revealsAdviceByWord = false) }
        remember(HomeAITextKind.ADVICE, next)
    }

    /** "다른 질문": only the question is regenerated (3.6). */
    fun nextPrompt() {
        val engine = current.aiStatus.engine ?: return
        val previous = local.value.promptPhase
        local.update { it.copy(promptPhase = HomeAIPhase.Loading) }
        promptJob?.cancel()
        promptJob = viewModelScope.launch {
            runCatching { generator.writingPrompt(engine) }
                .onSuccess { prompt ->
                    val text = AIText(text = prompt, engine = engine, generatedAt = Clock.System.now())
                    remember(HomeAITextKind.PROMPT, text)
                    local.update { it.copy(promptPhase = HomeAIPhase.Loaded(text), chatFailure = null) }
                }
                .onFailure { error ->
                    if (error is CancellationException) return@onFailure
                    local.update {
                        it.copy(
                            promptPhase = if (previous is HomeAIPhase.Loaded) previous else HomeAIPhase.Failed,
                            chatFailure = failureReason(error),
                        )
                    }
                }
        }
    }

    fun generateSummary() {
        val state = current
        if (state.aiStatus is HomeAIStatus.KeyError) return
        val engine = state.aiStatus.engine ?: return
        local.update { it.copy(summaryPhase = HomeAIPhase.Loading) }
        val sourceIds = state.thisWeekEntries.map { it.id }
        summarySources = sourceIds
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            runCatching { generator.weeklySummary(sourceIds, engine) }
                .onSuccess { text ->
                    summaryFailures = 0
                    remember(HomeAITextKind.SUMMARY, text)
                    local.update { it.copy(summaryPhase = HomeAIPhase.Loaded(text), chatFailure = null) }
                }
                .onFailure { error ->
                    if (error is CancellationException) return@onFailure
                    summaryFailures += 1
                    local.update {
                        it.copy(
                            summaryPhase = if (summaryFailures >= MAX_FAILURES) HomeAIPhase.Resting else HomeAIPhase.Failed,
                            chatFailure = failureReason(error),
                        )
                    }
                }
        }
    }

    /** Device AI and unexpected errors count as a plain failure (3.12). The last result wins when calls overlap. */
    private fun failureReason(error: Throwable) = (error as? AIChatException) ?: AIChatException.Failed(error.toString())

    fun toggleSummary() = local.update { it.copy(isSummaryExpanded = !it.isSummaryExpanded) }

    fun setAlertPresented(isPresented: Boolean) = local.update { it.copy(isAlertPresented = isPresented) }

    /** Swiping right goes back a week; the strip never moves past this week. */
    fun changeWeek(delta: Int) = local.update { it.copy(weekOffset = min(0, it.weekOffset + delta)) }

    companion object {
        const val PRINCIPLE_THRESHOLD = 3
        const val RECENT_COUNT = 5
        const val RELATED_COUNT = 3
        const val MAX_ADVICE_SOURCES = 3
        const val MAX_FAILURES = 3

        private val KOREAN = Locale.KOREAN

        fun layout(entryCount: Int, isAIAvailable: Boolean): HomeLayout = when {
            entryCount == 0 -> HomeLayout.FIRST_RUN
            !isAIAvailable -> HomeLayout.DIARY
            entryCount < PRINCIPLE_THRESHOLD -> HomeLayout.EARLY
            else -> HomeLayout.FULL
        }

        /** 아침 5–11시 / 오후 12–17시 / 저녁 18–21시 / 밤. First run always says "반가워요". */
        fun greeting(hour: Int, isFirstRun: Boolean): String = when {
            isFirstRun -> "반가워요"
            hour in 5..11 -> "좋은 아침이에요"
            hour in 12..17 -> "좋은 오후예요"
            hour in 18..21 -> "좋은 저녁이에요"
            else -> "편안한 밤이에요"
        }

        /** "10월 30일 금요일" (follows the locale). */
        fun dateLine(date: LocalDate, locale: Locale = KOREAN): String =
            if (locale.language == KOREAN.language) {
                date.format(DateTimeFormatter.ofPattern("M월 d일 EEEE", locale))
            } else {
                date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))
            }

        /** "10월 20일" for source chips. */
        fun chipDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("M월 d일", KOREAN))

        /** "오전 8:12". */
        fun timeText(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
            instant.toJavaInstant().atZone(zone).format(DateTimeFormatter.ofPattern("a h:mm", KOREAN))

        /** "10월 26일–30일", or "10월 30일–11월 1일" across months. */
        fun rangeText(start: LocalDate, end: LocalDate): String {
            if (start == end) return chipDate(start)
            val endText = if (start.month == end.month) "${end.dayOfMonth}일" else chipDate(end)
            return "${chipDate(start)}–$endText"
        }

        fun newestFirst(entries: List<Journal>): List<Journal> =
            entries.sortedWith(compareByDescending<Journal> { it.day }.thenByDescending { it.createdAt })

        /** Home bubbles: the same list as the 원칙 tab, so pins, hidden principles and renames apply here too. */
        fun principles(entries: List<Journal>, preferences: PrinciplePreferences = PrinciplePreferences()): List<HomePrinciple> =
            entries.principleList(preferences).map { principle ->
                val matching = entries.mapNotNull { entry ->
                    entry.visibleKeywords.firstOrNull { it.name == principle.name }?.let { entry to it.influence }
                }
                HomePrinciple(
                    name = principle.displayName,
                    count = principle.count,
                    stage = principle.stage,
                    related = matching
                        .sortedWith(compareByDescending<Pair<Journal, Double>> { it.second }.thenByDescending { it.first.day })
                        .take(RELATED_COUNT)
                        .map { it.first },
                )
            }

        /** Monday-first week containing [today], shifted by [offset] weeks. */
        fun weekDays(today: LocalDate, offset: Int, entries: List<Journal>): List<HomeWeekDay> {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
            val entryDays = entries.map { it.day }.toSet()
            return (0L until 7L).map { index ->
                val day = monday.plusDays(index)
                HomeWeekDay(date = day, hasEntry = day in entryDays, isToday = day == today, isFuture = day.isAfter(today))
            }
        }

        /** Bubble diameter in dp: area ∝ count, minimum 64 (3.8). */
        fun bubbleDiameter(count: Int, maxCount: Int, maxDiameter: Float = 124f, minDiameter: Float = 64f): Float {
            val ratio = kotlin.math.sqrt(count.toDouble() / max(maxCount, 1)).toFloat()
            return max(minDiameter, maxDiameter * ratio)
        }
    }
}
