import Foundation

/// Every user preference, stored as one JSON blob in the App Group so the app,
/// the Screen Time extensions and the Safari extension read the same values.
///
/// Decoding is tolerant: a missing or malformed key falls back to its default, so
/// adding a setting in an update never wipes the user's configuration.
public struct FocusSettings: Codable, Equatable, Sendable {
    // MARK: Focus sessions (Android: timer_length, short/long_break_length)
    public var sessionMinutes: Int = 25
    public var shortBreakMinutes: Int = 5
    public var longBreakMinutes: Int = 15
    public var sessionsBeforeLongBreak: Int = 4
    public var dailyGoalMinutes: Int = 60

    // MARK: Blocking
    /// Strict sessions cannot be ended early, offer no temporary unlock and
    /// prevent app deletion while they run.
    public var strictMode: Bool = false
    /// Shows "Unlock for N minutes" on shields (Android: "Continue Anyway").
    public var allowTemporaryUnlock: Bool = true
    public var temporaryUnlockMinutes: Int = 5
    /// Apple's adult-content web filter, applied all the time.
    public var blockAdultContent: Bool = false
    /// Custom domains blocked during focus (Android: Block tab "Custom URL").
    public var blockedWebsites: [String] = []
    /// Domain bundles blocked during focus (Android: Block tab categories).
    public var blockedWebsiteCategories: Set<WebsiteCategory> = []

    // MARK: Shorts & Reels on the web
    public var web: WebProtection = WebProtection()

    // MARK: Mindful Pause (Shortcuts automation)
    /// Length of the breathing pause before an app opens.
    public var pauseSeconds: Int = 8
    /// How long an app stays open without another pause after the user chooses
    /// to continue.
    public var passMinutes: Int = 10

    // MARK: Notifications (Android: motivation_quotes_enabled, break_reminders_enabled)
    public var notifySessionEnd: Bool = true
    public var breakReminders: Bool = true
    public var motivationalQuotes: Bool = true
    public var limitAlerts: Bool = true

    // MARK: Appearance
    public var appearance: Appearance = .system

    public init() {}

    public enum Appearance: String, Codable, CaseIterable, Sendable, Identifiable {
        case system, light, dark
        public var id: String { rawValue }
        public var title: String {
            switch self {
            case .system: "System"
            case .light: "Light"
            case .dark: "Dark"
            }
        }
    }

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let d = FocusSettings()
        sessionMinutes = c.value(.sessionMinutes, default: d.sessionMinutes)
        shortBreakMinutes = c.value(.shortBreakMinutes, default: d.shortBreakMinutes)
        longBreakMinutes = c.value(.longBreakMinutes, default: d.longBreakMinutes)
        sessionsBeforeLongBreak = c.value(.sessionsBeforeLongBreak, default: d.sessionsBeforeLongBreak)
        dailyGoalMinutes = c.value(.dailyGoalMinutes, default: d.dailyGoalMinutes)
        strictMode = c.value(.strictMode, default: d.strictMode)
        allowTemporaryUnlock = c.value(.allowTemporaryUnlock, default: d.allowTemporaryUnlock)
        temporaryUnlockMinutes = c.value(.temporaryUnlockMinutes, default: d.temporaryUnlockMinutes)
        blockAdultContent = c.value(.blockAdultContent, default: d.blockAdultContent)
        blockedWebsites = c.value(.blockedWebsites, default: d.blockedWebsites)
        blockedWebsiteCategories = c.value(.blockedWebsiteCategories, default: d.blockedWebsiteCategories)
        web = c.value(.web, default: d.web)
        pauseSeconds = c.value(.pauseSeconds, default: d.pauseSeconds)
        passMinutes = c.value(.passMinutes, default: d.passMinutes)
        notifySessionEnd = c.value(.notifySessionEnd, default: d.notifySessionEnd)
        breakReminders = c.value(.breakReminders, default: d.breakReminders)
        motivationalQuotes = c.value(.motivationalQuotes, default: d.motivationalQuotes)
        limitAlerts = c.value(.limitAlerts, default: d.limitAlerts)
        appearance = c.value(.appearance, default: d.appearance)
    }

    /// Temporary unlocks are never offered in strict mode.
    public var temporaryUnlockAvailable: Bool { allowTemporaryUnlock && !strictMode }
}

/// Which short-video surfaces the web blockers remove. Applies to Safari (through
/// the Focus Safari extension) and to the in-app Focus Browser.
public struct WebProtection: Codable, Equatable, Sendable {
    public var youtubeShorts: Bool = true
    public var instagramReels: Bool = true
    public var facebookReels: Bool = true
    /// TikTok's web app is almost entirely the For You feed, so it is blocked whole.
    public var tiktok: Bool = true
    public var snapchatSpotlight: Bool = true
    /// Opens `/shorts/ID` links as a normal video (`/watch?v=ID`) instead of
    /// blocking them, so a Short a friend sends still plays but cannot be swiped.
    public var redirectShorts: Bool = true
    /// When on, the web blockers only act while Focus Mode is on.
    public var onlyDuringFocus: Bool = false

    public init() {}

    public init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let d = WebProtection()
        youtubeShorts = c.value(.youtubeShorts, default: d.youtubeShorts)
        instagramReels = c.value(.instagramReels, default: d.instagramReels)
        facebookReels = c.value(.facebookReels, default: d.facebookReels)
        tiktok = c.value(.tiktok, default: d.tiktok)
        snapchatSpotlight = c.value(.snapchatSpotlight, default: d.snapchatSpotlight)
        redirectShorts = c.value(.redirectShorts, default: d.redirectShorts)
        onlyDuringFocus = c.value(.onlyDuringFocus, default: d.onlyDuringFocus)
    }

    public func isEnabled(_ app: DistractingApp) -> Bool {
        switch app {
        case .youtube: youtubeShorts
        case .instagram: instagramReels
        case .facebook: facebookReels
        case .tiktok: tiktok
        case .snapchat: snapchatSpotlight
        case .x, .reddit: false
        }
    }

    public mutating func setEnabled(_ enabled: Bool, for app: DistractingApp) {
        switch app {
        case .youtube: youtubeShorts = enabled
        case .instagram: instagramReels = enabled
        case .facebook: facebookReels = enabled
        case .tiktok: tiktok = enabled
        case .snapchat: snapchatSpotlight = enabled
        case .x, .reddit: break
        }
    }
}

extension KeyedDecodingContainer {
    /// Decodes `key`, falling back to `fallback` when the key is missing or invalid.
    func value<T: Decodable>(_ key: Key, default fallback: T) -> T {
        guard let value = try? decodeIfPresent(T.self, forKey: key) else { return fallback }
        return value
    }
}
