//
//  [NO AC] Spec: specs/principle/SCREEN_SPEC.md
//
//  PrincipleStore.swift
//  MPA_ios
//

import Foundation
import Observation
import UIKit

/// Keeps the user's pins, hidden principles and renames (spec 5) in UserDefaults, and the hide that the undo
/// toast can still take back.
@MainActor
@Observable
final class PrincipleStore {
    private static let key = "principle.preferences"

    private(set) var preferences: PrinciplePreferences {
        didSet { save() }
    }
    /// Keyword name of the principle just hidden, while its undo toast is up.
    private(set) var pendingHide: String?

    @ObservationIgnored private let defaults: UserDefaults
    @ObservationIgnored private var hideTask: Task<Void, Never>?

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        if let data = defaults.data(forKey: Self.key),
           let stored = try? JSONDecoder().decode(PrinciplePreferences.self, from: data) {
            preferences = stored
        } else {
            preferences = PrinciplePreferences()
        }
    }

    func isPinned(_ name: String) -> Bool { preferences.pinned.contains(name) }

    /// Pins or unpins. Returns false, changing nothing, when a third pin is asked for (spec 2 "고정").
    @discardableResult
    func togglePin(_ name: String) -> Bool {
        if let index = preferences.pinned.firstIndex(of: name) {
            preferences.pinned.remove(at: index)
            return true
        }
        guard preferences.pinned.count < Principle.maxPinned else { return false }
        preferences.pinned.append(name)
        return true
    }

    /// Hides at once and shows the undo toast (3.2, 4.1). A hidden principle loses its pin.
    func hide(_ name: String, autoDismiss: Bool = true) {
        hideTask?.cancel()
        preferences.pinned.removeAll { $0 == name }
        if !preferences.hidden.contains(name) { preferences.hidden.append(name) }
        pendingHide = name
        guard autoDismiss else { return }
        let isVoiceOverRunning = UIAccessibility.isVoiceOverRunning
        if isVoiceOverRunning {
            UIAccessibility.post(notification: .announcement, argument: "\(Principle.withObjectParticle(preferences.displayName(for: name))) 숨겼어요")
        }
        hideTask = Task { [weak self] in
            try? await Task.sleep(for: .seconds(isVoiceOverRunning ? 10 : 5))
            guard !Task.isCancelled else { return }
            self?.pendingHide = nil
        }
    }

    func undoHide() {
        guard let name = pendingHide else { return }
        hideTask?.cancel()
        pendingHide = nil
        unhide(name)
    }

    /// "다시 보이기" in the hidden list.
    func unhide(_ name: String) {
        preferences.hidden.removeAll { $0 == name }
    }

    /// An empty name or the keyword itself clears the rename.
    func rename(_ name: String, to newName: String) {
        let trimmed = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty || trimmed == name {
            preferences.renamed[name] = nil
        } else {
            preferences.renamed[name] = trimmed
        }
    }

    private func save() {
        if let data = try? JSONEncoder().encode(preferences) {
            defaults.set(data, forKey: Self.key)
        }
    }
}
