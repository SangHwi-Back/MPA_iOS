//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  AIKeyStore.swift
//  MPA_ios
//

import Foundation
import Security

/// The connected key and the connection info shown in Settings.
struct StoredAIKey: Equatable {
    var key: String
    var connection: AIKeyConnection
}

/// Holds one connected key at a time.
protocol AIKeyStore {
    func load() -> StoredAIKey?
    func save(_ stored: StoredAIKey) throws
    func delete()
}

enum AIKeyStoreError: Error, Equatable {
    case keychain(OSStatus)
}

/// The key goes to the Keychain (this device only, not backed up).
/// The connection info goes to UserDefaults, since it holds no secret.
struct KeychainAIKeyStore: AIKeyStore {
    private let service: String
    private let defaults: UserDefaults
    private let connectionKey: String

    init(
        service: String = "mpa.aiKey",
        defaults: UserDefaults = .standard,
        connectionKey: String = "aiKeyConnection"
    ) {
        self.service = service
        self.defaults = defaults
        self.connectionKey = connectionKey
    }

    func load() -> StoredAIKey? {
        guard let data = defaults.data(forKey: connectionKey),
              let connection = try? JSONDecoder().decode(AIKeyConnection.self, from: data) else {
            // Keychain items outlive an app reinstall, but UserDefaults don't. Drop the orphan.
            deleteKeys()
            return nil
        }
        guard let key = readKey(provider: connection.provider) else {
            defaults.removeObject(forKey: connectionKey)
            return nil
        }
        return StoredAIKey(key: key, connection: connection)
    }

    func save(_ stored: StoredAIKey) throws {
        deleteKeys()
        var query = baseQuery(provider: stored.connection.provider)
        query[kSecValueData as String] = Data(stored.key.utf8)
        query[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        let status = SecItemAdd(query as CFDictionary, nil)
        guard status == errSecSuccess else { throw AIKeyStoreError.keychain(status) }
        defaults.set(try JSONEncoder().encode(stored.connection), forKey: connectionKey)
    }

    func delete() {
        deleteKeys()
        defaults.removeObject(forKey: connectionKey)
    }

    private func baseQuery(provider: AIProvider) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: provider.rawValue,
        ]
    }

    private func readKey(provider: AIProvider) -> String? {
        var query = baseQuery(provider: provider)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private func deleteKeys() {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
        ]
        SecItemDelete(query as CFDictionary)
    }
}

/// For previews and tests.
final class InMemoryAIKeyStore: AIKeyStore {
    private(set) var stored: StoredAIKey?

    init(stored: StoredAIKey? = nil) {
        self.stored = stored
    }

    func load() -> StoredAIKey? { stored }
    func save(_ stored: StoredAIKey) throws { self.stored = stored }
    func delete() { stored = nil }
}
