//
//  [NO AC] Spec: specs/home/SCREEN_SPEC.md
//
//  APIKeyAIGenerators.swift
//  MPA_ios
//

import Foundation

// MARK: - Routing

/// Where AI text comes from right now.
enum AIRoute: Sendable {
    /// On-device AI. Not integrated yet, so the stub generators answer.
    case device
    case apiKey(any AIChatClient, AIEngine)
}

/// Lets the generators ask for the current route and report a rejected key, without holding the view model.
struct AIRouting: Sendable {
    var route: @MainActor @Sendable () -> AIRoute
    /// Called when the provider rejects the key (401/403/invalid, or quota). Settings and Home switch to keyError.
    var keyRejected: @MainActor @Sendable () -> Void

    static let device = AIRouting(route: { .device }, keyRejected: {})
}

/// What a prompt may contain about one entry. Photos and captions are never sent.
struct AIJournalSource: Sendable, Equatable {
    var id: UUID
    var day: Date
    var title: String
    var body: String
    var keywords: [String]

    @MainActor
    init(_ journal: Journal) {
        self.init(
            id: journal.id,
            day: journal.day,
            title: journal.title,
            body: journal.body,
            keywords: journal.visibleKeywords.map(\.name)
        )
    }

    init(id: UUID, day: Date, title: String, body: String, keywords: [String]) {
        self.id = id
        self.day = day
        self.title = title
        self.body = body
        self.keywords = keywords
    }
}

/// Finds the entries a text is based on.
typealias AIJournalLookup = @MainActor @Sendable ([UUID]) -> [AIJournalSource]

/// Runs the call and reports a rejected key before passing the error on.
private func reportingKeyRejection<T>(_ routing: AIRouting, _ body: () async throws -> T) async throws -> T {
    do {
        return try await body()
    } catch let error as AIChatError where error.reason == .invalidKey {
        // Only an invalid key changes the connection. Other failures are call results (settings 4).
        await routing.keyRejected()
        throw error
    }
}

// MARK: - Home

/// Sends API key engines to the provider and the rest to the device generator.
/// The key is used only when the caller asked for its engine, so a saved key is not called for an on-device request.
struct RoutedHomeAIGenerator: HomeAIGenerating {
    let routing: AIRouting
    let lookup: AIJournalLookup
    var device: any HomeAIGenerating = StubHomeAIGenerator()
    var now: @Sendable () -> Date = { .now }

    func advice(sourceIDs: [UUID], isShort: Bool, engine: AIEngine) async throws -> AIText {
        guard case .apiKey(let client, let keyEngine) = await routing.route(), keyEngine == engine else {
            return try await device.advice(sourceIDs: sourceIDs, isShort: isShort, engine: engine)
        }
        let sources = await lookup(sourceIDs)
        let text = try await reportingKeyRejection(routing) {
            try await client.chat(AIPrompts.advice(sources: sources, isShort: isShort))
        }
        return AIText(
            text: AIPrompts.clean(text), engine: keyEngine, generatedAt: now(),
            sourceJournalIDs: sources.map(\.id), feedback: nil
        )
    }

    func writingPrompt(engine: AIEngine) async throws -> String {
        guard case .apiKey(let client, let keyEngine) = await routing.route(), keyEngine == engine else {
            return try await device.writingPrompt(engine: engine)
        }
        let text = try await reportingKeyRejection(routing) {
            try await client.chat(AIPrompts.writingPrompt())
        }
        return AIPrompts.clean(text)
    }

    func weeklySummary(sourceIDs: [UUID], engine: AIEngine) async throws -> AIText {
        guard case .apiKey(let client, let keyEngine) = await routing.route(), keyEngine == engine else {
            return try await device.weeklySummary(sourceIDs: sourceIDs, engine: engine)
        }
        let sources = await lookup(sourceIDs)
        let text = try await reportingKeyRejection(routing) {
            try await client.chat(AIPrompts.weeklySummary(sources: sources))
        }
        return AIText(
            text: AIPrompts.clean(text), engine: keyEngine, generatedAt: now(),
            sourceJournalIDs: sources.map(\.id), feedback: nil
        )
    }
}

