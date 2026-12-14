import Foundation
import Testing
@testable import TypeShift

@Suite("Trigger parser")
struct TriggerParserTests {
    let parser = TriggerParser(commands: CommandCatalog.builtins)

    private func command(_ match: TriggerMatch?) -> String? {
        guard case .transform(let r)? = match?.action else { return nil }
        return r.commandID
    }

    @Test func matchesTrailingTrigger() throws {
        let m = try #require(parser.match(in: "helo wrld ?fix", scope: .field))
        #expect(command(m) == "fix")
        #expect(m.body == "helo wrld")
        #expect(m.replaceRange == NSRange(location: 0, length: 14))
        #expect(m.replacedText == "helo wrld ?fix")
    }

    @Test func toleratesTrailingWhitespace() throws {
        let m = try #require(parser.match(in: "hello ?formal  \n", scope: .field))
        #expect(command(m) == "formal")
        #expect(m.body == "hello")
        #expect(m.replaceRange.length == ("hello ?formal  \n" as NSString).length)
    }

    @Test func isCaseInsensitive() {
        #expect(command(parser.match(in: "hello ?FIX", scope: .field)) == "fix")
    }

    @Test func ignoresUnknownTriggersAndQuestions() {
        #expect(parser.match(in: "is this ok?", scope: .field) == nil)
        #expect(parser.match(in: "hello ?nope", scope: .field) == nil)
        #expect(parser.match(in: "?fix", scope: .field) == nil)          // nothing to transform
        #expect(parser.match(in: "fix this ?fix later", scope: .field) == nil) // not the last token
    }

    @Test func paragraphScopeStopsAtBlankLine() throws {
        let text = "First paragraph stays.\n\nsecond one has erors ?fix"
        let m = try #require(parser.match(in: text, scope: .paragraph))
        #expect(m.body == "second one has erors")
        #expect((text as NSString).substring(with: m.replaceRange) == "second one has erors ?fix")

        let whole = try #require(parser.match(in: text, scope: .field))
        #expect(whole.body.hasPrefix("First paragraph"))
    }

    @Test func singleNewlineIsNotAParagraphBreak() throws {
        let m = try #require(parser.match(in: "line one\nline two ?fix", scope: .paragraph))
        #expect(m.body == "line one\nline two")
    }

    @Test func rangesAreUTF16() throws {
        let text = "👋🏽 héllo ?fix"
        let m = try #require(parser.match(in: text, scope: .field))
        #expect(m.replaceRange.length == (text as NSString).length)
        #expect((text as NSString).substring(with: m.bodyRange) == "👋🏽 héllo")
    }

    @Test func undo() throws {
        let m = try #require(parser.match(in: "Some text ?undo", scope: .paragraph))
        #expect(m.action == .undo)
        #expect(m.replacedText == "?undo")
    }

    @Test func translate() throws {
        let m = try #require(parser.match(in: "good morning ?translate:fr", scope: .field))
        guard case .transform(let r) = m.action else { Issue.record("expected transform"); return }
        #expect(r.commandID == "translate")
        #expect(r.title == "Translate to French")
        #expect(m.body == "good morning")
        #expect(parser.match(in: "x ?translate:", scope: .field) == nil)
        #expect(parser.match(in: "x ?translate:1", scope: .field) == nil)
    }

    @Test func customCommands() throws {
        let custom = Command(custom: CustomCommandRecord(trigger: "?pirate", name: "Pirate", prompt: "Talk like a pirate"))
        let p = TriggerParser(commands: CommandCatalog.builtins + [custom])
        #expect(command(p.match(in: "hello there ?pirate", scope: .field)) == custom.id)
    }

    @Test func everyBuiltinTriggerMatches() {
        for c in CommandCatalog.builtins {
            #expect(command(parser.match(in: "some text \(c.trigger)", scope: .field)) == c.id, "\(c.trigger)")
        }
    }
}

@Suite("Trigger validation")
struct TriggerValidationTests {
    @Test func normalizes() {
        #expect(TriggerValidation.validate(" Pirate ", existing: [], editingID: nil) == .valid("?pirate"))
        #expect(TriggerValidation.validate("?ok-2", existing: [], editingID: nil) == .valid("?ok-2"))
    }

    @Test func rejects() {
        #expect(TriggerValidation.validate("?a", existing: [], editingID: nil) != .valid("?a"))
        #expect(TriggerValidation.validate("?no spaces", existing: [], editingID: nil) != .valid("?no spaces"))
        #expect(TriggerValidation.validate("?undo", existing: [], editingID: nil) != .valid("?undo"))
        #expect(TriggerValidation.validate("?fix", existing: CommandCatalog.builtins, editingID: nil) != .valid("?fix"))
    }

    @Test func allowsKeepingOwnTrigger() {
        let record = CustomCommandRecord(trigger: "?mine", name: "Mine", prompt: "x")
        let existing = [Command(custom: record)]
        #expect(TriggerValidation.validate("?mine", existing: existing, editingID: record.id) == .valid("?mine"))
    }
}

@Suite("Prompt builder")
struct PromptBuilderTests {
    @Test func systemPromptEmbedsInstruction() {
        let p = PromptBuilder.systemPrompt(instruction: "Fix grammar.")
        #expect(p.contains("Fix grammar."))
        #expect(!p.contains("{instruction}"))
    }

    @Test func languageNames() {
        #expect(PromptBuilder.languageName(for: "fr") == "French")
        #expect(PromptBuilder.languageName(for: "hindi") == "Hindi")
        #expect(PromptBuilder.languageName(for: "pt-br").hasPrefix("Portuguese"))
    }

    @Test func cleansWrapping() {
        #expect(PromptBuilder.cleanOutput("```\nHello.\n```", input: "hello") == "Hello.")
        #expect(PromptBuilder.cleanOutput("```text\nHello.\n```", input: "hello") == "Hello.")
        #expect(PromptBuilder.cleanOutput("Here's the corrected text:\nHello.", input: "helo") == "Hello.")
        #expect(PromptBuilder.cleanOutput("\"Hello.\"", input: "helo") == "Hello.")
        #expect(PromptBuilder.cleanOutput("\"Hello.\"", input: "\"helo\"") == "\"Hello.\"")
        #expect(PromptBuilder.cleanOutput("  Plain answer \n", input: "x") == "Plain answer")
    }
}

@Suite("Catalog")
struct CatalogTests {
    @Test func triggersAreUniqueAndWellFormed() {
        let triggers = CommandCatalog.builtins.map(\.trigger)
        #expect(Set(triggers).count == triggers.count)
        for t in triggers { #expect(t.hasPrefix("?") && t == t.lowercased(), "\(t)") }
    }

    @Test func legacyTriggersPreserved() {
        let triggers = Set(CommandCatalog.builtins.map(\.trigger))
        for t in ["?fix", "?improve", "?formal", "?casual", "?shorter", "?longer", "?emoji", "?reply", "?tweet", "?bullet", "?hinglish"] {
            #expect(triggers.contains(t), "\(t)")
        }
    }

    @Test func providersAreValid() {
        #expect(ProviderCatalog.all.contains { $0.id == ProviderCatalog.defaultProviderID })
        for p in ProviderCatalog.all where !p.editableEndpoint {
            #expect(URL(string: p.endpoint)?.scheme == "https", "\(p.id)")
        }
        #expect(ProviderCatalog.legacyKeyNames["groq"] == "groq_api_key")
        for p in ProviderCatalog.all {
            #expect(!(ProviderCatalog.retiredModels[p.id] ?? []).contains(p.model), "\(p.id)")
        }
    }
}
