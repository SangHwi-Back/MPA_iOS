//
//  HomeViewModel.swift
//  MPA_ios
//

import Foundation
import Observation

@Observable
@MainActor
final class HomeViewModel {
    static let principleCount = 5
    static let principleThreshold = 3
    static let recentCount = 5
    static let relatedCount = 3
    static let maxAdviceSources = 3
    static let maxFailures = 3
    
    // MARK: Inputs
    
    /// Clock for the greeting, the date line, and "today". Fixed in previews.
    var now: Date
    /// Every stored journal. Read from the repository, so the screen follows adds and deletes on its own.
    var entries: [Journal] { repository.journals }
    var aiStatus: HomeAIStatus {
        // The first report only says which AI to use. Nothing was asked for yet, so the shown texts stay.
        didSet { if oldValue != aiStatus, oldValue != .unknown { resetAI() } }
    }
    var privacyLine: String? {
        switch aiStatus {
        case .unavailable, .unknown:
            return nil
        case .available(let engine), .keyError(let engine):
            return engine.isOnDevice
            ? "모든 분석은 이 기기 안에서 이루어져요"
            : "요약·키워드만 \(engine == .openAIAPIKey ? "OpenAI" : "Gemini")(내 키)로 전송돼요"
        }
    }
    
    // MARK: AI cards
    
    private(set) var advicePhase: HomeAIPhase
    /// Why the last AI call on 오늘 failed (3.12). A call result: never saved,
    /// cleared by a success or a connection change. The last result wins when calls overlap.
    private(set) var chatFailure: AIChatError?
    private(set) var promptPhase: HomeAIPhase
    private(set) var writingPrompt: String?
    private(set) var summaryPhase: HomeAIPhase
    /// True only while a freshly generated advice is revealed word by word.
    private(set) var revealsAdviceByWord = false
    var isSummaryExpanded = false
    var isAlertPresented = false
    
    /// Week strip paging (0 = this week, -1 = last week …). Swiping right goes back.
    var weekOffset = 0
    
    private var adviceFailures = 0
    private var summaryFailures = 0
    /// The last text of each card as stored. Read once at start, then kept in step with the store.
    @ObservationIgnored private var saved: [HomeAITextKind: AIText]
    @ObservationIgnored private let textStore: any HomeAITextStoring
    /// The entries the shown advice and summary were asked for. See `showSaved()`.
    @ObservationIgnored private var adviceSources: [UUID]?
    @ObservationIgnored private var summarySources: [UUID]?
    /// Counts the calls of each card, so a result that a newer call or a reset overtook is dropped.
    @ObservationIgnored private var adviceCall = 0
    @ObservationIgnored private var promptCall = 0
    @ObservationIgnored private var summaryCall = 0
    @ObservationIgnored private let repository: any JournalRepository
    private let generator: any HomeAIGenerating
    let calendar: Calendar
    
    init(
        repository: any JournalRepository,
        aiStatus: HomeAIStatus = .unknown,
        now: Date = .now,
        keywordGenerator: any HomeAIGenerating = StubHomeAIGenerator(),
        textStore: (any HomeAITextStoring)? = nil,
        advice: AIText? = nil,
        writingPrompt: String? = nil,
        weeklySummary: AIText? = nil,
        isSummaryExpanded: Bool = false,
        isAlertPresented: Bool = false,
        chatFailure: AIChatError? = nil,
        calendar: Calendar = .current
    ) {
        self.repository = repository
        let textStore = textStore ?? InMemoryHomeAITextStore()
        self.textStore = textStore
        self.saved = textStore.all()
        self.aiStatus = aiStatus
        self.now = now
        self.generator = keywordGenerator
        self.calendar = calendar
        self.advicePhase = advice.map(HomeAIPhase.loaded) ?? .idle
        self.writingPrompt = writingPrompt
        self.promptPhase = writingPrompt == nil ? .idle : .loaded(AIText(
            text: writingPrompt!, engine: aiStatus.engine ?? .appleIntelligence,
            generatedAt: now, sourceJournalIDs: [], feedback: nil
        ))
        self.summaryPhase = weeklySummary.map(HomeAIPhase.loaded) ?? .idle
        self.isSummaryExpanded = isSummaryExpanded
        self.isAlertPresented = isAlertPresented
        self.chatFailure = chatFailure
        // Texts given here were written for the entries given here.
        if advice != nil { adviceSources = adviceSourceIDs }
        if weeklySummary != nil { summarySources = thisWeekEntries.map(\.id) }
    }
    
