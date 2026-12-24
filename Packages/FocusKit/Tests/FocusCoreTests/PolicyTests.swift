import Foundation
import Testing
@testable import FocusCore

@Suite("Mindful Pause, web config and domains")
struct PolicyTests {
    @Test func passLetsTheAppThroughUntilItExpires() {
        let now = date(2026, 12, 2, 10, 0)
        let passes = InterceptPolicy.granting(.instagram, minutes: 10, to: [], now: now)
        #expect(InterceptPolicy.decision(for: .instagram, passes: passes, now: now.addingTimeInterval(9 * 60)) == .allow(until: now.addingTimeInterval(600)))
        #expect(InterceptPolicy.decision(for: .instagram, passes: passes, now: now.addingTimeInterval(10 * 60)) == .pause)
        #expect(InterceptPolicy.decision(for: .youtube, passes: passes, now: now) == .pause)
    }

    @Test func grantingReplacesAndPrunes() {
        let now = date(2026, 12, 2, 10, 0)
        var passes = InterceptPolicy.granting(.instagram, minutes: 5, to: [], now: now)
        passes = InterceptPolicy.granting(.youtube, minutes: 5, to: passes, now: now)
        passes = InterceptPolicy.granting(.instagram, minutes: 30, to: passes, now: now.addingTimeInterval(60))
        #expect(passes.count == 2)
        #expect(passes.first { $0.app == .instagram }?.expiresAt == now.addingTimeInterval(31 * 60))
        #expect(InterceptPolicy.pruned(passes, now: now.addingTimeInterval(10 * 60)).map(\.app) == [.instagram])
    }

    @Test func intentionMinutes() {
        #expect(InterceptPolicy.Intention.messages.minutes(default: 10) == 5)
        #expect(InterceptPolicy.Intention.specificThing.minutes(default: 10) == 10)
        #expect(InterceptPolicy.Intention.breakTime.minutes(default: 10) == 15)
        #expect(InterceptPolicy.Intention.habit.minutes(default: 10) == nil)
    }

    @Test func webConfigFollowsSettings() {
        var settings = FocusSettings()
        settings.web.facebookReels = false
        let config = WebBlockingConfig.make(settings: settings, focusActive: false)
        #expect(config.sites.youtube && config.sites.instagram && !config.sites.facebook)

        settings.web.onlyDuringFocus = true
        #expect(!WebBlockingConfig.make(settings: settings, focusActive: false).sites.youtube)
        #expect(WebBlockingConfig.make(settings: settings, focusActive: true).sites.youtube)
    }

    @Test func webConfigJSONMatchesTheScriptContract() throws {
        let json = WebBlockingConfig.make(settings: FocusSettings(), focusActive: true).jsonString()
        let object = try #require(try JSONSerialization.jsonObject(with: Data(json.utf8)) as? [String: Any])
        #expect(object["version"] as? Int == 1)
        #expect(object["redirectShorts"] as? Bool == true)
        #expect(object["focusActive"] as? Bool == true)
        let sites = try #require(object["sites"] as? [String: Bool])
        #expect(Set(sites.keys) == ["youtube", "instagram", "facebook", "tiktok", "snapchat"])
    }

    @Test(arguments: [
        ("example.com", "example.com"),
        ("https://www.Example.com/path?q=1", "example.com"),
        ("m.youtube.com", "m.youtube.com"),
        ("user@reddit.com:443", "reddit.com"),
        ("news.bbc.co.uk.", "news.bbc.co.uk"),
    ])
    func normalizesDomains(input: String, expected: String) {
        #expect(DomainRules.normalize(input) == expected)
    }

    @Test(arguments: ["", "localhost", "exa mple.com", "-bad.com", "1.2.3.4", "http://", "a..b.com", "emoji😀.com"])
    func rejectsInvalidDomains(input: String) {
        #expect(DomainRules.normalize(input) == nil)
    }

    @Test func focusDomainsMergeDedupeAndCap() {
        var settings = FocusSettings()
        settings.blockedWebsites = ["https://reddit.com/r/all", "bad input", "example.org"]
        settings.blockedWebsiteCategories = [.social]
        let domains = DomainRules.focusDomains(for: settings)
        #expect(domains.first == "reddit.com")
        #expect(domains.filter { $0 == "reddit.com" }.count == 1)
        #expect(domains.contains("instagram.com"))

        settings.blockedWebsites = (0..<80).map { "site\($0).com" }
        #expect(DomainRules.focusDomains(for: settings).count == FocusConstants.maximumFilteredDomains)
    }

    @Test func shieldReasonUnlockRules() {
        var settings = FocusSettings()
        #expect(ShieldReason.session(endsAt: nil, strict: false).allowsTemporaryUnlock(settings: settings))
        #expect(!ShieldReason.session(endsAt: nil, strict: true).allowsTemporaryUnlock(settings: settings))
        #expect(!ShieldReason.always.allowsTemporaryUnlock(settings: settings))
        settings.strictMode = true
        #expect(!ShieldReason.limit(name: "Social", minutes: 30).allowsTemporaryUnlock(settings: settings))
    }
}
