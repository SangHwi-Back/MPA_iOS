//
//  Journal+Extensions.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/26/26.
//

import Foundation

extension Array where Element == Journal {
    /// Home bubbles: the same 5 as the 원칙 tab, so pins, hidden principles and renames apply here too.
    func principles(preferences: PrinciplePreferences, relatedCount: Int = 3) -> [HomePrinciple] {
        principleList(preferences: preferences).map { principle in
            let related = compactMap { entry -> (Journal, Double)? in
                guard let keyword = entry.visibleKeywords.first(where: { $0.name == principle.name }) else { return nil }
                return (entry, keyword.influence)
            }
            .sorted { $0.1 == $1.1 ? $0.0.day > $1.0.day : $0.1 > $1.1 }
            .prefix(relatedCount)
            .map(\.0)
            return HomePrinciple(name: principle.displayName, count: principle.count, stage: principle.stage, related: Array(related))
        }
    }

    /// Top 5 keywords by entry count (ties: most recent first). Stages rank the 5 by last appearance.
    func principles(relatedCount: Int = 3) -> [HomePrinciple] {
        let names = topPrinciples()
        let lastSeen: [String: Date] = Dictionary(uniqueKeysWithValues: names.map { name in
            (name, filter { $0.visibleKeywords.contains { $0.name == name } }.map(\.day).max() ?? .distantPast)
        })
        let byRecency = names.sorted { lastSeen[$0]! > lastSeen[$1]! }
        return names.map { name in
            let matching = compactMap { entry -> (Journal, Double)? in
                guard let keyword = entry.visibleKeywords.first(where: { $0.name == name }) else { return nil }
                return (entry, keyword.influence)
            }
            let related = matching
                .sorted { $0.1 == $1.1 ? $0.0.day > $1.0.day : $0.1 > $1.1 }
                .prefix(relatedCount)
                .map(\.0)
            return HomePrinciple(
                name: name,
                count: matching.count,
                stage: byRecency.firstIndex(of: name) ?? 0,
                related: Array(related)
            )
        }
    }
    
    func topPrinciples(principleCount: Int = 5) -> [String] {
        var counts: [String: Int] = [:]
        var lastSeen: [String: Date] = [:]
        
        for entry in self {
            for keyword in Set(entry.visibleKeywords.map(\.name)) {
                counts[keyword, default: 0] += 1
                let alreadyTakenDate = lastSeen[keyword] ?? entry.day
                
                lastSeen[keyword] = {
                    if alreadyTakenDate > entry.day {
                        return alreadyTakenDate
                    }
                    return entry.day
                }()
            }
        }
        return counts.keys
            .sorted { lhs, rhs in
                if counts[lhs] != counts[rhs] { return counts[lhs]! > counts[rhs]! }
                if lastSeen[lhs] != lastSeen[rhs] { return lastSeen[lhs]! > lastSeen[rhs]! }
                return lhs < rhs
            }
            .prefix(principleCount)
            .map { $0 }
    }
}