    // MARK: - Derived state
    
    /// What the warning button shows (3.12): a failed call first, then a rejected key. Nil for none or no AI.
    var warningReason: AIChatError.Reason? { warningError?.reason }

    /// The error behind `warningReason`, with what the provider sent. The alert reads its details (3.12).
    var warningError: AIChatError? {
        if let chatFailure { return chatFailure }
        if case .keyError = aiStatus { return .invalidKey(body: "") }
        return nil
    }
    
    var showsWarning: Bool { warningReason != nil || aiStatus.showsUnavailableWarning }
    
    var isKeyError: Bool {
        if case .keyError = aiStatus { return true }
        return false
    }
    
    var today: Date { calendar.startOfDay(for: now) }
    
    var layout: HomeLayout {
        Self.layout(entryCount: entries.count, isAIAvailable: aiStatus.isAvailable)
    }
    
    var greeting: String {
        Self.greeting(hour: calendar.component(.hour, from: now), isFirstRun: entries.isEmpty)
    }
    
    var dateLine: String { Self.dateLine(now) }
    
    /// The latest entry written for today, if any.
    var todayEntry: Journal? {
        entries
            .filter { calendar.isDate($0.day, inSameDayAs: today) }
            .max { $0.createdAt < $1.createdAt }
    }
    
    /// Entries grouped by month. Each key is the first day of that month at 00:00.
    var entriesByMonth: [Date: [Journal]] {
        Dictionary(grouping: entries) { entry in
            calendar.dateInterval(of: .month, for: entry.day)?.start ?? calendar.startOfDay(for: entry.day)
        }
    }
    
    var weekDays: [HomeWeekDay] {
        Self.weekDays(containing: today, offset: weekOffset, entries: entries, calendar: calendar)
    }
    
    var recentEntries: [Journal] { Self.newestFirst(Array(entries.prefix(Self.recentCount))) }
    
    var thisWeekEntries: [Journal] {
        guard let week = calendar.dateInterval(of: .weekOfYear, for: today) else { return [] }
        return entries.filter { week.contains($0.day) }
    }
    
    /// 3.11: hidden with no entries this week or fewer than 3 entries overall.
    var showsWeeklySummary: Bool {
        aiStatus.isAvailable && entries.count >= Self.principleThreshold && !thisWeekEntries.isEmpty
    }
    
    /// "10월 26일–30일 · 일기 4개".
    var weeklyRangeLine: String {
        let days = thisWeekEntries.map(\.day)
        guard let first = days.min(), let last = days.max() else { return "" }
        return Self.rangeText(from: first, to: last, calendar: calendar) + " · 일기 \(thisWeekEntries.count)개"
    }
    
    /// Entries a text was based on, oldest first (3.4).
    func sources(of text: AIText) -> [Journal] {
        text.sourceJournalIDs
            .compactMap { id in entries.first { $0.id == id } }
            .sorted { $0.day < $1.day }
    }
    
    /// The entries the next advice is based on: newest 1–3, so 1–2 entries give that many chips.
    var adviceSourceIDs: [UUID] {
        Self.newestFirst(entries).prefix(Self.maxAdviceSources).map(\.id)
    }
    
    /// 3.3 / Part B 7: the local check runs on the entries the advice would read.
    var isSensitive: Bool {
        Self.newestFirst(entries).prefix(Self.maxAdviceSources)
            .contains { JournalSensitiveContent.isSensitive($0.title + " " + $0.body) }
    }
    
    // MARK: - Loading
    
    /// Shows the saved texts that still fit, then starts every AI card the current layout shows that has nothing yet.
    /// Call again whenever the entries change (the view runs it in `.task(id:)` keyed on the entry ids).
    func load() async {
        showSaved()
        guard aiStatus != .unknown, aiStatus.isAvailable, !entries.isEmpty else { return }
        async let advice: Void = loadAdviceIfNeeded()
        async let prompt: Void = loadPromptIfNeeded()
        async let summary: Void = loadSummaryIfNeeded()
        _ = await (advice, prompt, summary)
    }
    
    private func loadAdviceIfNeeded() async {
        guard advicePhase == .idle else { return }
        await generateAdvice()
    }
    
    private func loadPromptIfNeeded() async {
        guard todayEntry == nil, promptPhase == .idle else { return }
        await nextPrompt()
    }
    
    private func loadSummaryIfNeeded() async {
        guard showsWeeklySummary, summaryPhase == .idle else { return }
        await generateSummary()
    }
    
