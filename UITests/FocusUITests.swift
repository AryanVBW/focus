import XCTest

/// End-to-end tests that drive the app in the iOS Simulator.
///
/// Screen Time cannot be authorized in the Simulator, so these tests cover the
/// app's own flows (onboarding, Focus Mode, timer, block settings, Mindful Pause,
/// Progress, Settings and the Focus Browser) in the "not authorized" state.
/// Every test starts from a clean install (`-FocusResetData`, debug builds only).
final class FocusUITests: XCTestCase {
    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    // MARK: Onboarding

    @MainActor
    func testOnboardingWalksThroughEveryPage() {
        let app = launch()
        XCTAssertTrue(app.staticTexts["Welcome to Focus"].waitForExistence(timeout: 10))
        snapshot(app, "Onboarding 1")
        for title in ["Two Powerful Modes", "Smart Content Blocking", "Privacy First", "Two permissions", "What do you scroll?"] {
            app.buttons["Next"].tap()
            XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 5), "Missing onboarding page: \(title)")
            if title == "Two permissions" {
                XCTAssertTrue(app.staticTexts["Screen Time access"].exists)
                XCTAssertTrue(app.staticTexts["Notifications"].exists)
            }
        }
        snapshot(app, "Onboarding last page")
        app.buttons["Get Started"].tap()
        XCTAssertTrue(app.staticTexts["Tap to turn on Focus Mode"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Finish setting up"].exists)
    }

    @MainActor
    func testOnboardingSkipJumpsToPermissions() {
        let app = launch()
        XCTAssertTrue(app.buttons["Skip"].waitForExistence(timeout: 10))
        app.buttons["Skip"].tap()
        XCTAssertTrue(app.staticTexts["Two permissions"].waitForExistence(timeout: 5))
    }

    // MARK: Focus Mode

    @MainActor
    func testFocusModeTurnsOnAndOff() {
        let app = launch(["-FocusSkipOnboarding"])
        let orb = app.buttons["Focus Mode"]
        XCTAssertTrue(orb.waitForExistence(timeout: 10))
        XCTAssertEqual(orb.value as? String, "Off")

        orb.tap()
        // Without Screen Time access the app explains that apps aren't blocked yet.
        let alert = app.alerts["Apps won't be blocked yet"]
        XCTAssertTrue(alert.waitForExistence(timeout: 5))
        alert.buttons["OK"].tap()

        XCTAssertEqual(orb.value as? String, "On")
        XCTAssertTrue(app.staticTexts["Focus Mode is on"].waitForExistence(timeout: 3))
        snapshot(app, "Focus Mode on")

        // The Live Activity shows in the Dynamic Island while the app is in the background.
        XCUIDevice.shared.press(.home)
        sleep(3)
        snapshot(XCUIApplication(bundleIdentifier: "com.apple.springboard"), "Home Screen with Live Activity")
        app.activate()

        XCTAssertTrue(orb.waitForExistence(timeout: 5))
        orb.tap()
        XCTAssertEqual(orb.value as? String, "Off")
        XCTAssertTrue(app.staticTexts["Tap to turn on Focus Mode"].waitForExistence(timeout: 3))
    }

    // MARK: Timer

    @MainActor
    func testTimerSessionStartsAndEnds() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "timer"])
        let start = app.buttons["Start focus session"]
        XCTAssertTrue(start.waitForExistence(timeout: 10))

        app.buttons["45 min"].tap()
        XCTAssertTrue(app.staticTexts["45"].waitForExistence(timeout: 3))
        let intention = app.textFields["What will you focus on?"]
        intention.tap()
        intention.typeText("Write the report\n")

        start.tap()
        dismissAlert(app, titled: "Apps won't be blocked yet")
        XCTAssertTrue(app.staticTexts["Write the report"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH 'until '")).firstMatch.exists)
        snapshot(app, "Timer running")

        app.buttons["End session"].tap()
        let endNow = app.buttons["End now"]
        XCTAssertTrue(endNow.waitForExistence(timeout: 3))
        endNow.tap()
        XCTAssertTrue(start.waitForExistence(timeout: 5))
    }

    @MainActor
    func testStrictModeHidesEndButton() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "settings"])
        let strict = app.switches["Strict mode"]
        XCTAssertTrue(strict.waitForExistence(timeout: 10))
        strict.switches.firstMatch.tap()
        XCTAssertEqual(strict.value as? String, "1")
        XCTAssertFalse(app.switches["Allow short unlocks"].isEnabled)

        tab(app, "Timer")
        app.buttons["Start focus session"].tap()
        dismissAlert(app, titled: "Apps won't be blocked yet")
        XCTAssertTrue(app.staticTexts["Strict session. It can't be ended early."].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["End session"].exists)
        snapshot(app, "Strict session")
    }

    // MARK: Block tab

    @MainActor
    func testBlockTabExplainsTheIOSApproach() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "block"])
        XCTAssertTrue(app.staticTexts["Shorts & Reels"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["Allow Screen Time access"].exists)
        app.staticTexts["Shorts & Reels"].tap()

        XCTAssertTrue(app.staticTexts["How it works on iPhone"].waitForExistence(timeout: 5))
        let youtube = app.switches["YouTube Shorts"]
        XCTAssertTrue(reveal(youtube, in: app))
        XCTAssertEqual(youtube.value as? String, "1")
        youtube.switches.firstMatch.tap()
        XCTAssertEqual(youtube.value as? String, "0")
        snapshot(app, "Shorts & Reels settings")
    }

    @MainActor
    func testWebsitesValidateAndAddDomains() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "block"])
        XCTAssertTrue(app.staticTexts["Websites"].waitForExistence(timeout: 10))
        app.staticTexts["Websites"].tap()

        let field = app.textFields["example.com"]
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.tap()
        field.typeText("not a website\n")
        XCTAssertTrue(app.staticTexts["That doesn't look like a website address."].waitForExistence(timeout: 3))

        field.clearAndType("https://www.Reddit.com/r/all\n")
        XCTAssertTrue(app.staticTexts["reddit.com"].waitForExistence(timeout: 3))
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH '1 of 50 websites'")).firstMatch.exists)

        app.switches.firstMatch.switches.firstMatch.tap() // Social Media category (includes reddit.com)
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH '8 of 50 websites'")).firstMatch.waitForExistence(timeout: 3))
        snapshot(app, "Websites")
    }

    @MainActor
    func testScheduleCanBeCreatedAndValidated() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "block"])
        XCTAssertTrue(reveal(app.staticTexts["Schedules"], in: app))
        app.staticTexts["Schedules"].tap()
        XCTAssertTrue(app.staticTexts["No schedules yet"].waitForExistence(timeout: 5))

        app.buttons["Add"].tap()
        let name = app.textFields["Name"]
        XCTAssertTrue(name.waitForExistence(timeout: 5))
        name.clearAndType("")
        app.buttons["Save"].tap()
        XCTAssertTrue(app.staticTexts["Give the schedule a name."].waitForExistence(timeout: 3))

        name.clearAndType("Study")
        app.buttons["Save"].tap()
        XCTAssertTrue(app.staticTexts["Study"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH 'Weekdays'")).firstMatch.exists)
        snapshot(app, "Schedules")
    }

    @MainActor
    func testLimitNeedsANameAndApps() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "block"])
        XCTAssertTrue(reveal(app.staticTexts["Daily limits"], in: app))
        app.staticTexts["Daily limits"].tap()
        app.buttons["Add"].tap()
        XCTAssertTrue(app.buttons["Save"].waitForExistence(timeout: 5))
        app.buttons["Save"].tap()
        XCTAssertTrue(app.staticTexts["Give the limit a name."].waitForExistence(timeout: 3))
        app.textFields.firstMatch.clearAndType("Social")
        app.buttons["Save"].tap()
        XCTAssertTrue(app.staticTexts["Choose at least one app, category or website."].waitForExistence(timeout: 3))
    }

    // MARK: Mindful Pause

    @MainActor
    func testMindfulPauseSkipIsCounted() {
        let app = launch(["-FocusSkipOnboarding", "-FocusPause", "instagram"])
        XCTAssertTrue(app.staticTexts["Opening Instagram"].waitForExistence(timeout: 10))
        snapshot(app, "Mindful Pause breathing")
        XCTAssertTrue(app.staticTexts["Why are you opening Instagram?"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons["Use Instagram without Reels"].exists)
        snapshot(app, "Mindful Pause choices")

        app.buttons["I'll skip Instagram"].tap()
        XCTAssertTrue(app.staticTexts["Nice choice"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["You skipped Instagram once today."].exists)
        app.buttons["Done"].tap()

        // A skipped app counts as a blocked distraction on Home.
        let blockedTile = app.staticTexts.matching(NSPredicate(format: "label CONTAINS 'Blocked today'")).firstMatch
        XCTAssertTrue(reveal(blockedTile, in: app))
        XCTAssertTrue(blockedTile.label.contains("1"), "Blocked today should be 1, got: \(blockedTile.label)")
        tab(app, "Progress")
        XCTAssertTrue(reveal(app.staticTexts["Skipped Instagram"], in: app, maxSwipes: 8))
    }

    @MainActor
    func testMindfulPauseContinueOpensTheApp() {
        let app = launch(["-FocusSkipOnboarding", "-FocusPause", "youtube"])
        let reason = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Look up something specific'")).firstMatch
        XCTAssertTrue(reason.waitForExistence(timeout: 20))
        reason.tap()
        // YouTube isn't installed in the Simulator, so the web version opens in Safari.
        let safari = XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")
        XCTAssertTrue(safari.wait(for: .runningForeground, timeout: 15))
        snapshot(safari, "Continued to YouTube")
    }

    // MARK: Progress and Settings

    @MainActor
    func testProgressShowsRealStatistics() {
        let app = launch(["-FocusSkipOnboarding", "-FocusDemoData", "-FocusTab", "progress"])
        XCTAssertTrue(app.staticTexts["Weekly focus time"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["Current streak"].exists)
        XCTAssertTrue(app.staticTexts["Distractions blocked"].exists)
        snapshot(app, "Progress")
        app.swipeUp()
        XCTAssertTrue(app.staticTexts["Best focus day"].waitForExistence(timeout: 3))
        app.swipeUp()
        XCTAssertTrue(app.staticTexts["Recent activity"].waitForExistence(timeout: 3))
        snapshot(app, "Progress insights")
    }

    @MainActor
    func testEveryTabOpens() {
        let app = launch(["-FocusSkipOnboarding"])
        for (name, title) in [("Timer", "Timer"), ("Block", "Block"), ("Progress", "Progress"), ("Settings", "Settings"), ("Home", "Tap to turn on Focus Mode")] {
            tab(app, name)
            XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 5), "\(name) tab did not open")
        }
    }

    // MARK: Focus Browser (needs network)

    @MainActor
    func testFocusBrowserBlocksTheShortsFeed() {
        let app = launch(["-FocusSkipOnboarding", "-FocusBrowseURL", "https://m.youtube.com/feed/shorts"])
        let blocked = app.webViews.staticTexts["Shorts are blocked"]
        XCTAssertTrue(blocked.waitForExistence(timeout: 45))
        // Let the page finish loading before tapping, as a person would.
        let goBack = app.webViews.buttons["Go back"]
        XCTAssertTrue(goBack.waitForExistence(timeout: 5))
        sleep(3)
        snapshot(app, "Shorts feed blocked")
        // YouTube's own nav also has a "Home" button, so use the overlay's "Go back".
        // Opened straight on a blocked page, it goes to the YouTube home page.
        goBack.tap()
        let site = app.buttons["browser.site"]
        let left = blocked.waitForNonExistence(timeout: 30)
        XCTAssertTrue(left, "Overlay still shown; page is \(site.value as? String ?? "unknown")")
    }

    @MainActor
    func testFocusBrowserOpensAShortAsANormalVideo() {
        let app = launch(["-FocusSkipOnboarding", "-FocusBrowseURL", "https://m.youtube.com/shorts/dQw4w9WgXcQ"])
        let site = app.buttons["browser.site"]
        XCTAssertTrue(site.waitForExistence(timeout: 10))
        let redirected = NSPredicate(format: "value CONTAINS '/watch?v=dQw4w9WgXcQ'")
        expectation(for: redirected, evaluatedWith: site)
        waitForExpectations(timeout: 45)
        snapshot(app, "Short opened as a video")
    }

    // MARK: Live Activity

    @MainActor
    func testLiveActivityShowsOnTheLockScreen() {
        let app = launch(["-FocusSkipOnboarding", "-FocusTab", "timer"])
        let start = app.buttons["Start focus session"]
        XCTAssertTrue(start.waitForExistence(timeout: 10))
        start.tap()
        dismissAlert(app, titled: "Apps won't be blocked yet")
        XCTAssertTrue(app.buttons["End session"].waitForExistence(timeout: 5))

        // Pull down the Lock Screen view, which lists Live Activities.
        XCUIDevice.shared.press(.home)
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        sleep(2)
        let top = springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.25, dy: 0.002))
        top.press(forDuration: 0.1, thenDragTo: springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.25, dy: 0.7)))
        let activity = springboard.descendants(matching: .any)
            .matching(NSPredicate(format: "label CONTAINS 'Focus session' OR label CONTAINS 'Distracting apps are blocked'"))
            .firstMatch
        XCTAssertTrue(activity.waitForExistence(timeout: 10), "The Live Activity is not on the Lock Screen")
        snapshot(springboard, "Live Activity on the Lock Screen")
        springboard.swipeUp()
    }

    // MARK: Helpers

    @MainActor
    private func launch(_ arguments: [String] = []) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = ["-FocusResetData"] + arguments
        app.launch()
        return app
    }

    /// Taps a tab. After scrolling, iOS 26 shrinks the tab bar to the current
    /// tab, so scroll back up until the tab is visible again.
    @MainActor
    private func tab(_ app: XCUIApplication, _ name: String) {
        let button = app.tabBars.buttons[name]
        for _ in 0..<4 {
            if button.waitForExistence(timeout: 2), button.isHittable {
                button.tap()
                return
            }
            app.swipeDown()
        }
        app.buttons[name].firstMatch.tap()
    }

    /// Lists and grids load rows lazily, so scroll until `element` exists.
    @MainActor
    private func reveal(_ element: XCUIElement, in app: XCUIApplication, maxSwipes: Int = 5) -> Bool {
        if element.waitForExistence(timeout: 5) { return true }
        for _ in 0..<maxSwipes {
            app.swipeUp()
            if element.waitForExistence(timeout: 1) { return true }
        }
        return false
    }

    @MainActor
    private func dismissAlert(_ app: XCUIApplication, titled title: String) {
        let alert = app.alerts[title]
        if alert.waitForExistence(timeout: 5) { alert.buttons["OK"].tap() }
    }

    @MainActor
    private func snapshot(_ app: XCUIApplication, _ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}

extension XCUIElement {
    /// Replaces the text of a text field.
    @MainActor
    func clearAndType(_ text: String) {
        tap()
        if let current = value as? String, !current.isEmpty, current != placeholderValue {
            typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: current.count))
        }
        if !text.isEmpty { typeText(text) }
    }
}
