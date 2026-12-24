import Foundation
import Testing
@testable import FocusCore

@Suite("FocusSchedule")
struct ScheduleTests {
    let weekdays = FocusSchedule(
        name: "Work",
        weekdays: FocusSchedule.weekdaysMondayToFriday,
        start: TimeOfDay(hour: 9, minute: 0),
        end: TimeOfDay(hour: 17, minute: 0)
    )

    let overnight = FocusSchedule(
        name: "Bedtime",
        weekdays: [6], // Friday
        start: TimeOfDay(hour: 22, minute: 0),
        end: TimeOfDay(hour: 2, minute: 0)
    )

    @Test func activeInsideWindowOnAWeekday() {
        #expect(weekdays.isActive(at: date(2026, 12, 2, 9, 0), calendar: utc))   // start is inclusive
        #expect(weekdays.isActive(at: date(2026, 12, 2, 16, 59), calendar: utc))
        #expect(!weekdays.isActive(at: date(2026, 12, 2, 17, 0), calendar: utc)) // end is exclusive
        #expect(!weekdays.isActive(at: date(2026, 12, 2, 8, 59), calendar: utc))
    }

    @Test func inactiveOnUnselectedDays() {
        // 2026-12-05 is a Saturday.
        #expect(!weekdays.isActive(at: date(2026, 12, 5, 10, 0), calendar: utc))
    }

    @Test func overnightWindowBelongsToTheDayItStarts() {
        // Friday 2026-12-04 22:00 until Saturday 02:00.
        #expect(overnight.spansMidnight)
        #expect(overnight.durationMinutes == 240)
        #expect(overnight.isActive(at: date(2026, 12, 4, 23, 0), calendar: utc))
        #expect(overnight.isActive(at: date(2026, 12, 5, 1, 30), calendar: utc))
        #expect(!overnight.isActive(at: date(2026, 12, 5, 2, 0), calendar: utc))
        // Saturday night is not selected, so Sunday 01:00 is outside.
        #expect(!overnight.isActive(at: date(2026, 12, 6, 1, 0), calendar: utc))
        // Thursday night is not selected either.
        #expect(!overnight.isActive(at: date(2026, 12, 3, 23, 0), calendar: utc))
    }

    @Test func windowBoundaries() throws {
        let window = try #require(overnight.window(containing: date(2026, 12, 5, 0, 30), calendar: utc))
        #expect(window.start == date(2026, 12, 4, 22, 0))
        #expect(window.end == date(2026, 12, 5, 2, 0))
    }

    @Test func nextWindowSkipsToTheNextSelectedDay() throws {
        // Friday 17:30 -> next window is Monday 09:00.
        let next = try #require(weekdays.nextWindow(after: date(2026, 12, 4, 17, 30), calendar: utc))
        #expect(next.start == date(2026, 12, 7, 9, 0))
    }

    @Test func validation() {
        var s = weekdays
        #expect(s.validationError == nil)
        s.weekdays = []
        #expect(s.validationError == .noDays)
        s = weekdays
        s.end = TimeOfDay(hour: 9, minute: 10)
        #expect(s.validationError == .tooShort)
        s = weekdays
        s.name = "  "
        #expect(s.validationError == .missingName)
    }

    @Test func equalStartAndEndMeansAFullDay() {
        let allDay = FocusSchedule(name: "All day", weekdays: FocusSchedule.everyDay, start: TimeOfDay(hour: 6, minute: 0), end: TimeOfDay(hour: 6, minute: 0))
        #expect(allDay.durationMinutes == 1440)
        #expect(allDay.isActive(at: date(2026, 12, 2, 5, 59), calendar: utc))
    }

    @Test func timeOfDayWrapsAndClamps() {
        #expect(TimeOfDay(minutesSinceMidnight: -30) == TimeOfDay(hour: 23, minute: 30))
        #expect(TimeOfDay(minutesSinceMidnight: 1500) == TimeOfDay(hour: 1, minute: 0))
        #expect(TimeOfDay(hour: 25, minute: 99) == TimeOfDay(hour: 23, minute: 59))
    }
}
