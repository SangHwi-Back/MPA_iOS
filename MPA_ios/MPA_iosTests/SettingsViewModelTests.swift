//
//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  SettingsViewModelTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private final class FakeKeyTester: AIKeyTesting, @unchecked Sendable {
    var result: AIKeyTestFailure?

    func test(key: String, provider: AIProvider) async -> AIKeyTestFailure? {
        result
    }
}

@MainActor
final class SettingsViewModelTests: XCTestCase {

    private let geminiKey = "AIzaSyABCDEFG3f9"
    private let deviceDefault = AIConnectionState.notConnected(.unsupported)
    private var tester: FakeKeyTester!
    private var store: InMemoryAIKeyStore!
    private var sut: SettingsViewModel!

    override func setUp() async throws {
        tester = FakeKeyTester()
        store = InMemoryAIKeyStore()
        sut = SettingsViewModel(
            keyTester: tester,
            keyStore: store,
            settings: UserDefaults(suiteName: "test.\(UUID().uuidString)")!,
            deviceAvailability: { .unsupported },
            biometricLockTitle: "Face ID로 잠금",
            now: { Date(timeIntervalSince1970: 1_000) }
        )
    }

    private func connect() async {
        sut.apiKeyInput = geminiKey
        await sut.startConnectionTest()
        await sut.agreeToConsent()
    }

    func testMaskedKeyKeepsFourPrefixAndThreeSuffix() {
        XCTAssertEqual(SettingsViewModel.maskedKey(geminiKey), "AIza••••••3f9")
    }

    func testKeyFormatValidation() {
        sut.apiKeyInput = "sk-abc"
        XCTAssertTrue(sut.hasKeyFormatError)
        XCTAssertFalse(sut.canTestConnection)

        sut.apiKeyInput = "  AIza123456  "
        XCTAssertEqual(sut.trimmedKey, "AIza123456")
        XCTAssertTrue(sut.canTestConnection)

        sut.apiKeyInput = ""
        XCTAssertFalse(sut.hasKeyFormatError)
        XCTAssertFalse(sut.canTestConnection)
    }

    func testGeminiAcceptsAuthKeyPrefix() {
        sut.apiKeyInput = "AQ.Ab8xyz123"
        XCTAssertFalse(sut.hasKeyFormatError)
        XCTAssertTrue(sut.canTestConnection)
    }

    func testGeminiRejectsAuthPrefixWithoutDot() {
        sut.apiKeyInput = "AQAb8xyz123"
        XCTAssertTrue(sut.hasKeyFormatError)
    }

    func testKeyHintListsAcceptedPrefixes() {
        XCTAssertEqual(AIProvider.gemini.keyHint, "AQ. 또는 AIza로 시작하는 키")
        XCTAssertEqual(AIProvider.openAI.keyHint, "sk-로 시작하는 키")
    }

    func testFirstConnectionAsksForConsent() async {
        sut.apiKeyInput = geminiKey
        await sut.startConnectionTest()

        XCTAssertTrue(sut.isConsentPresented)
        XCTAssertEqual(sut.aiConnection, deviceDefault)
    }

    func testCancelConsentKeepsDiaryMode() async {
        sut.apiKeyInput = geminiKey
        await sut.startConnectionTest()
        sut.cancelConsent()

        XCTAssertFalse(sut.isConsentPresented)
        XCTAssertNil(sut.consent)
        XCTAssertEqual(sut.aiConnection, deviceDefault)
    }

    func testAgreeConnectsAndClearsInput() async {
        await connect()

        XCTAssertEqual(sut.aiConnection.keyConnection?.maskedKey, "AIza••••••3f9")
        XCTAssertEqual(sut.aiConnection.keyConnection?.provider, .gemini)
        XCTAssertEqual(sut.apiKeyInput, "")
        XCTAssertFalse(sut.isConsentPresented)
    }

    func testFailedFirstTestStaysNotConnected() async {
        tester.result = .invalidKey
        await connect()

        XCTAssertEqual(sut.testFailure, .invalidKey)
        XCTAssertEqual(sut.aiConnection, deviceDefault)
    }