    func generateAdvice() async {
        // The help card and the key error card replace the advice, so nothing is asked for (3.3, Part B).
        guard !isSensitive, !isKeyError, let engine = aiStatus.engine else { return }
        advicePhase = .loading
        adviceSources = adviceSourceIDs
        adviceCall += 1
        let call = adviceCall
        do {
            let text = try await generator.advice(
                sourceIDs: adviceSourceIDs,
                isShort: entries.count < Self.principleThreshold,
                engine: engine
            )
            guard call == adviceCall else { return }
            adviceFailures = 0
            revealsAdviceByWord = true
            advicePhase = .loaded(text)
            chatFailure = nil
            remember(text, for: .advice)
        } catch {
            guard call == adviceCall else { return }
            if error is CancellationError { advicePhase = .idle; return }
            recordFailure(error)
            adviceFailures += 1
            advicePhase = adviceFailures >= Self.maxFailures ? .resting : .failed
        }
    }
    
    func setAIStatus(_ aiStatus: HomeAIStatus) {
        if self.aiStatus != aiStatus {
            resetAI()
        }
    }
    
    /// ↻: back to the loading state, then a new advice (3.5).
    func regenerateAdvice() async {
        await generateAdvice()
    }
    
    /// Fills the chosen thumb; tapping it again clears it (Part B 3).
    func toggleFeedback(_ feedback: AIFeedback) {
        guard case .loaded(var text) = advicePhase else { return }
        text.feedback = text.feedback == feedback ? nil : feedback
        revealsAdviceByWord = false
        advicePhase = .loaded(text)
        remember(text, for: .advice)
    }
    
    /// "다른 질문": only the question is regenerated (3.6).
    func nextPrompt() async {
        guard let engine = aiStatus.engine else { return }
        promptPhase = .loading
        promptCall += 1
        let call = promptCall
        do {
            let prompt = try await generator.writingPrompt(engine: engine)
            guard call == promptCall else { return }
            let text = AIText(text: prompt, engine: engine, generatedAt: .now, sourceJournalIDs: [], feedback: nil)
            writingPrompt = prompt
            promptPhase = .loaded(text)
            chatFailure = nil
            remember(text, for: .prompt)
        } catch {
            guard call == promptCall else { return }
            if error is CancellationError { promptPhase = writingPrompt == nil ? .idle : promptPhase; return }
            recordFailure(error)
            promptPhase = writingPrompt == nil ? .failed : promptPhase
        }
    }
    
    func generateSummary() async {
        guard !isKeyError, let engine = aiStatus.engine else { return }
        summaryPhase = .loading
        let sourceIDs = thisWeekEntries.map(\.id)
        summarySources = sourceIDs
        summaryCall += 1
        let call = summaryCall
        do {
            let text = try await generator.weeklySummary(sourceIDs: sourceIDs, engine: engine)
            guard call == summaryCall else { return }
            summaryFailures = 0
            summaryPhase = .loaded(text)
            chatFailure = nil
            remember(text, for: .summary)
        } catch {
            guard call == summaryCall else { return }
            if error is CancellationError { summaryPhase = .idle; return }
            recordFailure(error)
            summaryFailures += 1
            summaryPhase = summaryFailures >= Self.maxFailures ? .resting : .failed
        }
    }
    
    /// The device AI and unexpected errors count as a plain failure (3.12). A cancelled call says nothing.
    private func recordFailure(_ error: Error) {
        if error is CancellationError { return }
        chatFailure = error as? AIChatError ?? .failed(body: String(describing: error))
    }
    
    private func resetAI() {
        chatFailure = nil
        advicePhase = .idle
        promptPhase = .idle
        summaryPhase = .idle
        writingPrompt = nil
        adviceFailures = 0
        summaryFailures = 0
        // Calls still running belong to the old connection, so their results are dropped.
        adviceCall += 1
        promptCall += 1
        summaryCall += 1
    }
    
    /// Drops a shown text whose entries changed, and fills a card that has nothing with its saved text.
    private func showSaved() {
        guard !entries.isEmpty else { return }
        let summaryIDs = thisWeekEntries.map(\.id)
        
        if case .loaded = advicePhase, adviceSources != adviceSourceIDs { advicePhase = .idle }
        if advicePhase == .idle, let text = fitting(.advice) {
            revealsAdviceByWord = false
            advicePhase = .loaded(text)
            adviceSources = adviceSourceIDs
        }
        if promptPhase == .idle, let text = fitting(.prompt) {
            writingPrompt = text.text
            promptPhase = .loaded(text)
        }
        if case .loaded = summaryPhase, summarySources != summaryIDs { summaryPhase = .idle }
        if summaryPhase == .idle, let text = fitting(.summary) {
            summaryPhase = .loaded(text)
            summarySources = summaryIDs
        }
    }
    
