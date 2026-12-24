import Foundation

/// Rules for the Mindful Pause that runs when a Shortcuts automation reports that
/// a distracting app was opened (the iOS replacement for Android's FocusDisruptActivity).
public enum InterceptPolicy {
    public enum Decision: Equatable, Sendable {
        /// The user already chose to open the app; let it through silently.
        case allow(until: Date)
        /// Show the pause screen.
        case pause
    }

    public static func decision(for app: DistractingApp, passes: [LaunchPass], now: Date) -> Decision {
        if let pass = passes.first(where: { $0.app == app && $0.expiresAt > now }) {
            return .allow(until: pass.expiresAt)
        }
        return .pause
    }

    /// Grants a pass for `minutes`, replacing any earlier pass for the same app and
    /// dropping expired ones.
    public static func granting(_ app: DistractingApp, minutes: Int, to passes: [LaunchPass], now: Date) -> [LaunchPass] {
        var result = pruned(passes, now: now).filter { $0.app != app }
        result.append(LaunchPass(app: app, expiresAt: now.addingTimeInterval(TimeInterval(max(1, minutes) * 60))))
        return result
    }

    public static func pruned(_ passes: [LaunchPass], now: Date) -> [LaunchPass] {
        passes.filter { $0.expiresAt > now }
    }

    /// Choices offered after the breathing pause, mirroring the intentions people
    /// usually have (one sec and Clearspace use the same idea).
    public enum Intention: String, CaseIterable, Sendable, Identifiable {
        case messages
        case specificThing
        case breakTime
        case habit

        public var id: String { rawValue }

        public var title: String {
            switch self {
            case .messages: "Reply to messages"
            case .specificThing: "Look up something specific"
            case .breakTime: "Take a planned break"
            case .habit: "Honestly, just habit"
            }
        }

        public var symbolName: String {
            switch self {
            case .messages: "bubble.left.and.bubble.right"
            case .specificThing: "magnifyingglass"
            case .breakTime: "cup.and.saucer"
            case .habit: "arrow.triangle.2.circlepath"
            }
        }

        /// Minutes of access the intention unlocks. Habit unlocks nothing; the
        /// screen then encourages closing the app.
        public func minutes(default defaultMinutes: Int) -> Int? {
            switch self {
            case .messages: min(defaultMinutes, 5)
            case .specificThing: defaultMinutes
            case .breakTime: max(defaultMinutes, 15)
            case .habit: nil
            }
        }
    }
}
