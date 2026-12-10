//
//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  KeychainAIKeyStoreTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

final class KeychainAIKeyStoreTests: XCTestCase {
    private let suiteName = "KeychainAIKeyStoreTests"
    private var defaults: UserDefaults!
    private var sut: KeychainAIKeyStore!

    override func setUp() {
        defaults = UserDefaults(suiteName: suiteName)!
        defaults.removePersistentDomain(forName: suiteName)
        sut = KeychainAIKeyStore(service: "mpa.aiKey.tests", defaults: defaults)
        sut.delete()
    }

    override func tearDown() {
        sut.delete()
        defaults.removePersistentDomain(forName: suiteName)
    }

    private func sample(_ provider: AIProvider, key: String) -> StoredAIKey {
        StoredAIKey(key: key, connection: AIKeyConnection(
            provider: provider,
            maskedKey: "masked",
            lastTestedAt: Date(timeIntervalSince1970: 100),
            consentGrantedAt: Date(timeIntervalSince1970: 50)
        ))
    }

    func testLoadIsNilWhenEmpty() {
        XCTAssertNil(sut.load())
    }

    func testSaveThenLoadReturnsSameValue() throws {
        let stored = sample(.gemini, key: "AIzaTEST123")
        try sut.save(stored)

        XCTAssertEqual(sut.load(), stored)
    }

    func testSaveReplacesPreviousKey() throws {
        try sut.save(sample(.gemini, key: "AIzaTEST123"))
        let replacement = sample(.gemini, key: "AQ.TEST456")
        try sut.save(replacement)

        XCTAssertEqual(sut.load(), replacement)
    }

    func testDeleteRemovesKey() throws {
        try sut.save(sample(.gemini, key: "AIzaTEST123"))
        sut.delete()

        XCTAssertNil(sut.load())
    }

    func testMissingConnectionInfoDropsKeychainItem() throws {
        let stored = sample(.gemini, key: "AIzaTEST123")
        try sut.save(stored)
        defaults.removeObject(forKey: "aiKeyConnection")
        XCTAssertNil(sut.load())

        defaults.set(try JSONEncoder().encode(stored.connection), forKey: "aiKeyConnection")
        XCTAssertNil(sut.load())
    }
}