    func testKeyChangeWithSameProviderSkipsConsent() async {
        await connect()
        sut.beginKeyChange()
        sut.apiKeyInput = "AIzaNewKey000999"
        await sut.startConnectionTest()

        XCTAssertFalse(sut.isConsentPresented)
        XCTAssertEqual(sut.aiConnection.keyConnection?.maskedKey, "AIza••••••999")
        XCTAssertFalse(sut.isEditingKey)
    }

    func testChangingProviderClearsKeyAndRequiresConsent() async {
        await connect()
        sut.beginKeyChange()
        sut.apiKeyInput = geminiKey
        sut.selectedProvider = .openAI
        XCTAssertEqual(sut.apiKeyInput, "")

        sut.apiKeyInput = "sk-abcdefghij"
        await sut.startConnectionTest()
        XCTAssertTrue(sut.isConsentPresented)
    }

    func testRetestQuotaFailureBecomesKeyError() async {
        await connect()
        tester.result = .quotaExceeded
        await sut.retestConnection()

        guard case .keyError = sut.aiConnection else {
            return XCTFail("Expected keyError, got \(sut.aiConnection)")
        }
    }

    func testRetestOfflineKeepsConnection() async {
        await connect()
        tester.result = .offline
        await sut.retestConnection()

        guard case .connected = sut.aiConnection else {
            return XCTFail("Expected connected, got \(sut.aiConnection)")
        }
        XCTAssertEqual(sut.testFailure, .offline)
    }

    func testDisconnectClearsConsentAndRestoresDeviceState() async {
        await connect()
        sut.disconnect()

        XCTAssertNil(sut.consent)
        XCTAssertEqual(sut.aiConnection, deviceDefault)
    }

    // MARK: - Key storage

    func testConnectSavesKeyToStore() async {
        await connect()

        XCTAssertEqual(store.stored?.key, geminiKey)
        XCTAssertEqual(store.stored?.connection, sut.aiConnection.keyConnection)
    }

    func testFailedTestDoesNotSaveKey() async {
        tester.result = .invalidKey
        await connect()

        XCTAssertNil(store.stored)
    }

    func testDisconnectDeletesStoredKey() async {
        await connect()
        sut.disconnect()

        XCTAssertNil(store.stored)
    }

    func testInitRestoresStoredConnection() {
        let connection = AIKeyConnection(
            provider: .openAI,
            maskedKey: "sk-a••••••xyz",
            lastTestedAt: Date(timeIntervalSince1970: 500),
            consentGrantedAt: Date(timeIntervalSince1970: 400)
        )
        let restored = SettingsViewModel(
            keyTester: tester,
            keyStore: InMemoryAIKeyStore(stored: StoredAIKey(key: "sk-abcdefxyz", connection: connection)),
            settings: UserDefaults(suiteName: "test.\(UUID().uuidString)")!,
            deviceAvailability: { .unsupported },
            biometricLockTitle: "Face ID로 잠금",
            now: { Date(timeIntervalSince1970: 1_000) }
        )

        XCTAssertEqual(restored.aiConnection, .connected(connection))
        XCTAssertEqual(restored.consent, AIConsentRecord(provider: .openAI, grantedAt: Date(timeIntervalSince1970: 400)))
    }

    func testRetestSuccessSavesNewTestedDate() async {
        await connect()
        await sut.retestConnection()

        XCTAssertEqual(store.stored?.connection.lastTestedAt, Date(timeIntervalSince1970: 1_000))
    }

    // MARK: - AI route

    func testRouteIsDeviceWithoutKey() {
        guard case .device = sut.aiRoute else { return XCTFail("Expected device route") }
    }

    func testRouteUsesConnectedProvider() async {
        await connect()

        guard case .apiKey(_, let engine) = sut.aiRoute else { return XCTFail("Expected API key route") }
        XCTAssertEqual(engine, .geminiAPIKey)
    }

    func testKeyRejectedBecomesKeyError() async {
        await connect()
        sut.markKeyRejected()

        guard case .keyError = sut.aiConnection else {
            return XCTFail("Expected keyError, got \(sut.aiConnection)")
        }
        guard case .apiKey = sut.aiRoute else { return XCTFail("keyError still routes to the key") }
    }

    func testKeyRejectedWithoutConnectionDoesNothing() {
        sut.markKeyRejected()

        XCTAssertEqual(sut.aiConnection, deviceDefault)
    }
}
