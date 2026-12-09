//
//  JournalUseCase.swift
//  MPA_ios
//

import Foundation

/// The rules of stored journals: one entry per day, keyword extraction, and finding the entries an AI text reads.
///
/// One instance is shared by Home and 기록, so both follow the same journals.
/// The view models keep only the screen state (undo toast, extraction failures, search, view mode).
@MainActor
final class JournalUseCase {
    private let repository: any JournalRepository
    private let keywordGenerator: any JournalKeywordGenerating

    init(
        repository: (any JournalRepository)? = nil,
        keywordGenerator: any JournalKeywordGenerating = StubJournalKeywordGenerator()
    ) {
        self.repository = repository ?? InMemoryJournalRepository()
        self.keywordGenerator = keywordGenerator
    }

    /// Every stored journal, newest first. Read through the `@Observable` repository,
    /// so a view that reads it is redrawn when the list changes.
    var journals: [Journal] { repository.journals }

    /// Stores a new journal, or saves the changes made to one that is already stored.
    func save(_ journal: Journal) throws {
        try repository.save(journal)
    }

    func delete(_ journal: Journal) throws {
        try repository.delete(journal)
    }

    /// Writes `title` and `body` into the entry of `day`, creating it when that day has none, and stores it.
    @discardableResult
    func upsert(day: Date, title: String, body: String, prompt: String?) throws -> Journal {
        let journal = journals.first(where: {
            Calendar.current.compare($0.day, to: day, toGranularity: .day) == .orderedSame
        }) ?? Journal(day: day, title: title, body: body, prompt: prompt)

        journal.title = title
        journal.body = body
        try repository.save(journal)
        return journal
    }

    // MARK: - Keywords

    /// Replaces every keyword with a fresh extraction from the saved title and body.
    /// Marks the entry analyzing while it runs, and failed when extraction throws; the error is passed on.
    /// Does nothing while the entry is already being analyzed.
    func reloadKeywords(for journal: Journal) async throws {
        guard journal.analysisState != .analyzing else { return }
        journal.analysisState = .analyzing
        try? repository.save(journal)
        defer { try? repository.save(journal) }
        do {
            journal.replaceKeywords(try await keywords(title: journal.title, body: journal.body))
        } catch {
            journal.analysisState = .failed
            throw error
        }
    }

    /// Extraction without storing, for the editor's reload of text that is not saved yet.
    func keywords(title: String, body: String) async throws -> [JournalKeyword] {
        try await keywordGenerator.keywords(title: title, body: body)
    }

    // MARK: - AI sources

    /// The stored entries with `ids`, in that order, as the AI reads them. Unknown ids are skipped.
    func sources(ids: [UUID]) -> [AIJournalSource] {
        ids.compactMap { id in journals.first { $0.id == id }.map(AIJournalSource.init) }
    }
}
