import Foundation

/// Totals for one calendar day.
public struct DaySummary: Identifiable, Equatable, Sendable {
    public var day: Date
    public var focusSeconds: TimeInterval
    public var completedSessions: Int
    public var blockedAttempts: Int

    public var id: Date { day }
    public var focusMinutes: Int { Int(focusSeconds / 60) }
}

/// Real statistics computed from the session history and the event log.
/// (On Android these numbers were hard-coded placeholders: "127", "2h 45m", "7", "85%".)
public struct FocusStatsCalculator: Sendable {
    public var calendar: Calendar

    /// A day counts toward the streak with a completed timer session or at least
    /// this much focus time.
    public static let streakMinimumSeconds: TimeInterval = 15 * 60

    public init(calendar: Calendar = .current) {
        self.calendar = calendar
    }

    // MARK: Focus time

    /// Focus seconds per day start, splitting sessions that cross midnight.
    public func focusByDay(sessions: [FocusSession], now: Date) -> [Date: TimeInterval] {
        var totals: [Date: TimeInterval] = [:]
        for session in sessions {
            let interval = session.activeInterval(now: now)
            guard interval.duration > 0 else { continue }
            var cursor = interval.start
            while cursor < interval.end {
                let day = calendar.startOfDay(for: cursor)
                guard let next = calendar.date(byAdding: .day, value: 1, to: day) else { break }
                let segmentEnd = min(next, interval.end)
                totals[day, default: 0] += segmentEnd.timeIntervalSince(cursor)
                cursor = segmentEnd
            }
        }
        return totals
    }

    public func focusSeconds(on day: Date, sessions: [FocusSession], now: Date) -> TimeInterval {
        focusByDay(sessions: sessions, now: now)[calendar.startOfDay(for: day)] ?? 0
    }

    public func completedByDay(sessions: [FocusSession]) -> [Date: Int] {
        var result: [Date: Int] = [:]
        for session in sessions where session.kind == .timer && session.isCompleted {
            result[calendar.startOfDay(for: session.endedAt ?? session.startedAt), default: 0] += 1
        }
        return result
    }

    // MARK: Daily series

    public func summaries(days: Int, endingOn end: Date, sessions: [FocusSession], events: [ActivityEvent], now: Date) -> [DaySummary] {
        let focus = focusByDay(sessions: sessions, now: now)
        let completed = completedByDay(sessions: sessions)
        var blocked: [Date: Int] = [:]
        for event in events where event.isBlockedAttempt {
            blocked[calendar.startOfDay(for: event.date), default: 0] += 1
        }
        let lastDay = calendar.startOfDay(for: end)
        return (0..<max(0, days)).reversed().compactMap { offset in
            guard let day = calendar.date(byAdding: .day, value: -offset, to: lastDay) else { return nil }
            return DaySummary(
                day: day,
                focusSeconds: focus[day] ?? 0,
                completedSessions: completed[day] ?? 0,
                blockedAttempts: blocked[day] ?? 0
            )
        }
    }

    // MARK: Streaks

    private func qualifyingDays(sessions: [FocusSession], now: Date) -> Set<Date> {
        let focus = focusByDay(sessions: sessions, now: now)
        let completed = completedByDay(sessions: sessions)
        var days = Set(focus.filter { $0.value >= Self.streakMinimumSeconds }.keys)
        days.formUnion(completed.filter { $0.value > 0 }.keys)
        return days
    }

    /// Consecutive qualifying days ending today. If today does not qualify yet,
    /// the streak that ended yesterday is still shown as alive.
    public func currentStreak(sessions: [FocusSession], now: Date) -> Int {
        let days = qualifyingDays(sessions: sessions, now: now)
        var day = calendar.startOfDay(for: now)
        if !days.contains(day) {
            guard let yesterday = calendar.date(byAdding: .day, value: -1, to: day) else { return 0 }
            day = yesterday
        }
        var streak = 0
        while days.contains(day) {
            streak += 1
            guard let previous = calendar.date(byAdding: .day, value: -1, to: day) else { break }
            day = previous
        }
        return streak
    }

    public func longestStreak(sessions: [FocusSession], now: Date) -> Int {
        let days = qualifyingDays(sessions: sessions, now: now).sorted()
        var longest = 0
        var run = 0
        var previous: Date?
        for day in days {
            if let previous, let expected = calendar.date(byAdding: .day, value: 1, to: previous), expected == day {
                run += 1
            } else {
                run = 1
            }
            longest = max(longest, run)
            previous = day
        }
        return longest
    }

    // MARK: Insights (Android Progress tab: "Best Focus Day", "Longest Session")

    /// Weekday (1 = Sunday) with the most focus over the last `lookbackDays`.
    public func bestWeekday(sessions: [FocusSession], now: Date, lookbackDays: Int = 28) -> Int? {
        let cutoff = calendar.date(byAdding: .day, value: -lookbackDays, to: calendar.startOfDay(for: now)) ?? now
        var totals: [Int: TimeInterval] = [:]
        for (day, seconds) in focusByDay(sessions: sessions, now: now) where day >= cutoff && seconds > 0 {
            totals[calendar.component(.weekday, from: day), default: 0] += seconds
        }
        return totals.max { $0.value == $1.value ? $0.key > $1.key : $0.value < $1.value }?.key
    }

    public func longestSession(sessions: [FocusSession], now: Date) -> TimeInterval {
        sessions.map { $0.elapsed(at: now) }.max() ?? 0
    }

    public func blockedAttempts(on day: Date, events: [ActivityEvent]) -> Int {
        let start = calendar.startOfDay(for: day)
        guard let end = calendar.date(byAdding: .day, value: 1, to: start) else { return 0 }
        return events.filter { $0.isBlockedAttempt && $0.date >= start && $0.date < end }.count
    }

    public struct InterventionSummary: Equatable, Sendable {
        public var resisted: Int
        public var continued: Int
        public var total: Int { resisted + continued }
        /// Share of pauses after which the user did not open the app.
        public var resistRate: Double? { total > 0 ? Double(resisted) / Double(total) : nil }
    }

    public func interventions(events: [ActivityEvent], since: Date) -> InterventionSummary {
        var summary = InterventionSummary(resisted: 0, continued: 0)
        for event in events where event.date >= since {
            if event.kind == .interventionResisted { summary.resisted += 1 }
            if event.kind == .interventionContinued { summary.continued += 1 }
        }
        return summary
    }
}

/// Human-readable durations: "45m", "2h 05m", "0m".
public enum DurationText {
    public static func short(_ seconds: TimeInterval) -> String {
        let totalMinutes = max(0, Int(seconds / 60))
        let hours = totalMinutes / 60
        let minutes = totalMinutes % 60
        if hours == 0 { return "\(minutes)m" }
        return String(format: "%dh %02dm", hours, minutes)
    }

    /// "12:05" or "1:02:05" for countdowns.
    public static func clock(_ seconds: TimeInterval) -> String {
        let total = max(0, Int(seconds.rounded(.up)))
        let h = total / 3600
        let m = (total % 3600) / 60
        let s = total % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%02d:%02d", m, s)
    }
}
