//
//  [NO AC] Spec: specs/journal/SCREEN_SPEC.md
//
//  JournalKeywordTests.swift
//  MPA_iosTests
//

import Testing
import Foundation
@testable import MPA_ios

private final class FakeKeywordGenerator: JournalKeywordGenerating, @unchecked Sendable {
    var result: [JournalKeyword] = []
    var error: Error?
    private(set) var calls: [(title: String, body: String)] = []

    func keywords(title: String, body: String) async throws -> [JournalKeyword] {
        calls.append((title, body))
        if let error { throw error }
        return result
    }
}

private final class FakeChatClient: AIChatClient, @unchecked Sendable {
    var reply = ""
    var error: AIChatError?

    func chat(_ messages: [AIChatMessage]) async throws -> String {
        if let error { throw error }
        return reply
    }
}

private final class Counter: @unchecked Sendable {
    var value = 0
}

@Suite("Journal Keyword Tests", .serialized)
@MainActor
struct JournalKeywordTests {

    private func isAnalyzed(_ state: AnalysisState) -> Bool {
        if case .analyzed = state { return true }
        return false
    }

    // MARK: - parseKeywords

    @Test("parseKeywords handles numbered, bulleted, and hashed lines")
    func parseKeywordsHandlesMixedLines() {
        let keywords = AIPrompts.parseKeywords("1. 경청\n- 솔직함\n#용기\n\n경청")
        #expect(keywords.map(\.name) == ["경청", "솔직함", "용기"])
        #expect(keywords.allSatisfy { $0.source == .ai })
        #expect(keywords.first?.influence == 1.0)
    }

    @Test("parseKeywords accepts comma separated input")
    func parseKeywordsAcceptsCommas() {
        #expect(AIPrompts.parseKeywords("\"경청\", 솔직함").map(\.name) == ["경청", "솔직함"])
    }

    @Test("parseKeywords keeps at most 5 keywords")
    func parseKeywordsKeepsAtMostFive() {
        let keywords = AIPrompts.parseKeywords("가가\n나나\n다다\n라라\n마마\n바바\n사사")
        #expect(keywords.map(\.name) == ["가가", "나나", "다다", "라라", "마마"])
    }

    // MARK: - Journal.replaceKeywords

    @Test("replaceKeywords replaces user-added and excluded keywords")
    func replaceKeywordsReplacesEverything() {
        let journal = Journal(keywords: [
            JournalKeyword(name: "직접", source: .user, influence: 1),
            JournalKeyword(name: "제외", source: .ai, influence: 0.5, isExcluded: true),
        ])
        journal.replaceKeywords([JournalKeyword(name: "경청", source: .ai, influence: 0.85)])

        #expect(journal.keywords.map(\.name) == ["경청"])
        #expect(isAnalyzed(journal.analysisState))
    }

    // MARK: - JournalViewModel.reloadKeywords

    @Test("reloadKeywords stores the extracted keywords")
    func reloadKeywordsSuccess() async {
        let fake = FakeKeywordGenerator()
        fake.result = [JournalKeyword(name: "경청", source: .ai, influence: 0.9)]
        let journal = Journal(title: "t", body: "b", keywords: [JournalKeyword(name: "기존", source: .user, influence: 1)])
        let viewModel = JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [journal]), keywordGenerator: fake))

        await viewModel.reloadKeywords(for: journal)

        #expect(journal.keywords.map(\.name) == ["경청"])
        #expect(isAnalyzed(journal.analysisState))
        #expect(fake.calls.first?.title == "t")
        #expect(fake.calls.first?.body == "b")
    }

    @Test("reloadKeywords failure keeps existing keywords")
    func reloadKeywordsFailure() async {
        let fake = FakeKeywordGenerator()
        fake.error = AIChatError.offline
        let journal = Journal(keywords: [JournalKeyword(name: "기존", source: .ai, influence: 1)])
        let viewModel = JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [journal]), keywordGenerator: fake))

        await viewModel.reloadKeywords(for: journal)

        #expect(journal.analysisState == .failed)
        #expect(journal.keywords.map(\.name) == ["기존"])
    }

    @Test("reloadKeywords failure keeps the reason while the app runs")
    func reloadKeywordsFailureKeepsReason() async {
        let fake = FakeKeywordGenerator()
        fake.error = AIChatError.quotaExceeded(referenceURL: nil, retryDelay: nil)
        let journal = Journal(keywords: [])
        let viewModel = JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [journal]), keywordGenerator: fake))

        await viewModel.reloadKeywords(for: journal)

        #expect(viewModel.keywordFailures[journal.id] == .quotaExceeded)
    }

    @Test("reloadKeywords success clears the reason")
    func reloadKeywordsSuccessClearsReason() async {
        let fake = FakeKeywordGenerator()
        fake.error = HomeAIError.generationFailed
        let journal = Journal(keywords: [])
        let viewModel = JournalViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [journal]), keywordGenerator: fake))

        await viewModel.reloadKeywords(for: journal)
        #expect(viewModel.keywordFailures[journal.id] == .failed)

        fake.error = nil
        fake.result = [JournalKeyword(name: "산책", source: .ai, influence: 1)]
        await viewModel.reloadKeywords(for: journal)
        #expect(viewModel.keywordFailures[journal.id] == nil)
    }

    // MARK: - RoutedJournalKeywordGenerator

    @Test("apiKey route parses chat reply into keywords")
    func apiKeyRouteParsesReply() async throws {
        let client = FakeChatClient()
        client.reply = "경청\n솔직함"
        let routing = AIRouting(route: { .apiKey(client, .geminiAPIKey) }, keyRejected: {})

        let keywords = try await RoutedJournalKeywordGenerator(routing: routing).keywords(title: "t", body: "b")

        #expect(keywords.map(\.name) == ["경청", "솔직함"])
    }

    @Test("device route uses device generator")
    func deviceRouteUsesDeviceGenerator() async throws {
        let fake = FakeKeywordGenerator()
        fake.result = [JournalKeyword(name: "기기", source: .ai, influence: 0.85)]
        let generator = RoutedJournalKeywordGenerator(routing: .device, device: fake)

        #expect(try await generator.keywords(title: "t", body: "b").map(\.name) == ["기기"])
    }

    @Test("invalidKey reports rejection and rethrows")
    func invalidKeyReportsRejection() async {
        let client = FakeChatClient()
        client.error = .invalidKey(body: "")
        let counter = Counter()
        let routing = AIRouting(route: { .apiKey(client, .geminiAPIKey) }, keyRejected: { counter.value += 1 })
        let generator = RoutedJournalKeywordGenerator(routing: routing)

        await #expect(throws: AIChatError.invalidKey(body: "")) {
            _ = try await generator.keywords(title: "t", body: "b")
        }
        #expect(counter.value == 1)
    }
}
