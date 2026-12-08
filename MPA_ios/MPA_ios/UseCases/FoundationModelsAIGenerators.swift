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
        return AIPrompts.parseKeywords(try await model.reply(to: AIPrompts.keywords(title: title, body: body)))
    }
}

/// Writes the Home texts with the on-device Apple Intelligence model.
/// Uses the same prompts as the API key route.
struct FoundationModelsHomeAIGenerator: HomeAIGenerating {
    var model: SystemLanguageModel = .default
    let lookup: AIJournalLookup
    var now: @Sendable () -> Date = { .now }

    func advice(sourceIDs: [UUID], isShort: Bool, engine: AIEngine) async throws -> AIText {
        guard model.isAvailable else { throw FoundationModelsError.unavailable }
        let sources = await lookup(sourceIDs)
        let text = try await model.reply(to: AIPrompts.advice(sources: sources, isShort: isShort))
        return AIText(
            text: AIPrompts.clean(text), engine: engine, generatedAt: now(),
            sourceJournalIDs: sources.map(\.id), feedback: nil
        )
    }

    func writingPrompt(engine: AIEngine) async throws -> String {
        guard model.isAvailable else { throw FoundationModelsError.unavailable }
        return AIPrompts.clean(try await model.reply(to: AIPrompts.writingPrompt()))
    }

    func weeklySummary(sourceIDs: [UUID], engine: AIEngine) async throws -> AIText {
        guard model.isAvailable else { throw FoundationModelsError.unavailable }
        let sources = await lookup(sourceIDs)
        let text = try await model.reply(to: AIPrompts.weeklySummary(sources: sources))
        return AIText(
            text: AIPrompts.clean(text), engine: engine, generatedAt: now(),
            sourceJournalIDs: sources.map(\.id), feedback: nil
        )
    }
}

private extension SystemLanguageModel {
    /// System messages become the session instructions, user messages the prompt. Each call is a new session.
    func reply(to messages: [AIChatMessage]) async throws -> String {
        let instructions = messages.filter { $0.role == .system }.map(\.content).joined(separator: "\n")
        let prompt = messages.filter { $0.role == .user }.map(\.content).joined(separator: "\n")
        let session = LanguageModelSession(model: self, instructions: instructions)
        return try await session.respond(to: prompt).content
    }
}
