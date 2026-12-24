import Foundation

/// A time of day, independent of date and time zone.
public struct TimeOfDay: Codable, Hashable, Comparable, Sendable {
    public var hour: Int
    public var minute: Int

    public init(hour: Int, minute: Int) {
        self.hour = min(23, max(0, hour))
        self.minute = min(59, max(0, minute))
    }

    public init(minutesSinceMidnight: Int) {
        let wrapped = ((minutesSinceMidnight % 1440) + 1440) % 1440
        self.init(hour: wrapped / 60, minute: wrapped % 60)
    }

    public init(date: Date, calendar: Calendar = .current) {
        let c = calendar.dateComponents([.hour, .minute], from: date)
        self.init(hour: c.hour ?? 0, minute: c.minute ?? 0)
    }

    public var minutesSinceMidnight: Int { hour * 60 + minute }

    /// This time on the calendar day that contains `day`.
    public func date(on day: Date, calendar: Calendar = .current) -> Date {
        let start = calendar.startOfDay(for: day)
        return calendar.date(bySettingHour: hour, minute: minute, second: 0, of: start)
            ?? start.addingTimeInterval(TimeInterval(minutesSinceMidnight * 60))
    }

    public static func < (lhs: TimeOfDay, rhs: TimeOfDay) -> Bool {
        lhs.minutesSinceMidnight < rhs.minutesSinceMidnight
    }
}

/// A recurring focus block, for example "Work: Mon–Fri 09:00–17:00".
/// Android had the schedule settings but never ran them; iOS enforces them with
/// DeviceActivity, so they work even when Focus is closed.
public struct FocusSchedule: Codable, Identifiable, Equatable, Sendable {
    public var id: UUID
    public var name: String
    /// `Calendar` weekday numbers: 1 = Sunday ... 7 = Saturday.
    public var weekdays: Set<Int>
    public var start: TimeOfDay
    public var end: TimeOfDay
    public var isEnabled: Bool

    public init(
        id: UUID = UUID(),
        name: String,
        weekdays: Set<Int>,
        start: TimeOfDay,
        end: TimeOfDay,
        isEnabled: Bool = true
    ) {
        self.id = id
        self.name = name
        self.weekdays = weekdays
        self.start = start
        self.end = end
        self.isEnabled = isEnabled
    }

    public static let weekdaysMondayToFriday: Set<Int> = [2, 3, 4, 5, 6]
    public static let everyDay: Set<Int> = Set(1...7)

    public static func newDefault() -> FocusSchedule {
        FocusSchedule(
            name: "Deep work",
            weekdays: weekdaysMondayToFriday,
            start: TimeOfDay(hour: 9, minute: 0),
            end: TimeOfDay(hour: 12, minute: 0)
        )
    }

    /// An end at or before the start means the window runs past midnight.
    public var spansMidnight: Bool { end.minutesSinceMidnight <= start.minutesSinceMidnight }

    public var durationMinutes: Int {
        let s = start.minutesSinceMidnight
        let e = end.minutesSinceMidnight
        return spansMidnight ? (1440 - s) + e : e - s
    }

    public enum ValidationError: Error, Equatable, Sendable {
        case missingName
        case noDays
        case tooShort

        public var message: String {
            switch self {
            case .missingName: "Give the schedule a name."
            case .noDays: "Pick at least one day."
            case .tooShort: "Schedules must be at least 15 minutes long."
            }
        }
    }

    public var validationError: ValidationError? {
        if name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .missingName }
        if weekdays.isEmpty { return .noDays }
        if durationMinutes * 60 < Int(FocusConstants.minimumMonitoringInterval) { return .tooShort }
        return nil
    }

    /// The window that contains `date`. A window belongs to the weekday it starts on,
    /// so "Fri 22:00–02:00" is active at 01:00 on Saturday.
    public func window(containing date: Date, calendar: Calendar = .current) -> DateInterval? {
        let today = calendar.startOfDay(for: date)
        for offset in [0, -1] {
            guard let day = calendar.date(byAdding: .day, value: offset, to: today),
                  let window = window(startingOn: day, calendar: calendar) else { continue }
            if window.start <= date && date < window.end { return window }
        }
        return nil
    }

    public func isActive(at date: Date, calendar: Calendar = .current) -> Bool {
        window(containing: date, calendar: calendar) != nil
    }

    /// The first window that starts after `date`, within the next week.
    public func nextWindow(after date: Date, calendar: Calendar = .current) -> DateInterval? {
        let today = calendar.startOfDay(for: date)
        for offset in 0...7 {
            guard let day = calendar.date(byAdding: .day, value: offset, to: today),
                  let window = window(startingOn: day, calendar: calendar) else { continue }
            if window.start > date { return window }
        }
        return nil
    }

    private func window(startingOn day: Date, calendar: Calendar) -> DateInterval? {
        guard weekdays.contains(calendar.component(.weekday, from: day)) else { return nil }
        let startDate = start.date(on: day, calendar: calendar)
        var endDay = day
        if spansMidnight, let next = calendar.date(byAdding: .day, value: 1, to: day) {
            endDay = next
        }
        let endDate = end.date(on: endDay, calendar: calendar)
        guard endDate > startDate else { return nil }
        return DateInterval(start: startDate, end: endDate)
    }
}
