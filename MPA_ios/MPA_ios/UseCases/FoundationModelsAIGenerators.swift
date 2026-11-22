//
//  [NO AC] Spec: specs/journal/SCREEN_SPEC.md
//
//  FoundationModelsAIGenerators.swift
//  MPA_ios
//

import Foundation
import FoundationModels

enum FoundationModelsError: Error {
    case unavailable
}

/// Extracts keywords with the on-device Apple Intelligence model.
/// Uses the same prompt and parser as the API key route.
struct FoundationModelsJournalKeywordGenerator: JournalKeywordGenerating {
    var model: SystemLanguageModel = .default

    func keywords(title: String, body: String) async throws -> [JournalKeyword] {
        guard model.isAvailable else { throw FoundationModelsError.unavailable }
        let messages = AIPrompts.keywords(title: title, body: body)
        let instructions = messages.filter { $0.role == .system }.map(\.content).joined(separator: "\n")
        let prompt = messages.filter { $0.role == .user }.map(\.content).joined(separator: "\n")

        let session = LanguageModelSession(model: model, instructions: instructions)
        let response = try await session.respond(to: prompt)
        return AIPrompts.parseKeywords(response.content)
    }
}
