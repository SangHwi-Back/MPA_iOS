//
//  [NO AC]
//
//  AIChatClient.swift
//  MPA_ios
//

import Foundation

/// One turn of a conversation, in the shape of Ollama's /api/chat.
struct AIChatMessage: Equatable, Sendable {
    enum Role: String, Sendable {
        case system, user, assistant
    }

    var role: Role
    var content: String

    static func system(_ content: String) -> AIChatMessage { AIChatMessage(role: .system, content: content) }
    static func user(_ content: String) -> AIChatMessage { AIChatMessage(role: .user, content: content) }
    static func assistant(_ content: String) -> AIChatMessage { AIChatMessage(role: .assistant, content: content) }
}

enum AIChatError: Error, Equatable {
    /// 401/403, or Gemini's 400 API_KEY_INVALID. The connection should become `keyError`.
    case invalidKey(body: String)
    /// `retryDelay` is in seconds. Both are nil when the provider does not send them.
    case quotaExceeded(referenceURL: URL?, retryDelay: TimeInterval?)
    case offline
    /// The provider refused to answer for safety reasons.
    case blocked(body: String)
    /// Server error, bad request, or a response without text.
    case failed(body: String)

    /// The kind of failure, without the details of one response.
    enum Reason: Equatable, Sendable {
        case invalidKey, quotaExceeded, offline, blocked, failed
    }

    var reason: Reason {
        switch self {
        case .invalidKey: return .invalidKey
        case .quotaExceeded: return .quotaExceeded
        case .offline: return .offline
        case .blocked: return .blocked
        case .failed: return .failed
        }
    }
}

/// Sends a conversation and returns the reply text. Not streamed.
protocol AIChatClient: Sendable {
    func chat(_ messages: [AIChatMessage]) async throws -> String
}

extension AIProvider {
    /// Model names change often. Check the provider's model list before release.
    var defaultChatModel: String {
        switch self {
        case .gemini: return "gemini-3.8-flash"
        case .openAI: return "gpt-5.4-mini"
        }
    }

    func chatClient(key: String, session: URLSession = .shared) -> any AIChatClient {
        switch self {
        case .gemini: return GeminiChatClient(key: key, model: defaultChatModel, session: session)
        case .openAI: return OpenAIChatClient(key: key, model: defaultChatModel, session: session)
        }
    }
}

// MARK: - HTTP

/// Sends the request, retrying once after 429 or 5xx, and maps the status to `AIChatError`.
struct AIChatTransport: Sendable {
    var session: URLSession = .shared
    var timeout: TimeInterval = 60
    var retryDelay: Duration = .seconds(1)

    func send(_ request: URLRequest) async throws -> Data {
        var request = request
        request.timeoutInterval = timeout
        switch try await sendOnce(request) {
        case .success(let data):
            return data
        case .failure(let error, retryable: false):
            throw error
        case .failure(_, retryable: true):
            try await Task.sleep(for: retryDelay)
            switch try await sendOnce(request) {
            case .success(let data): return data
            case .failure(let error, _): throw error
            }
        }
    }

    private enum Outcome {
        case success(Data)
        case failure(AIChatError, retryable: Bool)
    }

    private func sendOnce(_ request: URLRequest) async throws -> Outcome {
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            try Task.checkCancellation()
            return .failure(.offline, retryable: false)
        }
        let body = String(decoding: data, as: UTF8.self)
        guard let http = response as? HTTPURLResponse else { return .failure(.failed(body: body), retryable: false) }
        switch http.statusCode {
        case 200..<300: return .success(data)
        case 401, 403: return .failure(.invalidKey(body: body), retryable: false)
        case 400 where body.contains("API_KEY_INVALID"):
            return .failure(.invalidKey(body: body), retryable: false)
        case 429:
            return .failure(quotaExceeded(data, retryAfter: http.value(forHTTPHeaderField: "Retry-After")), retryable: true)
        case 500...: return .failure(.failed(body: body), retryable: true)
        default: return .failure(.failed(body: body), retryable: false)
        }
    }

    /// Gemini puts the help link and the wait in `error.details`. Other providers only send `Retry-After`.
    private func quotaExceeded(_ data: Data, retryAfter: String?) -> AIChatError {
        let details = (try? JSONDecoder().decode(QuotaResponse.self, from: data))?.error?.details ?? []
        var referenceURL: URL?
        var retryDelay = retryAfter.flatMap { TimeInterval($0) }
        for detail in details {
            switch detail.type?.split(separator: ".").last {
            case "Help":
                referenceURL = detail.links?.first?.url.flatMap { URL(string: $0) }
            case "RetryInfo":
                // "31690s"
                let text = detail.retryDelay ?? ""
                retryDelay = TimeInterval(text.hasSuffix("s") ? String(text.dropLast()) : text) ?? retryDelay
            default:
                break
            }
        }
        return .quotaExceeded(referenceURL: referenceURL, retryDelay: retryDelay)
    }

    private struct QuotaResponse: Decodable {
        struct Failure: Decodable {
            var details: [Detail]?
        }
        struct Detail: Decodable {
            struct Link: Decodable {
                var url: String?
            }
            var type: String?
            var links: [Link]?
            var retryDelay: String?

            enum CodingKeys: String, CodingKey {
                case type = "@type"
                case links, retryDelay
            }
        }
        var error: Failure?
    }
}

