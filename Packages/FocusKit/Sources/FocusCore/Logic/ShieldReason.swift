import Foundation

/// Why an app or website is shielded. The shield extensions resolve it from the
/// shared state and use it for the shield text and buttons.
public enum ShieldReason: Equatable, Sendable {
    /// A timer session (with end) or Focus Mode (no end).
    case session(endsAt: Date?, strict: Bool)
    case schedule(name: String, endsAt: Date?)
    case limit(name: String, minutes: Int)
    /// Picked under "Always blocked".
    case always

    public var title: String {
        switch self {
        case .session(let endsAt, _): endsAt == nil ? "Focus Mode is on" : "You're in a focus session"
        case .schedule(let name, _): "\(name) is running"
        case .limit: "Daily limit reached"
        case .always: "Blocked by Focus"
        }
    }

    public func subtitle(appName: String?, now: Date, calendar: Calendar = .current) -> String {
        let subject = appName ?? "This app"
        switch self {
        case .session(let endsAt, _):
            if let endsAt {
                let minutes = max(1, Int((endsAt.timeIntervalSince(now) / 60).rounded(.up)))
                return "\(subject) is paused for \(minutes) more min. Stay with it."
            }
            return "\(subject) is paused until you turn Focus Mode off."
        case .schedule(_, let endsAt):
            if let endsAt {
                return "\(subject) is paused until \(Self.timeText(endsAt, calendar: calendar))."
            }
            return "\(subject) is paused during this schedule."
        case .limit(let name, let minutes):
            return "You've used your \(minutes) min for \(name) today. It unlocks at midnight."
        case .always:
            return "You chose to keep \(appName ?? "this") blocked at all times."
        }
    }

    /// Whether a shield may offer "Unlock for N minutes".
    public func allowsTemporaryUnlock(settings: FocusSettings) -> Bool {
        guard settings.temporaryUnlockAvailable else { return false }
        switch self {
        case .session(_, let strict): return !strict
        case .schedule, .limit: return true
        case .always: return false
        }
    }

    static func timeText(_ date: Date, calendar: Calendar) -> String {
        let formatter = DateFormatter()
        formatter.calendar = calendar
        formatter.timeZone = calendar.timeZone
        formatter.locale = Locale.current
        formatter.dateStyle = .none
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }
}

/// Short lines shown on shields, the Mindful Pause and during sessions
/// (Android setting: "Motivation Quotes").
public enum FocusMessages {
    public static let quotes: [String] = [
        "The feed is endless. Your evening isn't.",
        "One less scroll, one more thing done.",
        "Attention is what you spend your life with.",
        "Boredom is where good ideas start.",
        "You opened this out of habit. Habits can change.",
        "Future you will be glad you stopped here.",
        "Nothing in that feed needs you right now.",
        "Deep work is rare. That's why it's valuable.",
        "Two minutes of scrolling rarely stays two minutes.",
        "Put the phone down and look up for a bit.",
        "Small breaks from the feed add up to whole hours.",
        "Finish one thing before starting the next video.",
    ]

    /// A quote that changes daily but stays stable within a day.
    public static func quote(for date: Date, calendar: Calendar = .current) -> String {
        let day = calendar.ordinality(of: .day, in: .era, for: date) ?? 0
        return quotes[abs(day) % quotes.count]
    }

    public static func randomQuote() -> String {
        quotes.randomElement() ?? quotes[0]
    }

    /// Home greeting, as on Android ("Good morning!" before 12, afternoon before 17).
    public static func greeting(for date: Date, calendar: Calendar = .current) -> String {
        let hour = calendar.component(.hour, from: date)
        if hour < 12 { return "Good morning" }
        if hour < 17 { return "Good afternoon" }
        return "Good evening"
    }
}
