import Foundation
import Testing
@testable import FocusCore

@Suite("SharedStore")
struct StoreTests {
    @Test func settingsRoundTrip() {
        let store = makeStore()
        var settings = FocusSettings()
        settings.sessionMinutes = 50
        settings.web.tiktok = false
        settings.blockedWebsiteCategories = [.news]
        store.settings = settings
        #expect(store.settings == settings)
    }

    @Test func settingsDecodingFillsMissingKeysWithDefaults() throws {
        // An older build that only knew two keys, plus one malformed value.
        let json = #"{"sessionMinutes": 45, "strictMode": true, "pauseSeconds": "oops", "web": {"tiktok": false}}"#
        let settings = try JSONDecoder().decode(FocusSettings.self, from: Data(json.utf8))
        #expect(settings.sessionMinutes == 45)
        #expect(settings.strictMode)
        #expect(settings.pauseSeconds == FocusSettings().pauseSeconds)
        #expect(settings.shortBreakMinutes == 5)
        #expect(settings.web.tiktok == false)
        #expect(settings.web.youtubeShorts == true)
    }

    @Test func eventLogAppendsAndCompacts() {
        let store = makeStore()
        store.append(ActivityEvent(date: date(2026, 11, 1), kind: .shieldShown))
        store.append(ActivityEvent(date: date(2026, 12, 2), kind: .webBlocked, detail: "youtube"))
        #expect(store.events().count == 2)
        store.compactLogs(olderThan: date(2026, 11, 15))
        #expect(store.events().map(\.kind) == [.webBlocked])
    }

    @Test func corruptLinesAreSkipped() throws {
        let store = makeStore()
        store.record(.shieldShown)
        let handle = try FileHandle(forWritingTo: store.eventsURL)
        handle.seekToEndOfFile()
        handle.write(Data("{not json\n".utf8))
        try handle.close()
        store.record(.webBlocked)
        #expect(store.events().count == 2)
    }

    @Test func historyKeepsTheLastCopyOfASession() {
        let store = makeStore()
        var s = FocusSession(kind: .manual, startedAt: date(2026, 12, 2, 9))
        store.appendToHistory(s)
        s = s.finished(at: date(2026, 12, 2, 10))
        store.appendToHistory(s)
        let history = store.sessionHistory()
        #expect(history.count == 1)
        #expect(history.first?.endedAt == date(2026, 12, 2, 10))
    }

    @Test func reachedLimitsAreScopedToOneDay() {
        let store = makeStore()
        let id = UUID()
        store.markLimitReached(id, on: "2026-12-01")
        #expect(store.reachedLimitIDs(on: "2026-12-01") == [id])
        store.markLimitReached(UUID(), on: "2026-12-02")
        #expect(store.reachedLimitIDs(on: "2026-12-01").isEmpty)
        #expect(store.reachedLimitIDs(on: "2026-12-02").count == 1)
    }

    @Test func expiredGrantsArePruned() {
        let store = makeStore()
        let now = date(2026, 12, 2, 10)
        store.grants = [
            UnlockGrant(kind: .application, tokenData: Data(), createdAt: now, usageMinutes: 5, expiresAt: now.addingTimeInterval(60)),
            UnlockGrant(kind: .application, tokenData: Data(), createdAt: now, usageMinutes: 5, expiresAt: now.addingTimeInterval(-60)),
        ]
        #expect(store.activeGrants(at: now).count == 1)
        #expect(store.grants.count == 1)
    }

    @Test func shieldDebounce() {
        let store = makeStore()
        let now = date(2026, 12, 2, 10)
        #expect(store.shouldRecordShield(key: "a", now: now))
        #expect(!store.shouldRecordShield(key: "a", now: now.addingTimeInterval(10)))
        #expect(store.shouldRecordShield(key: "b", now: now.addingTimeInterval(11)))
        #expect(store.shouldRecordShield(key: "b", now: now.addingTimeInterval(60)))
    }

    @Test func resetRemovesEverything() {
        let store = makeStore()
        store.hasCompletedOnboarding = true
        store.activeSession = FocusSession(kind: .manual, startedAt: Date())
        store.record(.shieldShown)
        store.resetAll()
        #expect(!store.hasCompletedOnboarding)
        #expect(store.activeSession == nil)
        #expect(store.events().isEmpty)
    }
}
