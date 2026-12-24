import Foundation

/// Names of the DeviceActivity activities Focus registers. The monitor extension
/// parses them to know what a callback is about.
public enum MonitoredActivity: Equatable, Hashable, Sendable {
    /// Ends a timer session. Sessions that cross midnight use two parts.
    case session(part: Int)
    case schedule(UUID)
    /// One daily activity that carries a usage event per app limit.
    case limits
    /// Caps a temporary unlock from a shield.
    case grant(UUID)

    private static let prefix = "focus."

    public var rawValue: String {
        switch self {
        case .session(let part): "\(Self.prefix)session.\(part)"
        case .schedule(let id): "\(Self.prefix)schedule.\(id.uuidString)"
        case .limits: "\(Self.prefix)limits"
        case .grant(let id): "\(Self.prefix)grant.\(id.uuidString)"
        }
    }

    public init?(rawValue: String) {
        guard rawValue.hasPrefix(Self.prefix) else { return nil }
        let parts = rawValue.dropFirst(Self.prefix.count).split(separator: ".", maxSplits: 1).map(String.init)
        switch (parts.first, parts.count) {
        case ("session", 2):
            guard let part = Int(parts[1]) else { return nil }
            self = .session(part: part)
        case ("schedule", 2):
            guard let id = UUID(uuidString: parts[1]) else { return nil }
            self = .schedule(id)
        case ("limits", 1):
            self = .limits
        case ("grant", 2):
            guard let id = UUID(uuidString: parts[1]) else { return nil }
            self = .grant(id)
        default:
            return nil
        }
    }

    public static let sessionParts: [MonitoredActivity] = [.session(part: 0), .session(part: 1)]
}

/// Names of DeviceActivity usage events.
public enum MonitoredEvent: Equatable, Hashable, Sendable {
    case limit(UUID)
    case grantUsage(UUID)

    public var rawValue: String {
        switch self {
        case .limit(let id): "limit.\(id.uuidString)"
        case .grantUsage(let id): "grant.\(id.uuidString)"
        }
    }

    public init?(rawValue: String) {
        let parts = rawValue.split(separator: ".", maxSplits: 1).map(String.init)
        guard parts.count == 2, let id = UUID(uuidString: parts[1]) else { return nil }
        switch parts[0] {
        case "limit": self = .limit(id)
        case "grant": self = .grantUsage(id)
        default: return nil
        }
    }
}

/// A DeviceActivity schedule expressed as plain date components.
public struct MonitoringWindow: Equatable, Sendable {
    public var start: DateComponents
    public var end: DateComponents
    public var repeats: Bool

    public init(start: DateComponents, end: DateComponents, repeats: Bool) {
        self.start = start
        self.end = end
        self.repeats = repeats
    }
}

/// Builds DeviceActivity windows that work around the framework's rules:
/// - intervals shorter than 15 minutes are rejected;
/// - a start equal to "now" can be booked for the next day, so starts are backdated;
/// - hour/minute/second components refer to the current day, so a session that
///   crosses midnight is split in two.
public enum MonitoringIntervals {
    public static let minimum = FocusConstants.minimumMonitoringInterval

    /// Windows whose end callbacks close a timer session ending at `end`.
    public static func session(now: Date, end: Date, calendar: Calendar = .current) -> [MonitoringWindow] {
        let startOfToday = calendar.startOfDay(for: now)
        guard let startOfTomorrow = calendar.date(byAdding: .day, value: 1, to: startOfToday) else { return [] }
        let endOfToday = startOfTomorrow.addingTimeInterval(-1)

        let firstEnd = min(end, endOfToday)
        let firstStart = max(startOfToday, min(now.addingTimeInterval(-60), firstEnd.addingTimeInterval(-minimum)))
        var windows = [
            MonitoringWindow(start: components(firstStart, calendar), end: components(firstEnd, calendar), repeats: false)
        ]

        if end > endOfToday {
            // The second part starts at 00:00, a time that has already passed today,
            // so DeviceActivity books it for tomorrow. It must still be 15 minutes long.
            let secondEnd = max(end, startOfTomorrow.addingTimeInterval(minimum))
            windows.append(
                MonitoringWindow(
                    start: DateComponents(hour: 0, minute: 0, second: 0),
                    end: components(secondEnd, calendar),
                    repeats: false
                )
            )
        }
        return windows
    }

    /// A daily repeating window for a schedule. Weekdays are checked by the
    /// monitor when the window starts, which keeps one activity per schedule.
    public static func schedule(_ schedule: FocusSchedule) -> MonitoringWindow {
        MonitoringWindow(
            start: DateComponents(hour: schedule.start.hour, minute: schedule.start.minute, second: 0),
            end: DateComponents(hour: schedule.end.hour, minute: schedule.end.minute, second: 0),
            repeats: true
        )
    }

    /// The whole day, repeating. Its usage events implement daily app limits.
    public static let dailyLimits = MonitoringWindow(
        start: DateComponents(hour: 0, minute: 0, second: 0),
        end: DateComponents(hour: 23, minute: 59, second: 59),
        repeats: true
    )

    /// A window of at least 15 minutes that contains `now` and ends today.
    public static func grant(now: Date, calendar: Calendar = .current) -> (window: MonitoringWindow, end: Date) {
        let startOfToday = calendar.startOfDay(for: now)
        let endOfToday = (calendar.date(byAdding: .day, value: 1, to: startOfToday) ?? now).addingTimeInterval(-1)
        var start = max(startOfToday, now.addingTimeInterval(-60))
        var end = start.addingTimeInterval(minimum + 60)
        if end > endOfToday {
            end = endOfToday
            start = max(startOfToday, end.addingTimeInterval(-(minimum + 60)))
        }
        return (MonitoringWindow(start: components(start, calendar), end: components(end, calendar), repeats: false), end)
    }

    static func components(_ date: Date, _ calendar: Calendar) -> DateComponents {
        calendar.dateComponents([.hour, .minute, .second], from: date)
    }

    /// Callbacks can arrive a little early or late. Within this tolerance of a
    /// window edge, the monitor trusts the callback over the clock.
    public static let callbackTolerance: TimeInterval = 120
}

/// A stable, local "yyyy-MM-dd" key for per-day records.
public enum DayKey {
    public static func string(for date: Date, calendar: Calendar = .current) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }
}
