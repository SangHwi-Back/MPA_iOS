//
//  JournalRepository.swift
//  MPA_ios
//

import Foundation

/// Where journals are stored. The view models only know this protocol, not SwiftData.
///
/// Implementations are `@Observable`, so a view that reads `journals` (directly or
/// through a view model) is redrawn when the list changes.
@MainActor
protocol JournalRepository: AnyObject {
    /// Every stored journal, newest first.
    var journals: [Journal] { get }

    /// Adds `journal`, or saves the changes made to it if it is already stored.
    /// Throws `JournalRepositoryError.dayTaken` when another entry already holds its day.
    func save(_ journal: Journal) throws

    func delete(_ journal: Journal) throws
}

enum JournalRepositoryError: Error {
    /// `day` is unique (one entry per day). Carries the id of the entry that already holds the day.
    case dayTaken(UUID)
}

extension JournalRepository {
    /// The stored entry other than `journal` that holds the same day, if any.
    func entry(conflictingWith journal: Journal) -> Journal? {
        journals.first { $0.id != journal.id && Calendar.current.isDate($0.day, inSameDayAs: journal.day) }
    }
}
