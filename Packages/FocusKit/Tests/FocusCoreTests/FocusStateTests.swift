import Foundation
import Testing
@testable import FocusCore

@Suite("Focus state shared with the Safari extension")
struct FocusStateTests {
    @Test func sessionsAndSchedulesBothCountAsFocus() {
        let store = makeStore()
        let now = date(2026, 12, 2, 10, 0) // Wednesday
        #expect(!store.isFocusActive(at: now, calendar: utc))

        store.activeSession = FocusSession(kind: .manual, startedAt: now.addingTimeInterval(-60))
        #expect(store.isFocusActive(at: now, calendar: utc))

        store.activeSession = nil
        store.schedules = [FocusSchedule(name: "Work", weekdays: [4], start: TimeOfDay(hour: 9, minute: 0), end: TimeOfDay(hour: 12, minute: 0))]
        #expect(store.isFocusActive(at: now, calendar: utc))
        #expect(!store.isFocusActive(at: date(2026, 12, 2, 13, 0), calendar: utc))
    }

    @Test func disabledOrInvalidSchedulesAreIgnored() {
        let store = makeStore()
        var schedule = FocusSchedule(name: "Work", weekdays: [4], start: TimeOfDay(hour: 9, minute: 0), end: TimeOfDay(hour: 12, minute: 0), isEnabled: false)
        store.schedules = [schedule]
        #expect(!store.isFocusActive(at: date(2026, 12, 2, 10, 0), calendar: utc))
        schedule.isEnabled = true
        schedule.end = TimeOfDay(hour: 9, minute: 5) // shorter than 15 minutes
        store.schedules = [schedule]
        #expect(!store.isFocusActive(at: date(2026, 12, 2, 9, 2), calendar: utc))
    }

    @Test func expiredTimerIsNotFocus() {
        let store = makeStore()
        store.activeSession = .timer(minutes: 25, startingAt: date(2026, 12, 2, 9, 0), strict: false)
        #expect(store.isFocusActive(at: date(2026, 12, 2, 9, 20), calendar: utc))
        #expect(!store.isFocusActive(at: date(2026, 12, 2, 9, 30), calendar: utc))
    }
}
