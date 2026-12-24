import Foundation

/// Identifiers shared by the app and every extension.
///
/// The App Group and Safari extension identifiers are read from each target's
/// Info.plist (keys `FocusAppGroupIdentifier` and `FocusSafariExtensionIdentifier`,
/// filled from build settings in `project.yml`). Changing the bundle prefix in
/// `Config/Shared.xcconfig` therefore updates every process without code changes.
public enum FocusConstants {
    public static let defaultAppGroupIdentifier = "group.com.aryanvbw.focus"
    public static let defaultSafariExtensionIdentifier = "com.aryanvbw.focus.safari"

    public static var appGroupIdentifier: String {
        infoValue("FocusAppGroupIdentifier") ?? defaultAppGroupIdentifier
    }

    public static var safariExtensionIdentifier: String {
        infoValue("FocusSafariExtensionIdentifier") ?? defaultSafariExtensionIdentifier
    }

    /// Custom URL scheme used by widgets, notifications and the Mindful Pause flow.
    public static let urlScheme = "aryanvbwfocus"

    /// DeviceActivity rejects schedules shorter than 15 minutes (`intervalTooShort`).
    public static let minimumMonitoringInterval: TimeInterval = 15 * 60

    /// Screen Time accepts a limited number of domains in `webContent.blockedByFilter`.
    public static let maximumFilteredDomains = 50

    /// DeviceActivityCenter can monitor about 20 activities per app. Sessions use up
    /// to 2, limits 1 and unlock grants 1, which leaves room for these schedules.
    public static let maximumSchedules = 10
    public static let maximumLimits = 10

    /// Shortest timer session. Matches the DeviceActivity minimum so a session can
    /// always end on its own, even when the app is not running.
    public static let minimumSessionMinutes = 15
    public static let maximumSessionMinutes = 240

    /// False in the "Focus Free" build. Apple only grants the Screen Time
    /// (Family Controls) capability to paid developer accounts, so the free build
    /// leaves out app blocking, schedules and limits and can be signed with any
    /// Apple ID. Set by the `FocusScreenTimeEnabled` Info.plist key.
    public static var screenTimeAvailable: Bool {
        switch Bundle.main.object(forInfoDictionaryKey: "FocusScreenTimeEnabled") {
        case let value as Bool:
            return value
        case let value as String:
            return !["NO", "0", "FALSE"].contains(value.uppercased())
        default:
            return true
        }
    }

    private static func infoValue(_ key: String) -> String? {
        guard let value = Bundle.main.object(forInfoDictionaryKey: key) as? String,
              !value.isEmpty,
              !value.contains("$(") else { return nil }
        return value
    }
}
