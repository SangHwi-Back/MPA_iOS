//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  SettingsOnDeviceAITests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private final class OnDeviceFakeKeyTester: AIKeyTesting, @unchecked Sendable {
    var result: AIKeyTestFailure?

    func test(key: String, provider: AIProvider) async -> AIKeyTestFailure? {
        result
    }
}

@MainActor
final class SettingsOnDeviceAITests: XCTestCase {

    private var deviceReason: AIUnavailableReason?
    private var tester: OnDeviceFakeKeyTester!
    private var store: InMemoryAIKeyStore!
    private var sut: SettingsViewModel!

    override func setUp() async throws {
        tester = OnDeviceFakeKeyTester()
        store = InMemoryAIKeyStore()
    }

    private func makeSUT() -> SettingsViewModel {
        SettingsViewModel(
            keyTester: tester,
            keyStore: store,
            settings: UserDefaults(suiteName: "test.\(UUID().uuidString)")!,
            deviceAvailability: { [unowned self] in self.deviceReason },
            biometricLockTitle: "Face ID로 잠금",
            now: { Date(timeIntervalSince1970: 1_000) }
        )
    }

    private func connect() async {
        sut.apiKeyInput = "AIzaSyABCDEFG3f9"
        await sut.startConnectionTest()
        await sut.agreeToConsent()
    }

    func testFirstLaunchWithDeviceAITurnsSwitchOn() {
        deviceReason = nil
        sut = makeSUT()

        XCTAssertTrue(sut.isOnDeviceEnabled)
        XCTAssertEqual(sut.aiConnection, .deviceAI(hasStandbyKey: false))
    }

    func testDownloadingTurnsOnWhenReady() {
        deviceReason = .downloading
        sut = makeSUT()

        XCTAssertFalse(sut.isOnDeviceEnabled)

        deviceReason = nil
        sut.refreshDeviceAvailability()

        XCTAssertTrue(sut.isOnDeviceEnabled)
    }

    func testTurningOnWithSavedKeyAsksFirst() async {
        deviceReason = .unsupported
        sut = makeSUT()
        await connect()

        XCTAssertNotNil(store.stored)
        XCTAssertFalse(sut.isOnDeviceEnabled)

        deviceReason = nil
        sut.refreshDeviceAvailability()

        XCTAssertFalse(sut.isOnDeviceEnabled)

        sut.requestOnDeviceEnabled(true)

        XCTAssertEqual(sut.pendingAIChange?.to, .device)
        XCTAssertFalse(sut.isOnDeviceEnabled)

        sut.cancelAIChange()

        XCTAssertNil(sut.pendingAIChange)
        XCTAssertFalse(sut.isOnDeviceEnabled)

        sut.requestOnDeviceEnabled(true)
        sut.confirmAIChange()

        XCTAssertEqual(sut.aiConnection, .deviceAI(hasStandbyKey: true))
        XCTAssertTrue(sut.isKeyOnStandby)
    }

    func testTurningOffWithoutKeyAsksAndEntersDiaryMode() {
        deviceReason = nil
        sut = makeSUT()

        sut.requestOnDeviceEnabled(false)

        XCTAssertTrue(sut.isTurnOffDeviceConfirmPresented)
        XCTAssertTrue(sut.isOnDeviceEnabled)

        sut.confirmTurnOffDevice()

        XCTAssertEqual(sut.aiConnection, .notConnected(.switchedOff))
    }

    func testOtherProviderKeyWaitsForConfirmation() async {
        deviceReason = .unsupported
        sut = makeSUT()
        await connect()

        sut.beginKeyChange()
        sut.selectedProvider = .openAI
        sut.apiKeyInput = "sk-abcdefghij"
        await sut.startConnectionTest()
        await sut.agreeToConsent()

        XCTAssertEqual(sut.pendingAIChange?.to, .key(.openAI))
        XCTAssertEqual(store.stored?.connection.provider, .gemini)

        sut.confirmAIChange()

        XCTAssertEqual(store.stored?.connection.provider, .openAI)
        XCTAssertEqual(sut.aiConnection.keyConnection?.provider, .openAI)
    }
}
