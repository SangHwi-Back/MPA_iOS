//
//  SwiftDataJournalRepository.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/11/26.
//

import Foundation
import SwiftData

/// `JournalRepository` backed by SwiftData.
///
/// `delete(_:)` and `reload()` come from `PersistenceRepositoryUseCase`;
/// they write to `mainContext` and then refresh `items`.
@MainActor
@Observable
final class SwiftDataJournalRepository: JournalRepository, PersistenceRepositoryUseCase {
    typealias DTO = Journal

    var items: [Journal] = []
    var journals: [Journal] { items }
    
    var recentJournals: [Journal] {
        get throws {
            try fetchAll(count: HomeViewModel.recentCount)
        }
    }

    @ObservationIgnored let sortBy = [SortDescriptor(\Journal.createdAt, order: .reverse)]
    /// 앱 루트에서 주입받은 메인 컨텍스트
    @ObservationIgnored let mainContext: ModelContext

    init(context: ModelContext) {
        self.mainContext = context
        reload()
    }

    /// `day` is unique: refuses a second entry for a day, then stores as `PersistenceRepositoryUseCase.save` does.
    func save(_ journal: Journal) throws {
        if let existing = entry(conflictingWith: journal) {
            throw JournalRepositoryError.dayTaken(existing.id)
        }
        mainContext.insert(journal)
#if DEBUG
        do { try mainContext.save() } catch {
            fatalError(error.localizedDescription)
        }
#else
        try mainContext.save()
#endif
        reload()
    }
}
