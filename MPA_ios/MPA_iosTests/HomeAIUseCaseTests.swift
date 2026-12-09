//
//  [NO AC] Spec: specs/home/SCREEN_SPEC.md
//
//  HomeAIUseCaseTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private let useCaseNow = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 30, hour: 8))!

private func useCaseJournal(day: Date, createdAt: Date) -> Journal {
    Journal(day: day, createdAt: createdAt, body: "", keywords: [])
}

@MainActor
final class HomeAIUseCaseTests: XCTestCase {

    func testAdviceSourceIDsReturnsNewestThree() {
        let day1 = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 27))!
        let day2 = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 28))!
        let day3 = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 29))!
        let day4 = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 30))!

        let journal1 = useCaseJournal(day: day1, createdAt: day1)
        let journal2 = useCaseJournal(day: day2, createdAt: day2)
        let journal3 = useCaseJournal(day: day3, createdAt: day3)
        let journal4 = useCaseJournal(day: day4, createdAt: day4)

        let entries = [journal1, journal2, journal3, journal4]

        let result = HomeAIUseCase.adviceSourceIDs(entries)

        XCTAssertEqual(result, [journal4.id, journal3.id, journal2.id])
    }

    func testSavedAdviceReturnsTextWhenTodayAndSourcesMatch() {
        let journal = useCaseJournal(day: useCaseNow, createdAt: useCaseNow)
        let saved = AIText(text: "저장된 조언", engine: .geminiAPIKey, generatedAt: useCaseNow, sourceJournalIDs: [journal.id], feedback: nil)
        let store = InMemoryHomeAITextStore([.advice: saved])
        let sut = HomeAIUseCase(textStore: store)

        let result = sut.savedText(.advice, sourceIDs: [journal.id], engine: .geminiAPIKey, now: useCaseNow)

        XCTAssertEqual(result, saved)
    }

    func testSavedAdviceReturnsNilWhenEngineDiffers() {
        let journal = useCaseJournal(day: useCaseNow, createdAt: useCaseNow)
        let saved = AIText(text: "저장된 조언", engine: .geminiAPIKey, generatedAt: useCaseNow, sourceJournalIDs: [journal.id], feedback: nil)
        let store = InMemoryHomeAITextStore([.advice: saved])
        let sut = HomeAIUseCase(textStore: store)

        let result = sut.savedText(.advice, sourceIDs: [journal.id], engine: .appleIntelligence, now: useCaseNow)

        XCTAssertNil(result)
    }

    func testSavedPromptReturnsNilWhenGeneratedYesterday() {
        let yesterday = Calendar.current.date(from: DateComponents(year: 2026, month: 10, day: 29))!
        let saved = AIText(text: "저장된 질문", engine: .geminiAPIKey, generatedAt: yesterday, sourceJournalIDs: [], feedback: nil)
        let store = InMemoryHomeAITextStore([.prompt: saved])
        let sut = HomeAIUseCase(textStore: store)

        let result = sut.savedText(.prompt, sourceIDs: [], engine: .geminiAPIKey, now: useCaseNow)

        XCTAssertNil(result)
    }

    func testSaveUpdatesSavedTextAndStore() {
        let journal = useCaseJournal(day: useCaseNow, createdAt: useCaseNow)
        let newText = AIText(text: "새 조언", engine: .geminiAPIKey, generatedAt: useCaseNow, sourceJournalIDs: [journal.id], feedback: nil)
        let store = InMemoryHomeAITextStore()
        let sut = HomeAIUseCase(textStore: store)

        sut.save(newText, for: .advice)

        let savedResult = sut.savedText(.advice, sourceIDs: [journal.id], engine: .geminiAPIKey, now: useCaseNow)
        XCTAssertEqual(savedResult, newText)
        XCTAssertEqual(store.all()[.advice], newText)
    }
}
