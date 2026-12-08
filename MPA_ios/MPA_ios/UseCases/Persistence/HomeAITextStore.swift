//
//  HomeAITextStore.swift
//  MPA_ios
//

import Foundation
import SwiftData

/// The AI cards on 오늘 that keep their last text between launches.
enum HomeAITextKind: String, CaseIterable, Sendable {
    case advice, prompt, summary
}

/// Keeps the last text of each home AI card, one per kind. Saving replaces the old one.
@MainActor
protocol HomeAITextStoring: AnyObject {
    func all() -> [HomeAITextKind: AIText]
    func save(_ text: AIText, for kind: HomeAITextKind)
}

@MainActor
final class InMemoryHomeAITextStore: HomeAITextStoring {
    private var texts: [HomeAITextKind: AIText]

    init(_ texts: [HomeAITextKind: AIText] = [:]) {
        self.texts = texts
    }

    func all() -> [HomeAITextKind: AIText] { texts }

    func save(_ text: AIText, for kind: HomeAITextKind) {
        texts[kind] = text
    }
}

/// The stored row of one card. `kind` is unique, so each card keeps exactly one row.
@Model
final class HomeAIText {
    @Attribute(.unique) var kind: String
    var text: AIText

    init(kind: String, text: AIText) {
        self.kind = kind
        self.text = text
    }
}

/// `HomeAITextStoring` backed by SwiftData.
@MainActor
final class SwiftDataHomeAITextStore: HomeAITextStoring {
    private let context: ModelContext

    init(context: ModelContext) {
        self.context = context
    }

    /// A row this version cannot read is skipped, so the card is written again.
    func all() -> [HomeAITextKind: AIText] {
        let rows = (try? context.fetch(FetchDescriptor<HomeAIText>())) ?? []
        return rows.reduce(into: [:]) { result, row in
            if let kind = HomeAITextKind(rawValue: row.kind) { result[kind] = row.text }
        }
    }

    func save(_ text: AIText, for kind: HomeAITextKind) {
        let raw = kind.rawValue
        let rows = (try? context.fetch(FetchDescriptor<HomeAIText>(predicate: #Predicate { $0.kind == raw }))) ?? []
        if let row = rows.first {
            row.text = text
        } else {
            context.insert(HomeAIText(kind: raw, text: text))
        }
        try? context.save()
    }
}