// MARK: - Gemini

/// `POST /v1beta/models/{model}:generateContent`.
/// System messages go to `systemInstruction`, and assistant turns use the role `model`.
struct GeminiChatClient: AIChatClient {
    let key: String
    let model: String
    var transport: AIChatTransport

    init(key: String, model: String, session: URLSession = .shared, retryDelay: Duration = .seconds(1)) {
        self.key = key
        self.model = model
        self.transport = AIChatTransport(session: session, retryDelay: retryDelay)
    }

    func chat(_ messages: [AIChatMessage]) async throws -> String {
        let data = try await transport.send(try request(messages))
        let body = String(decoding: data, as: UTF8.self)
        guard let response = try? JSONDecoder().decode(Response.self, from: data) else { throw AIChatError.failed(body: body) }
        if response.promptFeedback?.blockReason != nil { throw AIChatError.blocked(body: body) }
        guard let candidate = response.candidates?.first else { throw AIChatError.failed(body: body) }
        if candidate.finishReason == "SAFETY" { throw AIChatError.blocked(body: body) }
        let text = (candidate.content?.parts ?? []).compactMap(\.text).joined()
        guard !text.isEmpty else { throw AIChatError.failed(body: body) }
        return text
    }

    func request(_ messages: [AIChatMessage]) throws -> URLRequest {
        let url = URL(string: "https://generativelanguage.googleapis.com/v1beta/models/\(model):generateContent")!
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue(key, forHTTPHeaderField: "x-goog-api-key")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")

        let system = messages.filter { $0.role == .system }.map(\.content)
        let body = Body(
            systemInstruction: system.isEmpty ? nil : Content(role: nil, parts: [Part(text: system.joined(separator: "\n\n"))]),
            contents: messages.filter { $0.role != .system }.map {
                Content(role: $0.role == .assistant ? "model" : "user", parts: [Part(text: $0.content)])
            }
        )
        request.httpBody = try JSONEncoder().encode(body)
        return request
    }

    struct Body: Codable, Equatable {
        var systemInstruction: Content?
        var contents: [Content]
    }

    struct Content: Codable, Equatable {
        var role: String?
        var parts: [Part]
    }

    struct Part: Codable, Equatable {
        var text: String?
    }

    private struct Response: Decodable {
        struct Candidate: Decodable {
            var content: Content?
            var finishReason: String?
        }
        struct Feedback: Decodable {
            var blockReason: String?
        }
        var candidates: [Candidate]?
        var promptFeedback: Feedback?
    }
}

// MARK: - OpenAI

/// `POST /v1/chat/completions`. Same message shape as Ollama.
struct OpenAIChatClient: AIChatClient {
    let key: String
    let model: String
    var transport: AIChatTransport

    init(key: String, model: String, session: URLSession = .shared, retryDelay: Duration = .seconds(1)) {
        self.key = key
        self.model = model
        self.transport = AIChatTransport(session: session, retryDelay: retryDelay)
    }

    func chat(_ messages: [AIChatMessage]) async throws -> String {
        let data = try await transport.send(try request(messages))
        let body = String(decoding: data, as: UTF8.self)
        guard let response = try? JSONDecoder().decode(Response.self, from: data),
              let choice = response.choices.first else { throw AIChatError.failed(body: body) }
        if choice.finishReason == "content_filter" || choice.message.refusal != nil { throw AIChatError.blocked(body: body) }
        guard let text = choice.message.content, !text.isEmpty else { throw AIChatError.failed(body: body) }
        return text
    }

    func request(_ messages: [AIChatMessage]) throws -> URLRequest {
        var request = URLRequest(url: URL(string: "https://api.openai.com/v1/chat/completions")!)
        request.httpMethod = "POST"
        request.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let body = Body(model: model, messages: messages.map { Message(role: $0.role.rawValue, content: $0.content) })
        request.httpBody = try JSONEncoder().encode(body)
        return request
    }

    struct Body: Codable, Equatable {
        var model: String
        var messages: [Message]
    }

    struct Message: Codable, Equatable {
        var role: String
        var content: String
    }

    private struct Response: Decodable {
        struct Choice: Decodable {
            struct Reply: Decodable {
                var content: String?
                var refusal: String?
            }
            var message: Reply
            var finishReason: String?

            enum CodingKeys: String, CodingKey {
                case message
                case finishReason = "finish_reason"
            }
        }
        var choices: [Choice]
    }
}
