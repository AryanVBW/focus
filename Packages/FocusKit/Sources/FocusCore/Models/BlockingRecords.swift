import Foundation

/// A daily time limit for a set of apps, categories or websites
/// (Android: AppLimitsActivity, which was never reachable).
public struct AppLimit: Codable, Identifiable, Equatable, Sendable {
    public var id: UUID
    public var name: String
    public var dailyMinutes: Int
    public var isEnabled: Bool
    /// A JSON-encoded `FamilyActivitySelection`. Kept opaque here so FocusCore does
    /// not depend on FamilyControls.
    public var selectionData: Data
    /// Apps + categories + websites in the selection, for display without decoding.
    public var itemCount: Int

    public init(
        id: UUID = UUID(),
        name: String,
        dailyMinutes: Int,
        isEnabled: Bool = true,
        selectionData: Data = Data(),
        itemCount: Int = 0
    ) {
        self.id = id
        self.name = name
        self.dailyMinutes = dailyMinutes
        self.isEnabled = isEnabled
        self.selectionData = selectionData
        self.itemCount = itemCount
    }

    public static let minuteOptions = [5, 10, 15, 20, 30, 45, 60, 90, 120, 180]
}

/// A short unlock granted from a shield ("Unlock for 5 minutes").
///
/// Screen Time cannot schedule anything shorter than 15 minutes, so the grant is
/// measured in minutes of use (a DeviceActivity usage threshold) and is capped by
/// a 15-minute window, after which the shield always returns.
public struct UnlockGrant: Codable, Identifiable, Equatable, Sendable {
    public enum TokenKind: String, Codable, Sendable {
        case application, category, webDomain
    }

    public var id: UUID
    public var kind: TokenKind
    /// JSON-encoded Screen Time token.
    public var tokenData: Data
    public var createdAt: Date
    public var usageMinutes: Int
    public var expiresAt: Date

    public init(id: UUID = UUID(), kind: TokenKind, tokenData: Data, createdAt: Date, usageMinutes: Int, expiresAt: Date) {
        self.id = id
        self.kind = kind
        self.tokenData = tokenData
        self.createdAt = createdAt
        self.usageMinutes = usageMinutes
        self.expiresAt = expiresAt
    }

    public func isActive(at now: Date) -> Bool { now < expiresAt }
}

/// Lets an app open without another Mindful Pause until `expiresAt`. Without it,
/// opening the app from the pause screen would trigger the automation again.
public struct LaunchPass: Codable, Equatable, Sendable {
    public var app: DistractingApp
    public var expiresAt: Date

    public init(app: DistractingApp, expiresAt: Date) {
        self.app = app
        self.expiresAt = expiresAt
    }
}

/// Something that happened, appended to a log shared by all processes.
/// Progress and Home stats are computed from this log.
public struct ActivityEvent: Codable, Identifiable, Equatable, Sendable {
    public enum Kind: String, Codable, Sendable {
        case sessionStarted
        case sessionCompleted
        case sessionEndedEarly
        /// A shield was displayed over an app or website.
        case shieldShown
        case shieldClosed
        case temporaryUnlock
        case interventionShown
        /// The user chose not to open the app after a Mindful Pause.
        case interventionResisted
        case interventionContinued
        /// The web blocker stopped a Short, Reel or feed from opening.
        case webBlocked
        case limitReached
        case scheduleStarted
        case scheduleEnded
    }

    public var id: UUID
    public var date: Date
    public var kind: Kind
    /// App, site or schedule name. Never a URL or page content.
    public var detail: String?

    public init(id: UUID = UUID(), date: Date = Date(), kind: Kind, detail: String? = nil) {
        self.id = id
        self.date = date
        self.kind = kind
        self.detail = detail
    }

    /// Counted as "Blocked" on Home and Progress.
    public var isBlockedAttempt: Bool {
        switch kind {
        case .shieldShown, .webBlocked, .interventionResisted: true
        default: false
        }
    }
}

/// What the widgets show. The app recomputes it whenever its data changes.
public struct WidgetSnapshot: Codable, Equatable, Sendable {
    public var updatedAt: Date
    public var focusActive: Bool
    public var sessionStartedAt: Date?
    public var sessionEndsAt: Date?
    public var todayFocusMinutes: Int
    public var dailyGoalMinutes: Int
    public var streakDays: Int
    public var blockedToday: Int

    public init(
        updatedAt: Date,
        focusActive: Bool,
        sessionStartedAt: Date?,
        sessionEndsAt: Date?,
        todayFocusMinutes: Int,
        dailyGoalMinutes: Int,
        streakDays: Int,
        blockedToday: Int
    ) {
        self.updatedAt = updatedAt
        self.focusActive = focusActive
        self.sessionStartedAt = sessionStartedAt
        self.sessionEndsAt = sessionEndsAt
        self.todayFocusMinutes = todayFocusMinutes
        self.dailyGoalMinutes = dailyGoalMinutes
        self.streakDays = streakDays
        self.blockedToday = blockedToday
    }

    public static let placeholder = WidgetSnapshot(
        updatedAt: Date(),
        focusActive: false,
        sessionStartedAt: nil,
        sessionEndsAt: nil,
        todayFocusMinutes: 42,
        dailyGoalMinutes: 60,
        streakDays: 5,
        blockedToday: 12
    )

    public var goalProgress: Double {
        guard dailyGoalMinutes > 0 else { return 0 }
        return min(1, Double(todayFocusMinutes) / Double(dailyGoalMinutes))
    }
}
