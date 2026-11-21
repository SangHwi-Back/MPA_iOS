//
//
//  [NO AC] Spec: specs/settings/SCREEN_SPEC.md
//
//  HTTPAIKeyTesterTests.swift
//  MPA_iosTests
//

import XCTest
@testable import MPA_ios

private final class StubURLProtocol: URLProtocol {
    nonisolated(unsafe) static var handler: ((URLRequest) throws -> (HTTPURLResponse, Data))?
    nonisolated(unsafe) static var lastRequest: URLRequest?

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        Self.lastRequest = request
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
}

final class HTTPAIKeyTesterTests: XCTestCase {
    private var sut: HTTPAIKeyTester!

    override func setUp() {
        let config = URLSessionConfiguration.ephemeral
        config.protocolClasses = [StubURLProtocol.self]
        sut = HTTPAIKeyTester(session: URLSession(configuration: config))
    }

    override func tearDown() {
        StubURLProtocol.handler = nil
        StubURLProtocol.lastRequest = nil
    }

    private func respond(_ statusCode: Int) {
        StubURLProtocol.handler = { request in
            (HTTPURLResponse(url: request.url!, statusCode: statusCode, httpVersion: nil, headerFields: nil)!, Data())
        }
    }

    func testGeminiRequestUsesModelsEndpointAndKeyHeader() async {
        respond(200)
        let result = await sut.test(key: "AIzaTEST", provider: .gemini)
        XCTAssertNil(result)
        let request = StubURLProtocol.lastRequest
        XCTAssertEqual(request?.url?.absoluteString, "https://generativelanguage.googleapis.com/v1beta/models")
        XCTAssertEqual(request?.httpMethod, "GET")
        XCTAssertEqual(request?.value(forHTTPHeaderField: "x-goog-api-key"), "AIzaTEST")
        XCTAssertNil(request?.value(forHTTPHeaderField: "Authorization"))
    }

    func testOpenAIRequestUsesModelsEndpointAndBearerHeader() async {
        respond(200)
        let result = await sut.test(key: "sk-TEST", provider: .openAI)
        XCTAssertNil(result)
        let request = StubURLProtocol.lastRequest
        XCTAssertEqual(request?.url?.absoluteString, "https://api.openai.com/v1/models")
        XCTAssertEqual(request?.httpMethod, "GET")
        XCTAssertEqual(request?.value(forHTTPHeaderField: "Authorization"), "Bearer sk-TEST")
        XCTAssertNil(request?.value(forHTTPHeaderField: "x-goog-api-key"))
    }

    func testInvalidKeyStatuses() async {
        for status in [400, 401, 403] {
            respond(status)
            let result = await sut.test(key: "AIzaTEST", provider: .gemini)
            XCTAssertEqual(result, .invalidKey, "status \(status)")
        }
    }

    func testRateLimitIsQuotaExceeded() async {
        respond(429)
        let result = await sut.test(key: "AIzaTEST", provider: .gemini)
        XCTAssertEqual(result, .quotaExceeded)
    }

    func testServerErrorIsOffline() async {
        for status in [500, 503] {
            respond(status)
            let result = await sut.test(key: "AIzaTEST", provider: .gemini)
            XCTAssertEqual(result, .offline, "status \(status)")
        }
    }

    func testNetworkErrorIsOffline() async {
        StubURLProtocol.handler = { _ in throw URLError(.notConnectedToInternet) }
        let result = await sut.test(key: "AIzaTEST", provider: .gemini)
        XCTAssertEqual(result, .offline)
    }
}
