import Foundation

/// One period of focus. Timer sessions have a planned end; Focus Mode (the big
/// button on Home) runs until the user turns it off.
public struct FocusSession: Codable, Equatable, Sendable, Identifiable {
    public enum Kind: String, Codable, Sendable {
        /// Started from the Timer tab, Shortcuts or a widget, with a fixed length.
        case timer
        /// Focus Mode switched on from Home, runs until switched off.
        case manual
        /// Started by an iOS Focus (Work, Study...) through a Focus filter.
        case focusFilter
    }

    public enum Outcome: String, Codable, Sendable {
        /// The timer reached its end, or Focus Mode was switched off by the user.
        case completed
        /// A timer session was stopped before its planned end.
        case endedEarly
    }

    public var id: UUID
    public var kind: Kind
    public var startedAt: Date
    public var plannedEnd: Date?
    public var endedAt: Date?
    public var outcome: Outcome?
    /// What the user wanted to focus on, shown in the Live Activity.
    public var intention: String?
    /// Captured at start so changing the setting mid-session has no effect.
    public var strict: Bool

    public init(
        id: UUID = UUID(),
        kind: Kind,
        startedAt: Date,
        plannedEnd: Date? = nil,
        intention: String? = nil,
        strict: Bool = false
    ) {
        self.id = id
        self.kind = kind
        self.startedAt = startedAt
        self.plannedEnd = plannedEnd
        self.intention = intention
        self.strict = strict
    }

    public static func timer(minutes: Int, startingAt start: Date, intention: String? = nil, strict: Bool) -> FocusSession {
        FocusSession(
            kind: .timer,
            startedAt: start,
            plannedEnd: start.addingTimeInterval(TimeInterval(minutes * 60)),
            intention: intention,
            strict: strict
        )
    }

    public var isFinished: Bool { endedAt != nil }

    /// Running means not finished and, for timers, before the planned end.
    public func isRunning(at now: Date) -> Bool {
        guard endedAt == nil else { return false }
        if let plannedEnd { return now < plannedEnd }
        return true
    }

    /// A timer that passed its end without being closed (for example while the
    /// app was not running).
    public func hasExpired(at now: Date) -> Bool {
        guard endedAt == nil, let plannedEnd else { return false }
        return now >= plannedEnd
    }

    public var plannedDuration: TimeInterval? {
        plannedEnd.map { $0.timeIntervalSince(startedAt) }
    }

    public func remaining(at now: Date) -> TimeInterval? {
        plannedEnd.map { max(0, $0.timeIntervalSince(now)) }
    }

    /// 0...1 progress for timer sessions.
    public func progress(at now: Date) -> Double? {
        guard let total = plannedDuration, total > 0 else { return nil }
        return min(1, max(0, now.timeIntervalSince(startedAt) / total))
    }

    /// The interval actually spent focusing, up to `now` for running sessions.
    public func activeInterval(now: Date) -> DateInterval {
        var end = endedAt ?? now
        if let plannedEnd { end = min(end, plannedEnd) }
        return DateInterval(start: startedAt, end: max(startedAt, end))
    }

    public func elapsed(at now: Date) -> TimeInterval {
        activeInterval(now: now).duration
    }

    /// Closes the session. Timers that stop before their end are `endedEarly`.
    public func finished(at date: Date) -> FocusSession {
        var copy = self
        let end = plannedEnd.map { min(date, $0) } ?? date
        copy.endedAt = max(startedAt, end)
        if let plannedEnd, date < plannedEnd.addingTimeInterval(-1) {
            copy.outcome = .endedEarly
        } else {
            copy.outcome = .completed
        }
        return copy
    }

    public var isCompleted: Bool { outcome == .completed }
}
