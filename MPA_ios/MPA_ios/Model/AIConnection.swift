//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  AIConnection.swift
//  MPA_ios
//

import Foundation

enum AIProvider: String, CaseIterable, Identifiable, Codable {
    case gemini
    case openAI

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .gemini: return "Gemini"
        case .openAI: return "OpenAI"
        }
    }

    /// The company whose servers receive the data, as named in the consent sheet.
    var companyName: String {
        switch self {
        case .gemini: return "Google"
        case .openAI: return "OpenAI"
        }
    }

    /// Accepted key starts. AI Studio issues "AQ." auth keys since mid-2026; older "AIza" keys still work.
    var keyPrefixes: [String] {
        switch self {
        case .gemini: return ["AQ.", "AIza"]
        case .openAI: return ["sk-"]
        }
    }

    /// Placeholder of the key field, e.g. "AQ. 또는 AIza로 시작하는 키".
    var keyHint: String {
        keyPrefixes.joined(separator: " 또는 ") + "로 시작하는 키"
    }

    var keyIssueURL: URL {
        switch self {
        case .gemini: return URL(string: "https://aistudio.google.com/apikey")!
        case .openAI: return URL(string: "https://platform.openai.com/api-keys")!
        }
    }
}

enum AIUnavailableReason: Equatable {
    case unsupported
    case turnedOff
    case downloading
    /// The device AI works, but the user turned the "기기 내장 AI 사용" switch off and has no key ("일기 앱 모드").
    case switchedOff

    var message: String {
        switch self {
        case .unsupported:
            return "이 기기는 Apple Intelligence를 지원하지 않아요. 내 API 키를 연결하면 조언·요약·원칙을 쓸 수 있어요."
        case .turnedOff:
            return "Apple Intelligence가 꺼져 있어요. 내 API 키를 연결하면 조언·요약·원칙을 쓸 수 있어요."
        case .downloading:
            return "Apple Intelligence를 내려받는 중이에요. 내 API 키를 연결하면 바로 조언·요약·원칙을 쓸 수 있어요."
        case .switchedOff:
            return "기기 내장 AI가 꺼져 있어요. 켜거나 내 API 키를 연결하면 조언·요약·원칙을 쓸 수 있어요."
        }
    }

    /// The switch row subtitle while the device AI cannot be turned on (4.1a). Nil when the switch works.
    var switchCaption: String? {
        switch self {
        case .unsupported: return "이 기기에서는 켤 수 없어요"
        case .turnedOff: return "설정에서 Apple Intelligence를 켜면 쓸 수 있어요"
        case .downloading: return "준비되면 켤 수 있어요"
        case .switchedOff: return nil
        }
    }
}

/// The AI that writes keywords and cards, named in the "AI를 바꿀까요?" alert (4.5).
enum AIChoice: Equatable {
    case device
    case key(AIProvider)

    var displayName: String {
        switch self {
        case .device: return "Apple Intelligence"
        case .key(let provider): return "\(provider.displayName) (내 API 키)"
        }
    }
}

/// A switch to another AI waiting for the "AI를 바꿀까요?" alert.
struct AIChangeRequest: Equatable {
    enum Change: Equatable {
        case turnOnDevice
        case turnOffDevice
        /// A tested key of another provider. Saved only after [바꾸기].
        case useKey(key: String, connection: AIKeyConnection)
    }

    let change: Change
    let from: AIChoice
    let to: AIChoice

    var message: String {
        "\(from.displayName)에서 \(to.displayName)로 바꿔요. 앞으로 쓰는 일기는 다른 AI가 키워드를 찾기 때문에 지금까지와 다르게 추출될 수 있어요. 이미 쓴 일기의 키워드와 원칙은 바뀌지 않아요."
    }
}

struct AIKeyConnection: Equatable, Codable {
    var provider: AIProvider
    var maskedKey: String
    var lastTestedAt: Date
    var consentGrantedAt: Date
}

enum AIConnectionState: Equatable {
    case notConnected(AIUnavailableReason)
    case deviceAI(hasStandbyKey: Bool)
    case connected(AIKeyConnection)
    case keyError(AIKeyConnection)

    /// The key connection shown in the connection info section, if any.
    var keyConnection: AIKeyConnection? {
        switch self {
        case .connected(let connection), .keyError(let connection): return connection
        case .notConnected, .deviceAI: return nil
        }
    }
}

struct AIConsentRecord: Equatable {
    var provider: AIProvider
    var grantedAt: Date
}

enum AIKeyTestFailure: Error, Equatable {
    case invalidKey
    case offline
    /// Server error. A 429 is not a failure: the key was accepted (settings 4.2).
    case failed

    var message: String {
        switch self {
        case .invalidKey: return "키가 올바르지 않아요"
        case .offline: return "인터넷 연결을 확인해 주세요"
        case .failed: return "연결하지 못했어요. 잠시 후 다시 시도해 주세요"
        }
    }
}

protocol AIKeyTesting: Sendable {
    /// Returns nil when the key works.
    func test(key: String, provider: AIProvider) async -> AIKeyTestFailure?
}

/// Always succeeds after a short delay. Replace with a real provider request.
struct StubAIKeyTester: AIKeyTesting {
    func test(key: String, provider: AIProvider) async -> AIKeyTestFailure? {
        try? await Task.sleep(for: .seconds(1))
        return nil
    }
}
