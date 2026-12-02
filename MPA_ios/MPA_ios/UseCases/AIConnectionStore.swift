//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  AIConnectionStore.swift
//  MPA_ios
//

import Foundation

/// The one place the AI connection lives (settings 4, "AI 상태는 두 층이다": the connection layer).
/// Settings changes it, everything else reads it. Call results never live here,
/// except a rejected key reported through `routing`.
@MainActor
@Observable
final class AIConnectionStore {

    /// Nil when the device AI can run. Re-read with `refreshDeviceAvailability()`.
    private(set) var deviceUnavailableReason: AIUnavailableReason?
    /// The "기기 내장 AI 사용" switch. Kept even while the device AI is unavailable (2).
    private(set) var isOnDeviceEnabled: Bool
    /// The saved key's connection, used or on standby.
    private(set) var keyConnection: AIKeyConnection?
    /// The provider rejected the saved key.
    private(set) var isKeyRejected = false
    /// The connected key itself.
    private(set) var connectedKey: String?

    private let deviceAvailability: () -> AIUnavailableReason?
    private let keyStore: any AIKeyStore
    private let settings: UserDefaults

    private enum SettingsKey {
        static let onDeviceEnabled = "onDeviceEnabled"
        static let onDeviceDefaultApplied = "onDeviceDefaultApplied"
    }

    init(
        keyStore: any AIKeyStore = KeychainAIKeyStore(),
        settings: UserDefaults = .standard,
        deviceAvailability: @escaping () -> AIUnavailableReason? = SettingsViewModel.currentDeviceAvailability
    ) {
        self.keyStore = keyStore
        self.settings = settings
        self.deviceAvailability = deviceAvailability
        self.deviceUnavailableReason = deviceAvailability()
        self.isOnDeviceEnabled = settings.bool(forKey: SettingsKey.onDeviceEnabled)
        if let stored = keyStore.load() {
            self.connectedKey = stored.key
            self.keyConnection = stored.connection
        }
        applyOnDeviceDefault()
    }

    // MARK: - Derived

    var isDeviceAIAvailable: Bool { deviceUnavailableReason == nil }

    var isDeviceAIActive: Bool { isDeviceAIAvailable && isOnDeviceEnabled }

    /// The AI actually in use, derived from the device, the switch and the saved key.
    var aiConnection: AIConnectionState {
        if isDeviceAIActive {
            return .deviceAI(hasStandbyKey: keyConnection != nil)
        }
        if let keyConnection {
            return isKeyRejected ? .keyError(keyConnection) : .connected(keyConnection)
        }
        return .notConnected(deviceUnavailableReason ?? .switchedOff)
    }

    /// AI text can be asked for: device AI in use or a key connected (a rejected key included).
    var isAIAvailable: Bool {
        if case .notConnected = aiConnection { return false }
        return true
    }

    // MARK: - Changes

    /// Reads the device AI again. The first launch's default waits here while the model downloads (2).
    func refreshDeviceAvailability() {
        deviceUnavailableReason = deviceAvailability()
        applyOnDeviceDefault()
    }

    /// First launch: on when the device AI can run, off when it cannot, and on as soon as a download finishes.
    private func applyOnDeviceDefault() {
        guard !settings.bool(forKey: SettingsKey.onDeviceDefaultApplied) else { return }
        if deviceUnavailableReason == .downloading { return }
        setOnDeviceEnabled(isDeviceAIAvailable)
        settings.set(true, forKey: SettingsKey.onDeviceDefaultApplied)
    }

    func setOnDeviceEnabled(_ isOn: Bool) {
        isOnDeviceEnabled = isOn
        settings.set(isOn, forKey: SettingsKey.onDeviceEnabled)
    }

    /// Saves a tested key and clears a past rejection. A failed save still connects for this launch.
    func saveConnection(key: String, connection: AIKeyConnection) {
        try? keyStore.save(StoredAIKey(key: key, connection: connection))
        connectedKey = key
        keyConnection = connection
        isKeyRejected = false
    }

    /// Only a key in use can be rejected.
    func markKeyRejected() {
        if case .connected = aiConnection {
            isKeyRejected = true
        }
    }

    func disconnect() {
        keyStore.delete()
        connectedKey = nil
        keyConnection = nil
        isKeyRejected = false
    }

    // MARK: - Routing

    /// KeyError still routes to the key so a card opened again can find out the key works now.
    var aiRoute: AIRoute {
        guard !isDeviceAIActive, let connection = keyConnection, let key = connectedKey else { return .device }
        return .apiKey(connection.provider.chatClient(key: key), connection.provider.engine)
    }

    var routing: AIRouting {
        AIRouting(route: { [weak self] in self?.aiRoute ?? .device }, keyRejected: { [weak self] in self?.markKeyRejected() })
    }
}
