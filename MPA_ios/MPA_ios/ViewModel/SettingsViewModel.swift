//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  SettingsViewModel.swift
//  MPA_ios
//
//  Created by 백상휘 on 11/3/26.
//

import SwiftUI
import FoundationModels
import LocalAuthentication
import UserNotifications

@MainActor
@Observable
final class SettingsViewModel {

    // AI
    var aiConnection: AIConnectionState
    var selectedProvider: AIProvider = .gemini {
        didSet {
            guard selectedProvider != oldValue else { return }
            apiKeyInput = ""
        }
    }
    var apiKeyInput: String = "" {
        didSet { testFailure = nil }
    }
    var isEditingKey = false
    var isConsentPresented = false
    var isDisconnectConfirmPresented = false
    private(set) var isTesting = false
    private(set) var isRetesting = false
    private(set) var testFailure: AIKeyTestFailure?
    private(set) var consent: AIConsentRecord?

    // Privacy
    var faceIDLocked = true
    var biometricLockTitle: String

    // Recording
    var isDailyReminderOn = true
    /// 0…23.
    var dailyReminderHour = 21
    /// Multiple of 5.
    var dailyReminderMinute = 30
    var isDailyReminderSheetPresented = false
    var isExportAlertPresented = false

    /// "오후 9:30", or "꺼짐" when the reminder is off.
    var dailyReminderTime: String {
        guard isDailyReminderOn else { return "꺼짐" }
        return Self.reminderTimeText(hour: dailyReminderHour, minute: dailyReminderMinute)
    }

    // Help
    var appVersion = "1.0.0"

    private let keyTester: any AIKeyTesting
    private let deviceState: () -> AIConnectionState
    private let now: () -> Date
    private let keyStore: any AIKeyStore
    private var connectedKey: String?

    init(
        keyTester: any AIKeyTesting = HTTPAIKeyTester(),
        keyStore: any AIKeyStore = KeychainAIKeyStore(),
        deviceState: @escaping () -> AIConnectionState = SettingsViewModel.currentDeviceState,
        biometricLockTitle: String = SettingsViewModel.currentBiometricLockTitle(),
        now: @escaping () -> Date = Date.init
    ) {
        self.keyTester = keyTester
        self.keyStore = keyStore
        self.deviceState = deviceState
        self.biometricLockTitle = biometricLockTitle
        self.now = now
        if let stored = keyStore.load() {
            self.connectedKey = stored.key
            self.consent = AIConsentRecord(
                provider: stored.connection.provider,
                grantedAt: stored.connection.consentGrantedAt
            )
            self.aiConnection = .connected(stored.connection)
        } else {
            self.aiConnection = deviceState()
        }
    }

    // MARK: - Key input

