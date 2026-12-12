import XCTest

/// Captures every main screen in light and dark mode for design review.
/// PNGs are written to $SCREENSHOT_DIR (set via TEST_RUNNER_SCREENSHOT_DIR) and attached to the
/// result bundle. These tests assert only that each screen appears.
final class ScreenshotTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = true
    }

    private var outputDir: URL? {
        guard let path = ProcessInfo.processInfo.environment["SCREENSHOT_DIR"], !path.isEmpty else { return nil }
        let url = URL(fileURLWithPath: path, isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    @MainActor
    private func launch(open window: String, section: String = "home", appearance: String) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = [
            "--ui-testing",
            "-ui_open", window,
            "-ui_section", section,
            "-appearance", appearance,
            "-AppleLanguages", "(en)",
        ]
        app.launch()
        app.activate()
        return app
    }

    @MainActor
    private func capture(_ app: XCUIApplication, name: String) {
        let window = app.windows.firstMatch
        XCTAssertTrue(window.waitForExistence(timeout: 15), "\(name): window did not appear")
        // Key window (active glass, accent buttons), then let springs settle.
        app.activate()
        window.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.015)).click()  // title bar
        Thread.sleep(forTimeInterval: 1.2)
        let shot = window.exists ? window.screenshot() : XCUIScreen.main.screenshot()
        let attachment = XCTAttachment(screenshot: shot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
        if let dir = outputDir {
            try? shot.pngRepresentation.write(to: dir.appendingPathComponent("\(name).png"))
        }
    }

    @MainActor
    func testMainSections() {
        for appearance in ["light", "dark"] {
            for section in ["home", "commands", "activity", "providers"] {
                let app = launch(open: "main", section: section, appearance: appearance)
                capture(app, name: "mac-\(section)-\(appearance)")
                app.terminate()
            }
        }
    }

    @MainActor
    func testOnboarding() {
        for appearance in ["light", "dark"] {
            let app = launch(open: "onboarding", appearance: appearance)
            capture(app, name: "mac-onboarding-welcome-\(appearance)")
            let next = app.buttons["Continue"]
            if next.waitForExistence(timeout: 5) {
                next.click()
                capture(app, name: "mac-onboarding-access-\(appearance)")
            }
            app.terminate()
        }
    }

    @MainActor
    func testSettings() {
        let app = launch(open: "main", appearance: "light")
        XCTAssertTrue(app.windows.firstMatch.waitForExistence(timeout: 15))
        app.typeKey(",", modifierFlags: .command)
        let settings = app.windows.matching(NSPredicate(format: "title CONTAINS[c] 'General' OR title CONTAINS[c] 'Settings'")).firstMatch
        if settings.waitForExistence(timeout: 8) {
            Thread.sleep(forTimeInterval: 0.8)
            let shot = settings.screenshot()
            let a = XCTAttachment(screenshot: shot)
            a.name = "mac-settings-light"
            a.lifetime = .keepAlways
            add(a)
            if let dir = outputDir { try? shot.pngRepresentation.write(to: dir.appendingPathComponent("mac-settings-light.png")) }
        }
        app.terminate()
    }
}
