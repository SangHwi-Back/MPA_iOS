//
//  [NO AC] Spec: specs/principle/SCREEN_SPEC.md
//
//  Principle.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import Foundation
import SwiftUI

/// User choices about principles (spec 5). Keyed by keyword name, so a rename does not lose them.
struct PrinciplePreferences: Codable, Equatable {
    /// Pinned keyword names, oldest pin first. At most `Principle.maxPinned`.
    var pinned: [String] = []
    /// Hidden keyword names, oldest first.
    var hidden: [String] = []
    /// Keyword name -> name the user chose.
    var renamed: [String: String] = [:]

    func displayName(for name: String) -> String { renamed[name] ?? name }
}

/// One principle: a keyword gathered from every entry that has it (spec 2, 5).
struct Principle: Identifiable, Hashable {
    static let listCount = 5
    static let maxPinned = 2
    /// Below this many entries the tab shows the progress state (spec 2 "최소 데이터").
    static let minimumEntries = 3
    static let weekCount = 8
    static let stageCount = 5

    /// The keyword name. Stays the same after a rename.
    let name: String
    /// What the screen shows: the user's name for it, or the keyword.
    let displayName: String
    /// 1-based place in "지금의 원칙".
    let rank: Int
    /// Number of entries the keyword appears in.
    let count: Int
    let firstSeen: Date
    let lastSeen: Date
    /// Recency color stage, 0 = most recent … 4 = oldest. Same rule as the home bubbles.
    let stage: Int
    let isPinned: Bool
    /// Entries per week for the last 8 weeks, oldest first; the last one is this week.
    let weeklyCounts: [Int]
    /// Entries with the keyword, newest first.
    let relatedEntryIDs: [UUID]

    var id: String { name }

    /// "7편 · 마지막 10월 27일", or "5편 · 고정됨" for a pinned one (3.2).
    var rowSubtitle: String {
        isPinned ? "\(count)편 · 고정됨" : "\(count)편 · 마지막 \(Self.dayText(lastSeen))"
    }

    /// "최근" … "가장 오래전": recency in words, so color is not the only cue (4.2).
    var recencyText: String {
        ["최근", "얼마 전", "한동안 뜸함", "오래전", "가장 오래전"][min(max(stage, 0), Self.stageCount - 1)]
    }

    /// "지금의 원칙 1위 · 최근" (4.2).
    var detailSubtitle: String { "지금의 원칙 \(rank)위 · \(recencyText)" }

    var color: Color {
        let index = min(max(stage, 0), Self.stageCount - 1)
        return Color.mpa(LightColorHex.principleScale[index], dark: DarkColorHex.principleScale[index])
    }

    /// "경청을" / "감사를": 을 after a final consonant, 를 otherwise, 을(를) for non-Hangul.
    static func withObjectParticle(_ word: String) -> String {
        guard let scalar = word.unicodeScalars.last, (0xAC00...0xD7A3).contains(scalar.value) else { return "\(word)을(를)" }
        return (scalar.value - 0xAC00) % 28 != 0 ? "\(word)을" : "\(word)를"
    }

    /// "10월 27일".
    static func dayText(_ date: Date) -> String {
        let parts = Calendar.current.dateComponents([.month, .day], from: date)
        return "\(parts.month ?? 0)월 \(parts.day ?? 0)일"
    }

    /// First day of each of the last 8 weeks, oldest first.
    static func weekStarts(now: Date = .now, calendar: Calendar = .current) -> [Date] {
        let thisWeek = calendar.dateInterval(of: .weekOfYear, for: now)?.start ?? calendar.startOfDay(for: now)
        return (0..<weekCount).map { index in
            calendar.date(byAdding: .weekOfYear, value: index - (weekCount - 1), to: thisWeek) ?? thisWeek
        }
    }
}

extension Array where Element == Journal {
    /// "지금의 원칙": the 5 most frequent keywords that are not hidden (ties: most recent, then name).
    /// A pinned keyword stays in the list even when it falls out of the top 5 (spec 2 "고정").
    func principleList(
        preferences: PrinciplePreferences = PrinciplePreferences(),
        now: Date = .now,
        calendar: Calendar = .current
    ) -> [Principle] {
        let stats = keywordStats()
        let hidden = Set(preferences.hidden)
        let ordered = stats.keys
            .filter { !hidden.contains($0) }
            .sorted { Self.isRankedBefore($0, $1, stats) }

        var chosen = [String](ordered.prefix(Principle.listCount))
        let pinned = preferences.pinned.filter { stats[$0] != nil && !hidden.contains($0) }
        for name in pinned where !chosen.contains(name) {
            // Drop the lowest one that is not pinned to make room.
            if chosen.count >= Principle.listCount,
               let index = chosen.lastIndex(where: { !pinned.contains($0) }) {
                chosen.remove(at: index)
            }
            chosen.append(name)
        }
        chosen.sort { Self.isRankedBefore($0, $1, stats) }

        let byRecency = chosen.sorted {
            stats[$0]!.lastSeen == stats[$1]!.lastSeen ? $0 < $1 : stats[$0]!.lastSeen > stats[$1]!.lastSeen
        }
        let weekStarts = Principle.weekStarts(now: now, calendar: calendar)
        return chosen.enumerated().map { index, name in
            let stat = stats[name]!
            return Principle(
                name: name,
                displayName: preferences.displayName(for: name),
                rank: index + 1,
                count: stat.entries.count,
                firstSeen: stat.firstSeen,
                lastSeen: stat.lastSeen,
                stage: (byRecency.firstIndex(of: name) ?? 0) * Principle.stageCount / Swift.max(chosen.count, Principle.stageCount),
                isPinned: pinned.contains(name),
                weeklyCounts: Self.weeklyCounts(stat.entries.map(\.day), weekStarts: weekStarts, calendar: calendar),
                relatedEntryIDs: stat.entries.sorted { $0.day > $1.day }.map(\.id)
            )
        }
    }

    /// Hidden keywords that still appear in an entry, for "숨긴 원칙 보기(N)" (spec 2 "숨김").
    func hiddenPrincipleNames(preferences: PrinciplePreferences) -> [String] {
        let names = Set(flatMap { $0.visibleKeywords.map(\.name) })
        return preferences.hidden.filter { names.contains($0) }
    }

    private struct KeywordStat {
        var entries: [Journal] = []
        var firstSeen: Date = .distantFuture
        var lastSeen: Date = .distantPast
    }

    private func keywordStats() -> [String: KeywordStat] {
        var stats: [String: KeywordStat] = [:]
        for entry in self {
            for name in Set(entry.visibleKeywords.map(\.name)) {
                stats[name, default: KeywordStat()].entries.append(entry)
                stats[name]!.firstSeen = Swift.min(stats[name]!.firstSeen, entry.day)
                stats[name]!.lastSeen = Swift.max(stats[name]!.lastSeen, entry.day)
            }
        }
        return stats
    }

    private static func isRankedBefore(_ lhs: String, _ rhs: String, _ stats: [String: KeywordStat]) -> Bool {
        let l = stats[lhs]!, r = stats[rhs]!
        if l.entries.count != r.entries.count { return l.entries.count > r.entries.count }
        if l.lastSeen != r.lastSeen { return l.lastSeen > r.lastSeen }
        return lhs < rhs
    }

    private static func weeklyCounts(_ days: [Date], weekStarts: [Date], calendar: Calendar) -> [Int] {
        weekStarts.map { start in
            let end = calendar.date(byAdding: .weekOfYear, value: 1, to: start) ?? start
            return days.filter { $0 >= start && $0 < end }.count
        }
    }
}
