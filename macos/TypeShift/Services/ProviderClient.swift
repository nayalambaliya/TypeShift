import Foundation

nonisolated struct ProviderPreset: Identifiable, Hashable, Sendable {
    let id: String
    let name: String
    let endpoint: String
    let model: String
    let keyHint: String
    let keyURL: String
    let needsKey: Bool
    let editableEndpoint: Bool
    let tagline: String
}

extension ProviderCatalog {
    static func preset(id: String) -> ProviderPreset {
        all.first { $0.id == id } ?? all[0]
    }
}

/// Resolved settings for one request.
nonisolated struct ProviderConfig: Sendable, Equatable {
    let providerName: String
    let endpoint: String
    let model: String
    let apiKey: String
    let needsKey: Bool
    let temperature: Double

    /// Human-readable reason the provider can't be used yet, or nil when ready.
    var missingRequirement: String? {
        if needsKey && apiKey.isEmpty { return "Add your \(providerName) API key" }
        if URL(string: endpoint)?.scheme == nil { return "Set a server URL for \(providerName)" }
        if model.isEmpty { return "Choose a model for \(providerName)" }
        return nil
    }
}

nonisolated enum ProviderError: LocalizedError, Equatable, Sendable {
    case notConfigured(String)
    case invalidEndpoint
    case unauthorized
    case rateLimited
    case server(status: Int, message: String?)
    case timeout
    case offline
    case network(String)
    case emptyResponse
    case decoding

    var errorDescription: String? {
        switch self {
        case .notConfigured(let reason): reason
        case .invalidEndpoint: "The server URL isn't valid"
        case .unauthorized: "API key was rejected"
        case .rateLimited: "Rate limited — try again in a moment"
        case .server(let status, let message): message.map { "Server error \(status): \($0)" } ?? "Server error \(status)"
        case .timeout: "The request timed out"
        case .offline: "You're offline"
        case .network(let message): message
        case .emptyResponse: "The model returned an empty response"
        case .decoding: "Unexpected response from the server"
        }
    }

    /// Short form for tight spaces (HUD).
    var shortDescription: String {
        switch self {
        case .notConfigured: "Set up a provider first"
        case .unauthorized: "API key rejected"
        case .rateLimited: "Rate limited"
        case .timeout: "Timed out"
        case .offline: "Offline"
        case .server(let status, _): "Server error \(status)"
        default: errorDescription ?? "Something went wrong"
        }
    }
}

/// OpenAI-compatible `/chat/completions` client. Every supported provider speaks this schema.
nonisolated struct ProviderClient: Sendable {
    var session: URLSession = .shared

    func complete(system: String, user: String, config: ProviderConfig) async throws -> String {
        if let reason = config.missingRequirement { throw ProviderError.notConfigured(reason) }
        guard let url = URL(string: config.endpoint), url.scheme?.hasPrefix("http") == true else {
            throw ProviderError.invalidEndpoint
        }

        var request = URLRequest(url: url, timeoutInterval: ProviderCatalog.requestTimeout)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if !config.apiKey.isEmpty {
            request.setValue("Bearer \(config.apiKey)", forHTTPHeaderField: "Authorization")
        }
        let body: [String: Any] = [
            "model": config.model,
            "temperature": config.temperature,
            "messages": [
                ["role": "system", "content": system],
                ["role": "user", "content": user],
            ],
        ]
        request.httpBody = try JSONSerialization.data(withJSONObject: body)

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch let error as URLError {
            throw Self.map(error)
        }

        guard let http = response as? HTTPURLResponse else { throw ProviderError.decoding }
        switch http.statusCode {
        case 200..<300: break
        case 401, 403: throw ProviderError.unauthorized
        case 429: throw ProviderError.rateLimited
        default: throw ProviderError.server(status: http.statusCode, message: Self.errorMessage(from: data))
        }

        guard
            let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
            let choices = json["choices"] as? [[String: Any]],
            let message = choices.first?["message"] as? [String: Any],
            let content = message["content"] as? String
        else { throw ProviderError.decoding }

        let trimmed = content.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw ProviderError.emptyResponse }
        return trimmed
    }

    /// Sends a tiny request to verify key/endpoint/model. Returns round-trip time.
    func testConnection(config: ProviderConfig) async throws -> Duration {
        let clock = ContinuousClock()
        let start = clock.now
        _ = try await complete(system: "Reply with the single word: OK", user: "ping", config: config)
        return clock.now - start
    }

    private static func map(_ error: URLError) -> ProviderError {
        switch error.code {
        case .timedOut: .timeout
        case .notConnectedToInternet, .networkConnectionLost, .dataNotAllowed: .offline
        case .cannotFindHost, .cannotConnectToHost, .dnsLookupFailed: .network("Can't reach the server")
        case .unsupportedURL, .badURL: .invalidEndpoint
        default: .network(error.localizedDescription)
        }
    }

    private static func errorMessage(from data: Data) -> String? {
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        if let err = json["error"] as? [String: Any], let msg = err["message"] as? String { return String(msg.prefix(160)) }
        if let msg = json["error"] as? String { return String(msg.prefix(160)) }
        if let msg = json["message"] as? String { return String(msg.prefix(160)) }
        return nil
    }
}

/// Builds prompts from a request and runs them against the active provider.
nonisolated struct TransformService: Sendable {
    var client = ProviderClient()

    func run(_ request: TransformRequest, text: String, config: ProviderConfig) async throws -> String {
        let system = PromptBuilder.systemPrompt(instruction: request.instruction)
        let raw = try await client.complete(system: system, user: text, config: config)
        let cleaned = PromptBuilder.cleanOutput(raw, input: text)
        guard !cleaned.isEmpty else { throw ProviderError.emptyResponse }
        return cleaned
    }
}
