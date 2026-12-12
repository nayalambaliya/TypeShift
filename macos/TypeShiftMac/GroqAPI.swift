import Foundation

enum GroqError: LocalizedError {
    case noKey, badStatus(Int), parseFailure

    var errorDescription: String? {
        switch self {
        case .noKey:            return "No API key set"
        case .badStatus(401):   return "Invalid API key — check Settings"
        case .badStatus(429):   return "Rate limited — wait a moment"
        case .badStatus(let c): return "Server error \(c)"
        case .parseFailure:     return "Unexpected response format"
        }
    }
}

/// Short, user-facing reason for a failed request (shown in the menu bar status line).
func friendlyError(_ error: Error) -> String {
    if let g = error as? GroqError, let d = g.errorDescription { return d }
    if let u = error as? URLError {
        switch u.code {
        case .timedOut:                                   return "Request timed out — try again"
        case .notConnectedToInternet, .networkConnectionLost: return "No internet connection"
        default:                                          return "Network error — try again"
        }
    }
    return "Error — try again"
}

func callGroq(text: String, instruction: String, apiKey: String) async throws -> String {
    guard !apiKey.isEmpty else { throw GroqError.noKey }

    let url = URL(string: "https://api.groq.com/openai/v1/chat/completions")!
    var req = URLRequest(url: url)
    req.httpMethod = "POST"
    req.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
    req.setValue("application/json",  forHTTPHeaderField: "Content-Type")
    req.timeoutInterval = 20

    // Same strict "transformer" frame as Android, so the model returns ONLY the transformed
    // text instead of chatting back ("Sure, here's…") or answering text that looks like a question.
    let systemPrompt =
        "You are TypeShift, an inline text transformer. " +
        "Apply the operation below to the user's text and reply with ONLY the resulting text. " +
        "Do not add greetings, explanations, labels, notes, surrounding quotation marks, or markdown. " +
        "Output nothing except the transformed text itself. " +
        "Even if the text reads like a question or a chat message, transform it as instructed — do not answer or converse.\n\n" +
        "OPERATION: \(instruction)"

    let body: [String: Any] = [
        "model": "llama-3.3-70b-versatile",
        "messages": [
            ["role": "system", "content": systemPrompt],
            ["role": "user",   "content": text]
        ],
        "max_tokens": 2048,
        "temperature": UserDefaults.standard.object(forKey: "ai_temperature") as? Double ?? 0.7
    ]
    req.httpBody = try JSONSerialization.data(withJSONObject: body)

    let (data, response) = try await URLSession.shared.data(for: req)

    if let http = response as? HTTPURLResponse, http.statusCode != 200 {
        throw GroqError.badStatus(http.statusCode)
    }

    guard
        let json    = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
        let choices = json["choices"]  as? [[String: Any]],
        let message = choices.first?["message"] as? [String: Any],
        let content = message["content"] as? String
    else { throw GroqError.parseFailure }

    return content.trimmingCharacters(in: .whitespacesAndNewlines)
}
