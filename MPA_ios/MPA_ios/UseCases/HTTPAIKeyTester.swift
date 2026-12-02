//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  HTTPAIKeyTester.swift
//  MPA_ios
//

import Foundation

/// Tests a key by listing the provider's models. The request uses no tokens.
struct HTTPAIKeyTester: AIKeyTesting {
    private let session: URLSession
    private let timeout: TimeInterval

    init(session: URLSession = .shared, timeout: TimeInterval = 15) {
        self.session = session
        self.timeout = timeout
    }

    func test(key: String, provider: AIProvider) async -> AIKeyTestFailure? {
        let request = Self.request(key: key, provider: provider, timeout: timeout)
        let response: URLResponse
        do {
            (_, response) = try await session.data(for: request)
        } catch {
            return .offline
        }
        guard let http = response as? HTTPURLResponse else { return .offline }
        return Self.failure(statusCode: http.statusCode)
    }

    static func request(key: String, provider: AIProvider, timeout: TimeInterval) -> URLRequest {
        var request: URLRequest
        switch provider {
        case .gemini:
            request = URLRequest(url: URL(string: "https://generativelanguage.googleapis.com/v1beta/models")!)
            request.setValue(key, forHTTPHeaderField: "x-goog-api-key")
        case .openAI:
            request = URLRequest(url: URL(string: "https://api.openai.com/v1/models")!)
            request.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization")
        }
        request.httpMethod = "GET"
        request.timeoutInterval = timeout
        request.cachePolicy = .reloadIgnoringLocalCacheData
        return request
    }

    /// Gemini answers a bad key with 400 (API_KEY_INVALID), OpenAI with 401.
    /// A 429 means the key was accepted and only the quota ran out, so it counts as working (settings 4.2).
    /// The response body is never read.
    static func failure(statusCode: Int) -> AIKeyTestFailure? {
        switch statusCode {
        case 200..<300, 429: return nil
        case 400, 401, 403: return .invalidKey
        default: return .failed
        }
    }
}