// MARK: - Journal

struct RoutedJournalCommentGenerator: JournalCommentGenerating {
    let routing: AIRouting
    var device: any JournalCommentGenerating = StubJournalCommentGenerator()
    var now: @Sendable () -> Date = { .now }

    func comment(journalID: UUID, title: String, body: String) async throws -> AIText {
        guard case .apiKey(let client, let engine) = await routing.route() else {
            return try await device.comment(journalID: journalID, title: title, body: body)
        }
        let text = try await reportingKeyRejection(routing) {
            try await client.chat(AIPrompts.comment(title: title, body: body))
        }
        return AIText(
            text: AIPrompts.clean(text), engine: engine, generatedAt: now(),
            sourceJournalIDs: [journalID], feedback: nil
        )
    }
}

struct RoutedJournalKeywordGenerator: JournalKeywordGenerating {
    let routing: AIRouting
    var device: any JournalKeywordGenerating = StubJournalKeywordGenerator()

    func keywords(title: String, body: String) async throws -> [JournalKeyword] {
        guard case .apiKey(let client, _) = await routing.route() else {
            return try await device.keywords(title: title, body: body)
        }
        let text = try await reportingKeyRejection(routing) {
            try await client.chat(AIPrompts.keywords(title: title, body: body))
        }
        return AIPrompts.parseKeywords(text)
    }
}

// MARK: - Prompts

/// The device has no on-device model to shorten entries first, so part of each body is sent
/// (consent sheet: "조언에 꼭 필요할 때만 본문 일부를 보내요").
enum AIPrompts {
    static let sourceBodyLimit = 600
    static let commentBodyLimit = 1_500

    private static let tone = """
    - 한국어 해요체로 써요. 다정하지만 담백하게 써요.
    - 진단, 평가, 훈계는 하지 않아요. 의학·심리 용어를 쓰지 않아요.
    - 일기에 실제로 적힌 내용만 근거로 삼고, 없는 사실을 지어내지 않아요.
    - 따옴표로 감싸거나 목록, 제목, 이모지, 마크다운을 쓰지 않아요. 본문만 출력해요.
    """

    static func advice(sources: [AIJournalSource], isShort: Bool) -> [AIChatMessage] {
        [
            .system("""
            당신은 일기 앱의 '오늘의 조언'을 쓰는 도우미예요. 사용자의 최근 일기를 읽고, 반복되는 주제를 짚은 뒤 오늘 해 볼 만한 작은 행동 하나를 제안해요.
            \(tone)
            - \(isShort ? "1~2문장, 80자 안팎" : "2~3문장, 120자 안팎")으로 써요.
            - 제안은 "~해 보는 건 어때요?"처럼 부드럽게 끝내요.
            예시: 요즘 일기에 ‘끝까지 듣기’가 자주 보여요. 오늘은 대화 하나를 골라, 상대의 말이 끝난 뒤 질문을 하나만 더 건네 보는 건 어때요?
            """),
            .user("최근 일기예요.\n\n" + entries(sources)),
        ]
    }

    static func writingPrompt() -> [AIChatMessage] {
        [
            .system("""
            당신은 일기 앱의 '오늘의 글감'을 쓰는 도우미예요. 오늘 일기를 쓰고 싶게 만드는 질문 하나를 만들어요.
            \(tone)
            - 한 문장, 40자 이내, 물음표로 끝내요.
            예시: 오늘 누군가의 말을 끝까지 들었던 순간이 있었나요?
            """),
            .user("오늘의 글감 질문 하나를 만들어 주세요."),
        ]
    }

    static func weeklySummary(sources: [AIJournalSource]) -> [AIChatMessage] {
        [
            .system("""
            당신은 일기 앱의 '이번 주 요약'을 쓰는 도우미예요. 이번 주 일기들에 공통으로 보이는 흐름과 변화를 관찰해서 정리해요. 조언은 하지 않아요.
            \(tone)
            - 2문장, 120자 안팎으로 써요.
            예시: 네 편의 일기 중 세 편이 ‘듣기’와 ‘걷기’로 하루를 정리했어요. 주 초반보다 문장이 차분해졌어요.
            """),
            .user("이번 주 일기예요.\n\n" + entries(sources)),
        ]
    }

