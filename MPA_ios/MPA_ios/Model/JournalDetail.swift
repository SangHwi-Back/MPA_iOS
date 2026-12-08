//
//  [NO AC] Spec: specs/journal/SCREEN_SPEC.md
//
//  JournalDetail.swift
//  MPA_ios
//

import Foundation

/// Everything the keyword sheet shows for one keyword.
struct JournalKeywordSummary {
    let name: String
    /// Principle color stage (0 = most recent … 4 = oldest).
    let stage: Int
    /// Entries where the keyword was extracted and not excluded, newest first.
    let entries: [Journal]
    let firstSeen: Date
    /// True when the keyword is one of the current top principles.
    let isPrinciple: Bool
}

enum JournalCommentError: Error {
    case generationFailed
}

/// Writes the "이 일기에 대한 AI 한마디" text for an entry.
protocol JournalCommentGenerating: Sendable {
    func comment(journalID: UUID, title: String, body: String) async throws -> AIText
}

/// Returns a fixed comment after a short delay. Replace with the on-device model or the API key provider.
struct StubJournalCommentGenerator: JournalCommentGenerating {
    var engine: AIEngine = .appleIntelligence

    func comment(journalID: UUID, title: String, body: String) async throws -> AIText {
        try await Task.sleep(for: .seconds(1.2))
        return AIText(
            text: "듣는 쪽을 택하자 문제의 진짜 모양이 보였네요. 다음 회의에는 첫 질문 하나를 미리 적어 가 보는 건 어때요?",
            engine: engine,
            generatedAt: .now,
            sourceJournalIDs: [journalID],
            feedback: nil
        )
    }
}

/// Extracts keywords from an entry when it is first saved, or when the user reloads them.
protocol JournalKeywordGenerating: Sendable {
    /// Most important first.
    func keywords(title: String, body: String) async throws -> [JournalKeyword]
}

/// Returns fixed keywords after a short delay. Replace with the on-device model.
struct StubJournalKeywordGenerator: JournalKeywordGenerating {
    var delay: Duration = .seconds(1.2)

    func keywords(title: String, body: String) async throws -> [JournalKeyword] {
        try await Task.sleep(for: delay)
        return [
            JournalKeyword(name: "경청", source: .ai, influence: 0.92),
            JournalKeyword(name: "솔직함", source: .ai, influence: 0.61),
        ]
    }
}

/// Local check that swaps the AI comment for the help resource card.
enum JournalSensitiveContent {
    static let phrases = ["죽고 싶", "죽고싶", "자살", "자해", "사라지고 싶", "살기 싫", "살고 싶지 않"]

    static func isSensitive(_ text: String) -> Bool {
        let compact = text.replacingOccurrences(of: " ", with: "")
        return phrases.contains { compact.contains($0.replacingOccurrences(of: " ", with: "")) }
    }
}

// MARK: - Failure lines (journal 3.3)

extension Optional where Wrapped == AIChatError.Reason {
    /// The keyword failure line (3.3, 3.11). Nil is a failure whose reason is not known any more.
    var keywordFailureMessage: String {
        switch self {
        case .invalidKey: return "API 키가 올바르지 않아 키워드를 만들지 못했어요"
        case .quotaExceeded: return "AI 요청이 너무 많아요. 잠시 후 다시 불러와 주세요"
        case .offline: return "인터넷에 연결되면 다시 불러와 주세요"
        case .blocked: return "AI가 이 일기에서는 키워드를 찾지 않았어요"
        case .failed, nil: return "키워드를 만들지 못했어요"
        }
    }

    /// The AI comment failure line (3.8).
    var commentFailureMessage: String {
        switch self {
        case .invalidKey: return "API 키가 올바르지 않아 AI 한마디를 만들지 못했어요."
        case .quotaExceeded: return "AI 요청이 너무 많아요. 잠시 후 다시 시도해 주세요."
        case .offline: return "인터넷에 연결되면 다시 시도해 주세요."
        case .blocked: return "AI가 이 일기에는 답하지 않았어요."
        case .failed, nil: return "AI 한마디를 만들지 못했어요."
        }
    }
}

extension AIChatError.Reason {
    /// The device AI and unexpected errors count as a plain failure (3.3).
    init(_ error: Error) {
        self = (error as? AIChatError)?.reason ?? .failed
    }
}