    /// The saved text of a card when it can be shown again instead of asking: written by the AI in use,
    /// today for the advice and the question, and for the same entries for the advice and the summary.
    private func fitting(_ kind: HomeAITextKind) -> AIText? {
        guard let text = saved[kind] else { return nil }
        if let engine = aiStatus.engine, text.engine != engine { return nil }
        let isToday = calendar.isDate(text.generatedAt, inSameDayAs: now)
        let sources = Set(text.sourceJournalIDs)
        switch kind {
        case .advice: return isToday && sources == Set(adviceSourceIDs) ? text : nil
        case .prompt: return isToday ? text : nil
        case .summary: return !sources.isEmpty && sources == Set(thisWeekEntries.map(\.id)) ? text : nil
        }
    }
    
    /// Replaces the stored text of a card, so the next launch shows it without asking again.
    private func remember(_ text: AIText, for kind: HomeAITextKind) {
        saved[kind] = text
        textStore.save(text, for: kind)
    }
    
    // MARK: - Pure helpers
    
    static func layout(entryCount: Int, isAIAvailable: Bool) -> HomeLayout {
        if entryCount == 0 { return .firstRun }
        if !isAIAvailable { return .diary }
        return entryCount < principleThreshold ? .early : .full
    }
    
    /// 아침 5–11시 / 오후 12–17시 / 저녁 18–21시 / 밤. First run always says "반가워요".
    static func greeting(hour: Int, isFirstRun: Bool) -> String {
        if isFirstRun { return "반가워요" }
        switch hour {
        case 5..<12: return "좋은 아침이에요"
        case 12..<18: return "좋은 오후예요"
        case 18..<22: return "좋은 저녁이에요"
        default: return "편안한 밤이에요"
        }
    }
    
    /// "10월 30일 금요일" (follows the locale).
    static func dateLine(_ date: Date, locale: Locale = Locale(identifier: "ko_KR")) -> String {
        let formatter = DateFormatter()
        formatter.locale = locale
        formatter.setLocalizedDateFormatFromTemplate("MMMMdEEEE")
        return formatter.string(from: date)
    }
    
    /// "10월 20일" for source chips.
    static func chipDate(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ko_KR")
        formatter.dateFormat = "M월 d일"
        return formatter.string(from: date)
    }
    
    /// "오전 8:12".
    static func timeText(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ko_KR")
        formatter.dateFormat = "a h:mm"
        return formatter.string(from: date)
    }
    
    /// "10월 26일–30일", or "10월 30일–11월 1일" across months.
    static func rangeText(from start: Date, to end: Date, calendar: Calendar = .current) -> String {
        let startText = chipDate(start)
        if calendar.isDate(start, inSameDayAs: end) { return startText }
        let sameMonth = calendar.component(.month, from: start) == calendar.component(.month, from: end)
        let endText = sameMonth ? "\(calendar.component(.day, from: end))일" : chipDate(end)
        return "\(startText)–\(endText)"
    }
    
    static func newestFirst(_ entries: [Journal]) -> [Journal] {
        entries.sorted { $0.day == $1.day ? $0.createdAt > $1.createdAt : $0.day > $1.day }
    }
    
    /// Monday-first week containing `today`, shifted by `offset` weeks.
    static func weekDays(containing today: Date, offset: Int, entries: [Journal], calendar: Calendar = .current) -> [HomeWeekDay] {
        var mondayCalendar = calendar
        mondayCalendar.firstWeekday = 2
        guard
            let shifted = mondayCalendar.date(byAdding: .weekOfYear, value: offset, to: today),
            let week = mondayCalendar.dateInterval(of: .weekOfYear, for: shifted)
                else { return [] }
        let entryDays = Set(entries.map { calendar.startOfDay(for: $0.day) })
        return (0..<7).compactMap { index in
            guard let date = mondayCalendar.date(byAdding: .day, value: index, to: week.start) else { return nil }
            let day = calendar.startOfDay(for: date)
            return HomeWeekDay(
                date: day,
                hasEntry: entryDays.contains(day),
                isToday: calendar.isDate(day, inSameDayAs: today),
                isFuture: day > today
            )
        }
    }
}
