//
//  [NO AC] Spec: specs/home/SCREEN_SPEC.md
//
//  HomeViewModelSavedTextTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private let savedNow = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 30, hour: 8))!

private func savedJournal() -> Journal {
    Journal(day: savedNow, createdAt: savedNow, body: "", keywords: [])
}

/// Throws `error` until it is set to nil.
private final class SavedFakeGenerator: HomeAIGenerating, @unchecked Sendable {
    var error: Error?
    var adviceCalls = 0

    func advice(sourceIDs: [UUID], isShort: Bool, engine: AIEngine) async throws -> AIText {
        adviceCalls += 1
        if let error { throw error }
        return AIText(text: "조언", engine: engine, generatedAt: savedNow, sourceJournalIDs: sourceIDs, feedback: nil)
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
private func model(_ generator: SavedFakeGenerator, aiStatus: HomeAIStatus = .available(.geminiAPIKey)) -> HomeViewModel {
    HomeViewModel(journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [savedJournal()])), aiStatus: aiStatus, now: savedNow, ai: HomeAIUseCase(generator: generator))
}

@MainActor
final class HomeViewModelSavedTextTests: XCTestCase {

    func testNothingIsAskedWhileStatusIsUnknown() async {
        let generator = SavedFakeGenerator()
        let sut = model(generator, aiStatus: .unknown)

        await sut.load()

        XCTAssertEqual(generator.adviceCalls, 0)
        XCTAssertEqual(sut.aiStatus, .unknown)
    }

    func testFirstStatusAsksOnce() async {
        let generator = SavedFakeGenerator()
        let sut = model(generator, aiStatus: .unknown)
        sut.aiStatus = .available(.geminiAPIKey)

        await sut.load()

        XCTAssertEqual(generator.adviceCalls, 1)
    }

    func testSavedAdviceIsShownWithoutAsking() async {
        let journal = savedJournal()
        let saved = AIText(text: "저장된 조언", engine: .geminiAPIKey, generatedAt: savedNow, sourceJournalIDs: [journal.id], feedback: nil)
        let generator = SavedFakeGenerator()
        let store = InMemoryHomeAITextStore([.advice: saved])
        let sut = HomeViewModel(
            journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [journal])),
            aiStatus: .unknown,
            now: savedNow,
            ai: HomeAIUseCase(generator: generator, textStore: store)
        )
        sut.aiStatus = .available(.geminiAPIKey)

        await sut.load()

        XCTAssertEqual(generator.adviceCalls, 0)
        XCTAssertEqual(sut.advicePhase, .loaded(saved))
    }

    func testGeneratedAdviceIsSaved() async {
        let generator = SavedFakeGenerator()
        let store = InMemoryHomeAITextStore()
        let sut = HomeViewModel(
            journals: JournalUseCase(repository: InMemoryJournalRepository(journals: [savedJournal()])),
            aiStatus: .unknown,
            now: savedNow,
            ai: HomeAIUseCase(generator: generator, textStore: store)
        )
        sut.aiStatus = .available(.geminiAPIKey)

        await sut.load()

        XCTAssertEqual(store.all()[.advice]?.text, "조언")
    }
}
