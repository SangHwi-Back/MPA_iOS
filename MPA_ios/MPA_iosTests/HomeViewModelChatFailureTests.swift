//
//  [NO AC] Spec: specs/home/SCREEN_SPEC.md
//
//  HomeViewModelChatFailureTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private let chatNow = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 30, hour: 8))!

private func chatJournal() -> Journal {
    Journal(day: chatNow, createdAt: chatNow, body: "", keywords: [])
}

/// Throws `error` until it is set to nil.
private final class ChatFakeGenerator: HomeAIGenerating, @unchecked Sendable {
    var error: Error?
    var adviceCalls = 0

    func advice(sourceIDs: [UUID], isShort: Bool, engine: AIEngine) async throws -> AIText {
        adviceCalls += 1
        if let error { throw error }
        return AIText(text: "조언", engine: engine, generatedAt: chatNow, sourceJournalIDs: sourceIDs, feedback: nil)
    }
    func writingPrompt(engine: AIEngine) async throws -> String {
        if let error { throw error }
        return "질문"
    }
    func weeklySummary(sourceIDs: [UUID], engine: AIEngine) async throws -> AIText {
        try await advice(sourceIDs: sourceIDs, isShort: false, engine: engine)
    }
}

@MainActor
private func model(_ generator: ChatFakeGenerator, aiStatus: HomeAIStatus = .available(.geminiAPIKey)) -> HomeViewModel {
    HomeViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [chatJournal()])), aiStatus: aiStatus, now: chatNow, ai: HomeAIUseCase(generator: generator))
}

@MainActor
final class HomeViewModelChatFailureTests: XCTestCase {

    func testQuotaFailureSetsChatFailure() async {
        let generator = ChatFakeGenerator()
        generator.error = AIChatError.quotaExceeded(referenceURL: nil, retryDelay: nil)
        let sut = model(generator)

        await sut.generateAdvice()

        XCTAssertEqual(sut.chatFailure?.reason, .quotaExceeded)
        XCTAssertEqual(sut.advicePhase, .failed)
    }

    func testUnknownErrorIsFailed() async {
        let generator = ChatFakeGenerator()
        generator.error = HomeAIError.generationFailed
        let sut = model(generator)

        await sut.generateAdvice()

        XCTAssertEqual(sut.chatFailure?.reason, .failed)
    }

    func testSuccessClearsFailure() async {
        let generator = ChatFakeGenerator()
        generator.error = AIChatError.offline
        let sut = model(generator)

        await sut.generateAdvice()
        XCTAssertEqual(sut.chatFailure?.reason, .offline)

        generator.error = nil
        await sut.generateAdvice()

        XCTAssertNil(sut.chatFailure)
    }

    func testConnectionChangeClearsFailure() async {
        let generator = ChatFakeGenerator()
        generator.error = AIChatError.quotaExceeded(referenceURL: nil, retryDelay: nil)
        let sut = model(generator)

        await sut.generateAdvice()
        XCTAssertEqual(sut.chatFailure?.reason, .quotaExceeded)

        sut.aiStatus = .keyError(.geminiAPIKey)

        XCTAssertNil(sut.chatFailure)
        XCTAssertEqual(sut.warningReason, .invalidKey)
    }

    func testQuotaAlertDetailShowsWaitAndLink() {
        let url = URL(string: "https://aistudio.google.com/docs/rate-limits")
        XCTAssertEqual(
            AIChatError.quotaExceeded(referenceURL: url, retryDelay: 10_578).homeAlertDetail,
            "재시도까지 2시간 56분\n자세한 정보: https://aistudio.google.com/docs/rate-limits"
        )
        XCTAssertEqual(AIChatError.quotaExceeded(referenceURL: nil, retryDelay: 20).homeAlertDetail, "재시도까지 1분")
        XCTAssertNil(AIChatError.quotaExceeded(referenceURL: nil, retryDelay: nil).homeAlertDetail)
        XCTAssertNil(AIChatError.offline.homeAlertDetail)
    }

    func testKeyErrorSkipsAdvice() async {
        let generator = ChatFakeGenerator()
        let sut = model(generator, aiStatus: .keyError(.geminiAPIKey))

        await sut.generateAdvice()

        XCTAssertEqual(generator.adviceCalls, 0)
        XCTAssertEqual(sut.advicePhase, .idle)
    }
}
