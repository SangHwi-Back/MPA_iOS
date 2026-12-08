//
//
//  [NO AC] Spec: specs/home/SCREEN_SPEC.md
//
//  APIKeyAIGeneratorsTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private final class FakeChatClient: AIChatClient, @unchecked Sendable {
    var reply = "답"
    var error: AIChatError?
    private(set) var received: [[AIChatMessage]] = []

    func chat(_ messages: [AIChatMessage]) async throws -> String {
        received.append(messages)
        if let error { throw error }
        return reply
    }
}

private final class Counter: @unchecked Sendable {
    var value = 0
}

private struct FakeCommentGenerator: JournalCommentGenerating {
    let text: AIText
    func comment(journalID: UUID, title: String, body: String) async throws -> AIText { text }
}

@MainActor
final class APIKeyAIGeneratorsTests: XCTestCase {
    private let fixedNow = Date(timeIntervalSince1970: 1_000)
    private let a = AIJournalSource(
        id: UUID(), day: Date(timeIntervalSince1970: 100), title: "산책", body: "공원을 걸었다", keywords: ["걷기"]
    )
    private let b = AIJournalSource(
        id: UUID(), day: Date(timeIntervalSince1970: 200), title: "", body: "회의에서 끝까지 들었다", keywords: ["경청"]
    )
    private var client: FakeChatClient!

    override func setUp() {
        client = FakeChatClient()
    }

    private func routing(_ route: AIRoute, rejected: Counter = Counter()) -> AIRouting {
        AIRouting(route: { route }, keyRejected: { rejected.value += 1 })
    }

    private func home(
        _ route: AIRoute,
        rejected: Counter = Counter(),
        sources: [AIJournalSource]? = nil
    ) -> RoutedHomeAIGenerator {
        let sources = sources ?? [b, a]
        let fixedNow = self.fixedNow
        return RoutedHomeAIGenerator(
            routing: routing(route, rejected: rejected),
            lookup: { _ in sources },
            device: StubHomeAIGenerator(delay: .zero),
            now: { fixedNow }
        )
    }

    private func assertThrows(_ expected: AIChatError.Reason, _ body: () async throws -> Void) async {
        do {
            try await body()
            XCTFail("Expected \(expected)")
        } catch {
            XCTAssertEqual((error as? AIChatError)?.reason, expected)
        }
    }

    // MARK: - Home

    func testDeviceRouteUsesDeviceGenerator() async throws {
        let text = try await home(.device).advice(sourceIDs: [a.id], isShort: false, engine: .appleIntelligence)

        XCTAssertEqual(text.text, HomeSamples.advice)
        XCTAssertEqual(text.engine, .appleIntelligence)
        XCTAssertTrue(client.received.isEmpty)
    }

    func testSavedKeyIsNotCalledForOnDeviceEngine() async throws {
        let text = try await home(.apiKey(client, .geminiAPIKey))
            .advice(sourceIDs: [a.id], isShort: false, engine: .appleIntelligence)

        XCTAssertEqual(text.engine, .appleIntelligence)
        XCTAssertTrue(client.received.isEmpty)
    }

    func testAdviceUsesKeyEngineAndSources() async throws {
        client.reply = "  “오늘은 걸어 보는 건 어때요?”  "
        let text = try await home(.apiKey(client, .geminiAPIKey))
            .advice(sourceIDs: [b.id, a.id], isShort: false, engine: .geminiAPIKey)

        XCTAssertEqual(text.text, "오늘은 걸어 보는 건 어때요?")
        XCTAssertEqual(text.engine, .geminiAPIKey)
        XCTAssertEqual(text.generatedAt, fixedNow)
        XCTAssertEqual(text.sourceJournalIDs, [b.id, a.id])

        let messages = try XCTUnwrap(client.received.first)
        XCTAssertEqual(messages.first?.role, .system)
        let user = try XCTUnwrap(messages.last?.content)
        XCTAssertTrue(user.contains("산책"))
        XCTAssertTrue(user.contains("(제목 없음)"))
        XCTAssertTrue(user.contains("키워드: 경청"))
        let walk = try XCTUnwrap(user.range(of: "산책"))
        let meeting = try XCTUnwrap(user.range(of: "회의"))
        XCTAssertLessThan(walk.lowerBound, meeting.lowerBound, "Entries go oldest first")
    }