    var trimmedKey: String {
        apiKeyInput.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    var hasKeyFormatError: Bool {
        !trimmedKey.isEmpty && !trimmedKey.hasPrefix(selectedProvider.keyPrefix)
    }

    var canTestConnection: Bool {
        !trimmedKey.isEmpty && !hasKeyFormatError && !isTesting
    }

    var showsKeyInput: Bool {
        switch aiConnection {
        case .notConnected: return true
        case .connected, .keyError: return isEditingKey
        case .deviceAI: return false
        }
    }

    // MARK: - Connection

    /// Asks for consent first unless it was already given for the selected provider.
    func startConnectionTest() async {
        guard canTestConnection else { return }
        if consent?.provider == selectedProvider {
            await runKeyTest()
        } else {
            isConsentPresented = true
        }
    }

    func agreeToConsent() async {
        consent = AIConsentRecord(provider: selectedProvider, grantedAt: now())
        isConsentPresented = false
        await runKeyTest()
    }

    func cancelConsent() {
        isConsentPresented = false
    }

    func beginKeyChange() {
        if let provider = aiConnection.keyConnection?.provider {
            selectedProvider = provider
        }
        apiKeyInput = ""
        isEditingKey = true
    }

    func cancelKeyChange() {
        apiKeyInput = ""
        isEditingKey = false
    }

    func retestConnection() async {
        guard let connection = aiConnection.keyConnection, let key = connectedKey, !isRetesting else { return }
        isRetesting = true
        defer { isRetesting = false }
        testFailure = nil

        switch await keyTester.test(key: key, provider: connection.provider) {
        case nil:
            var updated = connection
            updated.lastTestedAt = now()
            aiConnection = .connected(updated)
            try? keyStore.save(StoredAIKey(key: key, connection: updated))
        case .offline:
            testFailure = .offline
        case .invalidKey, .quotaExceeded:
            aiConnection = .keyError(connection)
        }
    }

    /// The provider rejected the key while writing AI text; cards and this screen show the key error.
    func markKeyRejected() {
        if case .connected(let connection) = aiConnection {
            aiConnection = .keyError(connection)
        }
    }

    /// KeyError still routes to the key so a card opened again can find out the key works now.
    var aiRoute: AIRoute {
        guard let connection = aiConnection.keyConnection, let key = connectedKey else { return .device }
        return .apiKey(connection.provider.chatClient(key: key), connection.provider.engine)
    }

    var aiRouting: AIRouting {
        AIRouting(route: { [weak self] in self?.aiRoute ?? .device }, keyRejected: { [weak self] in self?.markKeyRejected() })
    }

    func disconnect() {
        keyStore.delete()
        connectedKey = nil
        consent = nil
        apiKeyInput = ""
        isEditingKey = false
        testFailure = nil
        aiConnection = deviceState()
    }

    private func runKeyTest() async {
        let key = trimmedKey
        let provider = selectedProvider
        guard let grantedAt = consent?.grantedAt else { return }

        isTesting = true
        testFailure = nil
        let failure = await keyTester.test(key: key, provider: provider)
        isTesting = false

        if let failure {
            testFailure = failure
            return
        }
        let connection = AIKeyConnection(
            provider: provider,
            maskedKey: Self.maskedKey(key),
            lastTestedAt: now(),
            consentGrantedAt: grantedAt
        )
        // A failed save still connects for this launch.
        try? keyStore.save(StoredAIKey(key: key, connection: connection))
        connectedKey = key
        aiConnection = .connected(connection)
        apiKeyInput = ""
        isEditingKey = false
    }

    // MARK: - Daily reminder

    /// Applies the sheet's choice. Turning it on asks for notification permission.
    func updateDailyReminder(isOn: Bool, hour: Int, minute: Int) async {
        isDailyReminderOn = isOn
        dailyReminderHour = hour
        dailyReminderMinute = minute
        isDailyReminderSheetPresented = false
        guard isOn else { return }
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])
    }

    static func reminderTimeText(hour: Int, minute: Int) -> String {
        let period = hour < 12 ? "오전" : "오후"
        let hour12 = hour % 12 == 0 ? 12 : hour % 12
        return "\(period) \(hour12):\(String(format: "%02d", minute))"
    }

    // MARK: - Helpers

    static func maskedKey(_ key: String) -> String {
        guard key.count > 7 else { return "••••••" }
        return "\(key.prefix(4))••••••\(key.suffix(3))"
    }

    nonisolated static func currentDeviceState() -> AIConnectionState {
        switch SystemLanguageModel.default.availability {
        case .available:
            return .deviceAI(hasStandbyKey: false)
        case .unavailable(.deviceNotEligible):
            return .notConnected(.unsupported)
        case .unavailable(.appleIntelligenceNotEnabled):
            return .notConnected(.turnedOff)
        case .unavailable(.modelNotReady):
            return .notConnected(.downloading)
        case .unavailable:
            return .notConnected(.unsupported)
        }
    }

    nonisolated static func currentBiometricLockTitle() -> String {
        let context = LAContext()
        guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil) else {
            return "기기 암호로 잠금"
        }
        return context.biometryType == .touchID ? "Touch ID로 잠금" : "Face ID로 잠금"
    }
}
