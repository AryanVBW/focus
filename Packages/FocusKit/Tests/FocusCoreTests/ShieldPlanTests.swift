import Foundation
import Testing
@testable import FocusCore

@Suite("Shield buttons")
struct ShieldPlanTests {
    let session = ShieldReason.session(endsAt: nil, strict: false)

    @Test func newestSystemsGetAMenuWithUnlockAndOpenApp() {
        let plan = ShieldPlan.make(reason: session, settings: FocusSettings(), supportsSubmenu: true, supportsOpenApp: true)
        #expect(plan.submenuItems == ["Unlock for 5 min", "Open Focus"])
        #expect(plan.action(secondary: 0) == .unlock(minutes: 5))
        #expect(plan.action(secondary: 1) == .openApp)
        #expect(plan.action(secondary: 2) == .close)
        #expect(plan.action(secondary: nil) == .close)
    }

    @Test func olderSystemsGetAPlainUnlockButton() {
        var settings = FocusSettings()
        settings.temporaryUnlockMinutes = 3
        let plan = ShieldPlan.make(reason: session, settings: settings, supportsSubmenu: false, supportsOpenApp: false)
        #expect(plan.submenuItems == nil)
        #expect(plan.secondaryLabel == "Unlock for 3 min")
        #expect(plan.action(secondary: nil) == .unlock(minutes: 3))
    }

    @Test func strictSessionsOnlyOfferOpeningFocus() {
        let strict = ShieldReason.session(endsAt: nil, strict: true)
        let plan = ShieldPlan.make(reason: strict, settings: FocusSettings(), supportsSubmenu: true, supportsOpenApp: true)
        #expect(plan.submenuItems == nil)
        #expect(plan.secondaryLabel == "Open Focus")
        #expect(plan.action(secondary: nil) == .openApp)

        let none = ShieldPlan.make(reason: strict, settings: FocusSettings(), supportsSubmenu: false, supportsOpenApp: false)
        #expect(none.secondaryLabel == nil)
        #expect(none.action(secondary: nil) == .close)
    }

    @Test func disabledUnlockSettingIsRespected() {
        var settings = FocusSettings()
        settings.allowTemporaryUnlock = false
        let plan = ShieldPlan.make(reason: .limit(name: "Social", minutes: 30), settings: settings, supportsSubmenu: true, supportsOpenApp: false)
        #expect(plan.secondaryLabel == nil)
    }

    @Test func reasonTexts() {
        let now = date(2026, 12, 2, 10, 0)
        let timed = ShieldReason.session(endsAt: now.addingTimeInterval(18 * 60 + 5), strict: false)
        #expect(timed.title == "You're in a focus session")
        #expect(timed.subtitle(appName: "Instagram", now: now, calendar: utc).contains("19 more min"))
        #expect(ShieldReason.limit(name: "Social", minutes: 30).subtitle(appName: nil, now: now).contains("30 min for Social"))
    }
}