    func testLongBodyIsCut() async throws {
        let long = AIJournalSource(
            id: UUID(), day: .now, title: "긴 일기", body: String(repeating: "가", count: 700), keywords: []
        )
        _ = try await home(.apiKey(client, .geminiAPIKey), sources: [long])
            .advice(sourceIDs: [long.id], isShort: true, engine: .geminiAPIKey)

        let user = try XCTUnwrap(client.received.first?.last?.content)
        XCTAssertFalse(user.contains(String(repeating: "가", count: AIPrompts.sourceBodyLimit + 1)))
        XCTAssertTrue(user.contains("…"))
    }

    func testWritingPromptSendsNoJournal() async throws {
        let lookups = Counter()
        client.reply = "오늘 가장 오래 머문 생각은 무엇이었나요?\n"
        let generator = RoutedHomeAIGenerator(
            routing: routing(.apiKey(client, .openAIAPIKey)),
            lookup: { _ in lookups.value += 1; return [] },
            device: StubHomeAIGenerator()
        )
        let prompt = try await generator.writingPrompt(engine: .openAIAPIKey)

        XCTAssertEqual(prompt, "오늘 가장 오래 머문 생각은 무엇이었나요?")
        XCTAssertEqual(lookups.value, 0)
    }

    func testWeeklySummaryUsesKeyEngineAndSources() async throws {
        let text = try await home(.apiKey(client, .openAIAPIKey))
            .weeklySummary(sourceIDs: [a.id, b.id], engine: .openAIAPIKey)

        XCTAssertEqual(text.engine, .openAIAPIKey)
        XCTAssertEqual(text.sourceJournalIDs, [b.id, a.id])
    }

    // MARK: - Key errors

    func testInvalidKeyIsReportedAndRethrown() async {
        let rejected = Counter()
        client.error = .invalidKey(body: "")
        let generator = home(.apiKey(client, .geminiAPIKey), rejected: rejected)

        await assertThrows(.invalidKey) {
            _ = try await generator.advice(sourceIDs: [a.id], isShort: false, engine: .geminiAPIKey)
        }
        XCTAssertEqual(rejected.value, 1)
    }

    func testQuotaIsNotReported() async {
        let rejected = Counter()
        client.error = .quotaExceeded(referenceURL: nil, retryDelay: nil)
        let generator = home(.apiKey(client, .geminiAPIKey), rejected: rejected)

        await assertThrows(.quotaExceeded) {
            _ = try await generator.weeklySummary(sourceIDs: [a.id], engine: .geminiAPIKey)
        }
        XCTAssertEqual(rejected.value, 0)
    }

    func testOfflineIsNotReported() async {
        let rejected = Counter()
        client.error = .offline
        let generator = home(.apiKey(client, .geminiAPIKey), rejected: rejected)

        await assertThrows(.offline) {
            _ = try await generator.writingPrompt(engine: .geminiAPIKey)
        }
        XCTAssertEqual(rejected.value, 0)
    }

    // MARK: - Journal

    func testCommentUsesEntryAsSource() async throws {
        let id = UUID()
        let generator = RoutedJournalCommentGenerator(routing: routing(.apiKey(client, .openAIAPIKey)))
        let text = try await generator.comment(journalID: id, title: "", body: "본문")

        XCTAssertEqual(text.engine, .openAIAPIKey)
        XCTAssertEqual(text.sourceJournalIDs, [id])
        let user = try XCTUnwrap(client.received.first?.last?.content)
        XCTAssertTrue(user.contains("제목: (없음)"))
        XCTAssertTrue(user.contains("본문"))
    }

    func testCommentDeviceRoute() async throws {
        let expected = AIText(text: "기기", engine: .appleIntelligence, generatedAt: fixedNow, sourceJournalIDs: [], feedback: nil)
        let generator = RoutedJournalCommentGenerator(routing: routing(.device), device: FakeCommentGenerator(text: expected))
        let text = try await generator.comment(journalID: UUID(), title: "t", body: "b")

        XCTAssertEqual(text, expected)
        XCTAssertTrue(client.received.isEmpty)
    }
}