    static let maxKeywords = 5

    static func keywords(title: String, body: String) -> [AIChatMessage] {
        [
            .system("""
            당신은 일기 앱에서 일기 한 편의 키워드를 뽑는 도우미예요. 글쓴이가 이 일기에서 실천하거나 고민한 가치·태도를 나타내는 낱말을 골라요.
            - 1~\(maxKeywords)개, 중요한 것부터 한 줄에 하나씩 써요.
            - 각 키워드는 2~4글자 한국어 명사로 써요.
            - 일기에 실제로 적힌 내용만 근거로 삼아요.
            - 번호, 기호, 설명 없이 키워드만 출력해요.
            예시:
            경청
            솔직함
            """),
            .user("""
            제목: \(title.isEmpty ? "(없음)" : title)
            본문:
            \(excerpt(body, limit: commentBodyLimit))
            """),
        ]
    }

    /// One keyword per line (commas also accepted). Drops numbering, bullets, "#" and quotes, and duplicates.
    static func parseKeywords(_ text: String) -> [JournalKeyword] {
        let junk = CharacterSet(charactersIn: "#-*•·\"'“”‘’`.)").union(.whitespaces).union(.decimalDigits)
        var names: [String] = []
        for piece in text.components(separatedBy: CharacterSet(charactersIn: "\n,")) {
            let name = piece.trimmingCharacters(in: junk)
            if !name.isEmpty, !names.contains(name) { names.append(name) }
        }
        return names.prefix(maxKeywords).enumerated().map { index, name in
            JournalKeyword(name: name, source: .ai, influence: 1 - Double(index) * 0.15)
        }
    }

    static func comment(title: String, body: String) -> [AIChatMessage] {
        [
            .system("""
            당신은 일기 앱의 'AI 한마디'를 쓰는 도우미예요. 일기 한 편을 읽고, 글쓴이가 한 선택이나 마음을 한 문장으로 알아봐 주고, 다음에 해 볼 작은 행동을 한 문장으로 제안해요.
            \(tone)
            - 2문장, 100자 안팎으로 써요.
            예시: 듣는 쪽을 택하자 문제의 진짜 모양이 보였네요. 다음 회의에는 첫 질문 하나를 미리 적어 가 보는 건 어때요?
            """),
            .user("""
            제목: \(title.isEmpty ? "(없음)" : title)
            본문:
            \(excerpt(body, limit: commentBodyLimit))
            """),
        ]
    }

    /// Oldest first, so the model reads them in the order they were written.
    static func entries(_ sources: [AIJournalSource]) -> String {
        sources.sorted { $0.day < $1.day }.map { source in
            var lines = ["[\(dayText(source.day))] \(source.title.isEmpty ? "(제목 없음)" : source.title)"]
            if !source.keywords.isEmpty { lines.append("키워드: \(source.keywords.joined(separator: ", "))") }
            lines.append(excerpt(source.body, limit: sourceBodyLimit))
            return lines.joined(separator: "\n")
        }.joined(separator: "\n\n")
    }

    static func excerpt(_ text: String, limit: Int) -> String {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.count > limit ? String(trimmed.prefix(limit)) + "…" : trimmed
    }

    /// Drops surrounding whitespace and quotes the model sometimes adds.
    static func clean(_ text: String) -> String {
        var result = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let quotes: [(Character, Character)] = [("\"", "\""), ("“", "”"), ("‘", "’"), ("'", "'")]
        for (open, close) in quotes where result.count >= 2 && result.first == open && result.last == close {
            result = String(result.dropFirst().dropLast()).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return result
    }

    private static func dayText(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ko_KR")
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.dateFormat = "M월 d일 EEEE"
        return formatter.string(from: date)
    }
}
