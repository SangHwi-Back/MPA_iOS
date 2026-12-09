//
//  HomeAIUseCase.swift
//  MPA_ios
//

import Foundation

/// The rules of the AI cards on 오늘: which entries a text is based on, when a saved text can be shown again,
/// and asking the AI.
///
/// A new text is not saved here: the caller saves it with `save(_:for:)` once it shows it, so a result
/// that a newer call overtook does not replace the stored text.
///
/// The view model keeps only the screen state (phases, failures, overtaken calls) and talks to the AI through this.
@MainActor
final class HomeAIUseCase {
    static let maxAdviceSources = 3
    /// Fewer entries than this get the short advice.
    static let shortAdviceThreshold = 3

    private let generator: any HomeAIGenerating
    private let textStore: any HomeAITextStoring
    /// The last text of each card as stored. Read once at start, then kept in step with the store.
    private var saved: [HomeAITextKind: AIText]
    let calendar: Calendar

    init(
        generator: any HomeAIGenerating = StubHomeAIGenerator(),
        textStore: (any HomeAITextStoring)? = nil,
        calendar: Calendar = .current
    ) {
        self.generator = generator
        let textStore = textStore ?? InMemoryHomeAITextStore()
        self.textStore = textStore
        self.saved = textStore.all()
        self.calendar = calendar
    }

    // MARK: - Sources

    /// The entries the next advice is based on: newest 1–3, so 1–2 entries give that many chips.
    static func adviceSources(_ entries: [Journal]) -> [Journal] {
        Array(newestFirst(entries).prefix(maxAdviceSources))
    }

    static func adviceSourceIDs(_ entries: [Journal]) -> [UUID] {
        adviceSources(entries).map(\.id)
    }

    /// 3.3 / Part B 7: the local check runs on the entries the advice would read.
    static func isSensitive(_ entries: [Journal]) -> Bool {
        adviceSources(entries).contains { JournalSensitiveContent.isSensitive($0.title + " " + $0.body) }
    }

    static func newestFirst(_ entries: [Journal]) -> [Journal] {
        entries.sorted { $0.day == $1.day ? $0.createdAt > $1.createdAt : $0.day > $1.day }
    }

    // MARK: - Saved texts

    /// The saved text of a card when it can be shown again instead of asking: written by `engine`,
    /// today for the advice and the question, and for `sourceIDs` for the advice and the summary.
    func savedText(_ kind: HomeAITextKind, sourceIDs: [UUID], engine: AIEngine?, now: Date) -> AIText? {
        guard let text = saved[kind] else { return nil }
        if let engine, text.engine != engine { return nil }
        let isToday = calendar.isDate(text.generatedAt, inSameDayAs: now)
        let sources = Set(text.sourceJournalIDs)
        switch kind {
        case .advice: return isToday && sources == Set(sourceIDs) ? text : nil
        case .prompt: return isToday ? text : nil
        case .summary: return !sources.isEmpty && sources == Set(sourceIDs) ? text : nil
        }
    }

    /// Replaces the stored text of a card, so the next launch shows it without asking again.
    func save(_ text: AIText, for kind: HomeAITextKind) {
        saved[kind] = text
        textStore.save(text, for: kind)
    }

    // MARK: - Asking

    /// A new advice on the newest entries of `entries`.
    func advice(entries: [Journal], engine: AIEngine) async throws -> AIText {
        try await generator.advice(
            sourceIDs: Self.adviceSourceIDs(entries),
            isShort: entries.count < Self.shortAdviceThreshold,
            engine: engine
        )
    }

    /// A new question for today. Based on no entry.
    func writingPrompt(engine: AIEngine) async throws -> AIText {
        let prompt = try await generator.writingPrompt(engine: engine)
        return AIText(text: prompt, engine: engine, generatedAt: .now, sourceJournalIDs: [], feedback: nil)
    }

    /// A new summary of the given entries of this week.
    func weeklySummary(sourceIDs: [UUID], engine: AIEngine) async throws -> AIText {
        try await generator.weeklySummary(sourceIDs: sourceIDs, engine: engine)
    }
}
