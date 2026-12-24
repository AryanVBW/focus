import XCTest

/// Turns on the Focus Safari extension in the Settings app, grants it access to
/// YouTube, then checks in Safari that the Shorts feed is blocked and a Short
/// opens as a normal video. Needs network access.
final class SafariExtensionUITests: XCTestCase {
    @MainActor private var settings: XCUIApplication { XCUIApplication(bundleIdentifier: "com.apple.Preferences") }
    @MainActor private var safari: XCUIApplication { XCUIApplication(bundleIdentifier: "com.apple.mobilesafari") }

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    @MainActor
    func testSafariExtensionRemovesShorts() throws {
        // Launch the app once so the shared settings exist.
        let app = XCUIApplication()
        app.launchArguments = ["-FocusResetData", "-FocusSkipOnboarding"]
        app.launch()
        XCTAssertTrue(app.buttons["Focus Mode"].waitForExistence(timeout: 10))

        enableExtensionInSettings()

        // The Shorts feed shows the block overlay.
        open("https://m.youtube.com/feed/shorts")
        grantSiteAccessIfAsked()
        let blocked = safari.webViews.staticTexts["Shorts are blocked"]
        XCTAssertTrue(blocked.waitForExistence(timeout: 45), "The extension did not block the Shorts feed in Safari")
        snapshot(safari, "Safari: Shorts feed blocked")

        // A single Short opens as a regular video.
        open("https://m.youtube.com/shorts/dQw4w9WgXcQ")
        // The regular watch page has a "Comments" section under the video; the
        // Shorts player keeps comments in a pop-up panel instead.
        XCTAssertTrue(blocked.waitForNonExistence(timeout: 20))
        let comments = safari.webViews.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Comments'")).firstMatch
        XCTAssertTrue(comments.waitForExistence(timeout: 45), "The Short did not open as a regular video page")
        snapshot(safari, "Safari: Short opened as a video")
    }

    // MARK: Settings

    @MainActor
    private func enableExtensionInSettings() {
        settings.terminate()
        settings.launch()
        // Settings reopens on the screen it was left on; go back to the root first.
        for _ in 0..<6 {
            let back = settings.navigationBars.buttons["BackButton"]
            guard back.waitForExistence(timeout: 1), back.isHittable else { break }
            back.tap()
            sleep(1)
        }
        tapRow(settings.staticTexts["Apps"], until: settings.buttons["com.apple.mobilesafari"])
        tapRow(settings.buttons["com.apple.mobilesafari"], until: settings.cells["WEB_EXTENSIONS"])
        tapRow(settings.cells["WEB_EXTENSIONS"], until: settings.buttons["com.aryanvbw.focus.safari"])
        tapRow(settings.buttons["com.aryanvbw.focus.safari"], until: settings.switches["Allow Extension"])

        let allow = settings.switches["Allow Extension"]
        XCTAssertTrue(allow.waitForExistence(timeout: 5))
        if allow.value as? String != "1" {
            allow.switches.firstMatch.tap()
        }
        XCTAssertEqual(allow.value as? String, "1", "Could not turn the extension on")

        // Grant access to youtube.com up front when Settings offers per-site permissions.
        let youtube = settings.staticTexts["youtube.com"]
        if scroll(settings, to: youtube) {
            youtube.tap()
            let allowOption = settings.staticTexts["Allow"]
            if allowOption.waitForExistence(timeout: 3) { allowOption.tap() }
        }
        snapshot(settings, "Settings: extension on")
    }

    // MARK: Safari

    @MainActor
    private func open(_ url: String) {
        safari.launch()
        let address = safari.textFields.firstMatch
        if !address.waitForExistence(timeout: 3) {
            safari.buttons.matching(NSPredicate(format: "identifier == 'TabBarItemTitle' OR identifier == 'Address'")).firstMatch.tap()
        }
        let field = safari.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 10))
        field.tap()
        if let current = field.value as? String, !current.isEmpty, current != field.placeholderValue {
            field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: current.count))
        }
        field.typeText(url + "\n")
    }

    /// Safari asks before an extension can read a site. Allow it for the day.
    @MainActor
    private func grantSiteAccessIfAsked() {
        let options = ["Always Allow on This Website", "Allow for One Day", "Always Allow", "Allow"]
        for _ in 0..<3 {
            for label in options {
                let button = safari.buttons[label]
                if button.waitForExistence(timeout: 2) {
                    button.tap()
                    return
                }
            }
            // The request sits behind the extension's button in the address bar.
            let extensionButton = safari.buttons.matching(NSPredicate(format: "label CONTAINS 'Focus'")).firstMatch
            if extensionButton.exists { extensionButton.tap() }
        }
    }

    // MARK: Helpers

    @MainActor
    private func tapRow(_ element: XCUIElement, until destination: XCUIElement) {
        if destination.exists { return }
        if !scroll(settings, to: element) {
            let visible = settings.debugDescription.split(separator: "\n").filter { $0.contains("label:") }.prefix(25).joined(separator: "\n")
            XCTFail("Could not find \(element). Visible:\n\(visible)")
            return
        }
        // A tap during scroll deceleration only stops the scroll, so wait and retry
        // until the next screen shows.
        for _ in 0..<3 {
            sleep(1)
            element.tap()
            // Destinations further down a list need a scroll to be found.
            if destination.waitForExistence(timeout: 3) || scroll(settings, to: destination) { return }
        }
        XCTFail("Tapping \(element) did not open \(destination)")
    }

    @MainActor
    @discardableResult
    private func scroll(_ app: XCUIApplication, to element: XCUIElement) -> Bool {
        for _ in 0..<12 {
            if element.waitForExistence(timeout: 1), element.isHittable { return true }
            app.swipeUp()
        }
        return element.exists && element.isHittable
    }

    @MainActor
    private func snapshot(_ app: XCUIApplication, _ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
