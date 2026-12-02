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

    /// Nil when the device AI can run. Re-read with `refreshDeviceAvailability()`.
    private(set) var deviceUnavailableReason: AIUnavailableReason?
    /// The "기기 내장 AI 사용" switch. Kept even while the device AI is unavailable (2).
    private(set) var isOnDeviceEnabled: Bool
    /// The saved key's connection, used or on standby.
    private(set) var keyConnection: AIKeyConnection?
    /// The provider rejected the saved key (expired or over quota).
    private(set) var isKeyRejected = false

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
    var isTurnOffDeviceConfirmPresented = false
    /// Shown as the "AI를 바꿀까요?" alert while non-nil.
    var pendingAIChange: AIChangeRequest?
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
    private let deviceAvailability: () -> AIUnavailableReason?
    private let now: () -> Date
    private let keyStore: any AIKeyStore
    private let settings: UserDefaults
    private var connectedKey: String?

    private enum SettingsKey {
        static let onDeviceEnabled = "onDeviceEnabled"
        static let onDeviceDefaultApplied = "onDeviceDefaultApplied"
    }

    init(
        keyTester: any AIKeyTesting = HTTPAIKeyTester(),
        keyStore: any AIKeyStore = KeychainAIKeyStore(),
        settings: UserDefaults = .standard,
        deviceAvailability: @escaping () -> AIUnavailableReason? = SettingsViewModel.currentDeviceAvailability,
        biometricLockTitle: String = SettingsViewModel.currentBiometricLockTitle(),
        now: @escaping () -> Date = Date.init
    ) {
        self.keyTester = keyTester
        self.keyStore = keyStore
        self.settings = settings
        self.deviceAvailability = deviceAvailability
        self.biometricLockTitle = biometricLockTitle
        self.now = now
        self.deviceUnavailableReason = deviceAvailability()
        self.isOnDeviceEnabled = settings.bool(forKey: SettingsKey.onDeviceEnabled)
        if let stored = keyStore.load() {
            self.connectedKey = stored.key
            self.keyConnection = stored.connection
            self.consent = AIConsentRecord(
                provider: stored.connection.provider,
                grantedAt: stored.connection.consentGrantedAt
            )
        }
        applyOnDeviceDefault()
    }

    // MARK: - Active AI (2)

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

    var isDeviceAIAvailable: Bool { deviceUnavailableReason == nil }

    private var isDeviceAIActive: Bool { isDeviceAIAvailable && isOnDeviceEnabled }

    /// Device AI on with a saved key: the key is kept but not used (4.1b, 4.4 "대기 중").
    var isKeyOnStandby: Bool { isDeviceAIActive && keyConnection != nil }

    private var activeChoice: AIChoice? {
        if isDeviceAIActive { return .device }
        return keyConnection.map { .key($0.provider) }
    }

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

    private func setOnDeviceEnabled(_ isOn: Bool) {
        isOnDeviceEnabled = isOn
        settings.set(isOn, forKey: SettingsKey.onDeviceEnabled)
    }

    // MARK: - Device AI switch (4.1a)

    /// The switch asks first whenever the AI in use would change.
    func requestOnDeviceEnabled(_ isOn: Bool) {
        guard isDeviceAIAvailable, isOn != isOnDeviceEnabled else { return }
        if let keyConnection {
            let key = AIChoice.key(keyConnection.provider)
            pendingAIChange = isOn
                ? AIChangeRequest(change: .turnOnDevice, from: key, to: .device)
                : AIChangeRequest(change: .turnOffDevice, from: .device, to: key)
        } else if isOn {
            setOnDeviceEnabled(true)
        } else {
            isTurnOffDeviceConfirmPresented = true
        }
    }

    /// "끄기" on "기기 내장 AI를 끌까요?": diary-only mode.
    func confirmTurnOffDevice() {
        isTurnOffDeviceConfirmPresented = false
        setOnDeviceEnabled(false)
    }

    /// [바꾸기] on "AI를 바꿀까요?".
    func confirmAIChange() {
        guard let request = pendingAIChange else { return }
        pendingAIChange = nil
        switch request.change {
        case .turnOnDevice:
            setOnDeviceEnabled(true)
        case .turnOffDevice:
            setOnDeviceEnabled(false)
        case .useKey(let key, let connection):
            saveConnection(key: key, connection: connection)
        }
    }

    /// [취소] leaves the switch where it was and does not save a new key.
    func cancelAIChange() {
        pendingAIChange = nil
    }

    // MARK: - Key input

    var trimmedKey: String {
        apiKeyInput.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    var hasKeyFormatError: Bool {
        !trimmedKey.isEmpty && !selectedProvider.keyPrefixes.contains(where: trimmedKey.hasPrefix)
    }

    var canTestConnection: Bool {
        !trimmedKey.isEmpty && !hasKeyFormatError && !isTesting && !isKeyInputLocked
    }

    var showsKeyInput: Bool {
        keyConnection == nil || isEditingKey
    }

    /// The device AI is in use, so a key cannot be entered until the switch is off (4.4).
    var isKeyInputLocked: Bool { isDeviceAIActive }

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
        if let provider = keyConnection?.provider {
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
        guard let connection = keyConnection, let key = connectedKey, !isRetesting else { return }
        isRetesting = true
        defer { isRetesting = false }
        testFailure = nil

        switch await keyTester.test(key: key, provider: connection.provider) {
        case nil:
            var updated = connection
            updated.lastTestedAt = now()
            keyConnection = updated
            isKeyRejected = false
            try? keyStore.save(StoredAIKey(key: key, connection: updated))
        case .offline:
            testFailure = .offline
        case .invalidKey, .quotaExceeded:
            isKeyRejected = true
        }
    }

    /// The provider rejected the key while writing AI text; cards and this screen show the key error.
    func markKeyRejected() {
        if case .connected = aiConnection {
            isKeyRejected = true
        }
    }

    /// KeyError still routes to the key so a card opened again can find out the key works now.
    var aiRoute: AIRoute {
        guard !isDeviceAIActive, let connection = keyConnection, let key = connectedKey else { return .device }
        return .apiKey(connection.provider.chatClient(key: key), connection.provider.engine)
    }

    var aiRouting: AIRouting {
        AIRouting(route: { [weak self] in self?.aiRoute ?? .device }, keyRejected: { [weak self] in self?.markKeyRejected() })
    }

    func disconnect() {
        keyStore.delete()
        connectedKey = nil
        keyConnection = nil
        isKeyRejected = false
        consent = nil
        apiKeyInput = ""
        isEditingKey = false
        testFailure = nil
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
        // Another provider's key changes the AI in use, so it waits for the alert (4.5).
        if let current = activeChoice, current != .key(provider) {
            pendingAIChange = AIChangeRequest(
                change: .useKey(key: key, connection: connection),
                from: current,
                to: .key(provider)
            )
            return
        }
        saveConnection(key: key, connection: connection)
    }

    private func saveConnection(key: String, connection: AIKeyConnection) {
        // A failed save still connects for this launch.
        try? keyStore.save(StoredAIKey(key: key, connection: connection))
        connectedKey = key
        keyConnection = connection
        isKeyRejected = false
        consent = AIConsentRecord(provider: connection.provider, grantedAt: connection.consentGrantedAt)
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

    nonisolated static func currentDeviceAvailability() -> AIUnavailableReason? {
        switch SystemLanguageModel.default.availability {
        case .available: return nil
        case .unavailable(.deviceNotEligible): return .unsupported
        case .unavailable(.appleIntelligenceNotEnabled): return .turnedOff
        case .unavailable(.modelNotReady): return .downloading
        case .unavailable: return .unsupported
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
