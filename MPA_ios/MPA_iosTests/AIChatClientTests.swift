//
//
//  [NO AC]
//
//  AIChatClientTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private final class ChatStubURLProtocol: URLProtocol {
    nonisolated(unsafe) static var handler: ((URLRequest) throws -> (HTTPURLResponse, Data))?
    nonisolated(unsafe) static var lastRequest: URLRequest?
    nonisolated(unsafe) static var lastBody: Data?
    nonisolated(unsafe) static var requestCount = 0

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        Self.lastRequest = request
        Self.lastBody = request.httpBody ?? Self.readBody(from: request.httpBodyStream)
        Self.requestCount += 1
        do {
            guard let handler = Self.handler else { throw URLError(.unknown) }
            let (response, data) = try handler(request)
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: data)
            client?.urlProtocolDidFinishLoading(self)
        } catch {
            client?.urlProtocol(self, didFailWithError: error)
        }
    }

    override func stopLoading() {}

    /// URLSession moves the body into a stream before it reaches the protocol.
    private static func readBody(from stream: InputStream?) -> Data? {
        guard let stream else { return nil }
        stream.open()
        defer { stream.close() }
        var data = Data()
        var buffer = [UInt8](repeating: 0, count: 4096)
        while stream.hasBytesAvailable {
            let read = stream.read(&buffer, maxLength: buffer.count)
            if read <= 0 { break }
            data.append(buffer, count: read)
        }
        return data
    }
}

final class AIChatClientTests: XCTestCase {
    private var session: URLSession!

    private let openAIReply = #"{"choices":[{"message":{"content":"ok"},"finish_reason":"stop"}]}"#

    override func setUp() {
        let config = URLSessionConfiguration.ephemeral
        config.protocolClasses = [ChatStubURLProtocol.self]
        session = URLSession(configuration: config)
    }

    override func tearDown() {
        ChatStubURLProtocol.handler = nil
        ChatStubURLProtocol.lastRequest = nil
        ChatStubURLProtocol.lastBody = nil
        ChatStubURLProtocol.requestCount = 0
    }

    private func respond(_ status: Int, _ json: String) {
        ChatStubURLProtocol.handler = { request in
            (HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!, Data(json.utf8))
        }
    }

    private func gemini() -> GeminiChatClient {
        GeminiChatClient(key: "AIzaTEST", model: "gemini-test", session: session, retryDelay: .zero)
    }

    private func openAI() -> OpenAIChatClient {
        OpenAIChatClient(key: "sk-TEST", model: "gpt-test", session: session, retryDelay: .zero)
    }

    private func assertThrows(_ expected: AIChatError.Reason, _ body: () async throws -> String) async {
        do {
            _ = try await body()
            XCTFail("Expected \(expected)")
        } catch {
            XCTAssertEqual((error as? AIChatError)?.reason, expected)
        }
    }

    // MARK: - Gemini

    func testGeminiRequestAndReply() async throws {
        respond(200, #"{"candidates":[{"content":{"parts":[{"text":"A"},{"text":"B"}]},"finishReason":"STOP"}]}"#)
        let reply = try await gemini().chat([.system("sys"), .user("hi"), .assistant("hello"), .user("again")])

        XCTAssertEqual(reply, "AB")
        let request = ChatStubURLProtocol.lastRequest
        XCTAssertEqual(request?.url?.absoluteString, "https://generativelanguage.googleapis.com/v1beta/models/gemini-test:generateContent")
        XCTAssertEqual(request?.httpMethod, "POST")
        XCTAssertEqual(request?.value(forHTTPHeaderField: "x-goog-api-key"), "AIzaTEST")
        let body = try JSONDecoder().decode(GeminiChatClient.Body.self, from: ChatStubURLProtocol.lastBody ?? Data())
        XCTAssertEqual(body, GeminiChatClient.Body(
            systemInstruction: .init(role: nil, parts: [.init(text: "sys")]),
            contents: [
                .init(role: "user", parts: [.init(text: "hi")]),
                .init(role: "model", parts: [.init(text: "hello")]),
                .init(role: "user", parts: [.init(text: "again")]),
            ]
        ))
    }

    func testGeminiSafetyIsBlocked() async {
        respond(200, #"{"candidates":[{"finishReason":"SAFETY"}]}"#)
        await assertThrows(.blocked) { try await self.gemini().chat([.user("hi")]) }
    }

    func testGeminiInvalidKeyOn400() async {
        respond(400, #"{"error":{"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}"#)
        await assertThrows(.invalidKey) { try await self.gemini().chat([.user("hi")]) }
        XCTAssertEqual(ChatStubURLProtocol.requestCount, 1)
    }

    // MARK: - OpenAI

    func testOpenAIRequestAndReply() async throws {
        respond(200, openAIReply)
        let reply = try await openAI().chat([.system("sys"), .user("hi")])

        XCTAssertEqual(reply, "ok")
        let request = ChatStubURLProtocol.lastRequest
        XCTAssertEqual(request?.url?.absoluteString, "https://api.openai.com/v1/chat/completions")
        XCTAssertEqual(request?.httpMethod, "POST")
        XCTAssertEqual(request?.value(forHTTPHeaderField: "Authorization"), "Bearer sk-TEST")
        let body = try JSONDecoder().decode(OpenAIChatClient.Body.self, from: ChatStubURLProtocol.lastBody ?? Data())
        XCTAssertEqual(body, OpenAIChatClient.Body(model: "gpt-test", messages: [
            .init(role: "system", content: "sys"),
            .init(role: "user", content: "hi"),
        ]))
    }

    func testOpenAIInvalidKeyOn401() async {
        respond(401, #"{"error":{"message":"Incorrect API key"}}"#)
        await assertThrows(.invalidKey) { try await self.openAI().chat([.user("hi")]) }
        XCTAssertEqual(ChatStubURLProtocol.requestCount, 1)
    }

    // MARK: - Retry and errors

    func testRateLimitRetriesOnceThenSucceeds() async throws {
        let reply = openAIReply
        ChatStubURLProtocol.handler = { request in
            let status = ChatStubURLProtocol.requestCount == 1 ? 429 : 200
            return (HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!, Data(reply.utf8))
        }
        let result = try await openAI().chat([.user("hi")])

        XCTAssertEqual(result, "ok")
        XCTAssertEqual(ChatStubURLProtocol.requestCount, 2)
    }

    func testServerErrorFailsAfterOneRetry() async {
        respond(500, "")
        await assertThrows(.failed) { try await self.openAI().chat([.user("hi")]) }
        XCTAssertEqual(ChatStubURLProtocol.requestCount, 2)
    }

    func testOtherClientErrorFailsWithoutRetry() async {
        respond(404, #"{"error":{"message":"Not found"}}"#)
        await assertThrows(.failed) { try await self.openAI().chat([.user("hi")]) }
        XCTAssertEqual(ChatStubURLProtocol.requestCount, 1)
    }

    func testNetworkErrorIsOffline() async {
        ChatStubURLProtocol.handler = { _ in throw URLError(.notConnectedToInternet) }
        await assertThrows(.offline) { try await self.openAI().chat([.user("hi")]) }
    }
}
