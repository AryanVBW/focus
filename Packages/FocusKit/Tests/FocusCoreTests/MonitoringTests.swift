import Foundation
import Testing
@testable import FocusCore

@Suite("DeviceActivity windows and names")
struct MonitoringTests {
    private func seconds(_ c: DateComponents) -> Int {
        (c.hour ?? 0) * 3600 + (c.minute ?? 0) * 60 + (c.second ?? 0)
    }

    @Test func sessionWindowIsBackdatedAndEndsOnTime() throws {
        let now = date(2026, 12, 2, 10, 0)
        let windows = MonitoringIntervals.session(now: now, end: now.addingTimeInterval(25 * 60), calendar: utc)
        #expect(windows.count == 1)
        let w = try #require(windows.first)
        #expect(w.repeats == false)
        #expect(w.start == DateComponents(hour: 9, minute: 59, second: 0))
        #expect(w.end == DateComponents(hour: 10, minute: 25, second: 0))
    }

    @Test func everySessionWindowIsAtLeastFifteenMinutes() {
        let now = date(2026, 12, 2, 0, 1)
        for minutes in [15, 16, 25, 60, 240] {
            for window in MonitoringIntervals.session(now: now, end: now.addingTimeInterval(TimeInterval(minutes * 60)), calendar: utc) {
                var length = seconds(window.end) - seconds(window.start)
                if length < 0 { length += 86_400 }
                #expect(length >= 15 * 60, "minutes=\(minutes) window=\(window)")
            }
        }
    }

    @Test func sessionCrossingMidnightIsSplit() throws {
        let now = date(2026, 12, 2, 23, 30)
        let windows = MonitoringIntervals.session(now: now, end: date(2026, 12, 3, 0, 40), calendar: utc)
        #expect(windows.count == 2)
        #expect(windows[0].end == DateComponents(hour: 23, minute: 59, second: 59))
        #expect(windows[1].start == DateComponents(hour: 0, minute: 0, second: 0))
        #expect(windows[1].end == DateComponents(hour: 0, minute: 40, second: 0))
    }

    @Test func shortOverflowPastMidnightStillMeetsTheMinimum() {
        let now = date(2026, 12, 2, 23, 50)
        let windows = MonitoringIntervals.session(now: now, end: date(2026, 12, 3, 0, 5), calendar: utc)
        #expect(windows.count == 2)
        #expect(windows[1].end == DateComponents(hour: 0, minute: 15, second: 0))
    }

    @Test func grantWindowContainsNowAndStaysWithinToday() {
        let midday = MonitoringIntervals.grant(now: date(2026, 12, 2, 12, 0), calendar: utc)
        #expect(midday.window.start == DateComponents(hour: 11, minute: 59, second: 0))
        #expect(midday.window.end == DateComponents(hour: 12, minute: 15, second: 0))

        let late = MonitoringIntervals.grant(now: date(2026, 12, 2, 23, 55), calendar: utc)
        #expect(late.window.end == DateComponents(hour: 23, minute: 59, second: 59))
        #expect(seconds(late.window.end) - seconds(late.window.start) >= 15 * 60)
        #expect(seconds(late.window.start) <= 23 * 3600 + 55 * 60)
    }

    @Test func scheduleWindowRepeatsDaily() {
        let s = FocusSchedule(name: "Night", weekdays: [1], start: TimeOfDay(hour: 22, minute: 30), end: TimeOfDay(hour: 6, minute: 0))
        let w = MonitoringIntervals.schedule(s)
        #expect(w.repeats)
        #expect(w.start == DateComponents(hour: 22, minute: 30, second: 0))
        #expect(w.end == DateComponents(hour: 6, minute: 0, second: 0))
    }

    @Test func activityNamesRoundTrip() {
        let id = UUID()
        let all: [MonitoredActivity] = [.session(part: 0), .session(part: 1), .schedule(id), .limits, .grant(id)]
        for activity in all {
            #expect(MonitoredActivity(rawValue: activity.rawValue) == activity)
        }
        #expect(MonitoredActivity(rawValue: "focus.schedule.not-a-uuid") == nil)
        #expect(MonitoredActivity(rawValue: "other.limits") == nil)
        #expect(MonitoredEvent(rawValue: MonitoredEvent.limit(id).rawValue) == .limit(id))
        #expect(MonitoredEvent(rawValue: MonitoredEvent.grantUsage(id).rawValue) == .grantUsage(id))
        #expect(MonitoredEvent(rawValue: "limit.nope") == nil)
    }

    @Test func dayKeyUsesTheGivenCalendar() {
        #expect(DayKey.string(for: date(2026, 1, 5, 23, 59), calendar: utc) == "2026-01-05")
    }
}
