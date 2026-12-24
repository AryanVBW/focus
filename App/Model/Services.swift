import ActivityKit
import FocusCore
import Foundation
import OSLog
import UserNotifications

private let log = Logger(subsystem: "com.aryanvbw.focus", category: "LiveActivity")

/// Local notifications. Android's notifications never appeared on Android 13+
/// because POST_NOTIFICATIONS was not declared; here they are requested during
/// onboarding and every message is optional in Settings.
@MainActor
enum NotificationService {
    static let sessionEnd = "focus.session.end"
    static let breakEnd = "focus.break.end"

    static func requestAuthorization() async -> Bool {
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    static func isAllowed() async -> Bool {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        switch settings.authorizationStatus {
        case .authorized, .provisional, .ephemeral: return true
        default: return false
        }
    }

    static func scheduleSessionEnd(_ session: FocusSession, settings: FocusSettings) {
        cancel([sessionEnd])
        guard settings.notifySessionEnd, let end = session.plannedEnd, end > Date() else { return }
        let content = UNMutableNotificationContent()
        content.title = "Focus session complete"
        content.body = settings.motivationalQuotes
            ? FocusMessages.randomQuote()
            : "Nice work. Your apps are unlocked; take a short break."
        content.sound = .default
        content.userInfo = ["route": "\(FocusConstants.urlScheme)://timer"]
        add(sessionEnd, content: content, at: end)
    }

    static func scheduleBreakEnd(at date: Date, long: Bool) {
        cancel([breakEnd])
        let content = UNMutableNotificationContent()
        content.title = long ? "Long break is over" : "Break is over"
        content.body = "Ready for the next focus session?"
        content.sound = .default
        content.userInfo = ["route": "\(FocusConstants.urlScheme)://timer"]
        add(breakEnd, content: content, at: date)
    }

    static func cancelSessionNotifications() { cancel([sessionEnd]) }
    static func cancelBreakNotifications() { cancel([breakEnd]) }

    static func cancelAll() {
        UNUserNotificationCenter.current().removeAllPendingNotificationRequests()
    }

    private static func add(_ identifier: String, content: UNMutableNotificationContent, at date: Date) {
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, date.timeIntervalSinceNow), repeats: false)
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: identifier, content: content, trigger: trigger), withCompletionHandler: nil)
    }

    private static func cancel(_ identifiers: [String]) {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: identifiers)
    }
}

/// The Lock Screen / Dynamic Island countdown for a running session.
@MainActor
enum LiveActivityService {
    static func start(for session: FocusSession) {
        endAll()
        guard ActivityAuthorizationInfo().areActivitiesEnabled else {
            log.notice("Live Activities are turned off for Focus")
            return
        }
        let attributes = FocusActivityAttributes(startedAt: session.startedAt, intention: session.intention)
        let state = FocusActivityAttributes.ContentState(endsAt: session.plannedEnd, isStrict: session.strict)
        do {
            let activity = try Activity.request(attributes: attributes, content: ActivityContent(state: state, staleDate: session.plannedEnd))
            log.info("Started Live Activity \(activity.id, privacy: .public)")
        } catch {
            log.error("Could not start the Live Activity: \(error.localizedDescription, privacy: .public)")
        }
    }

    static func endAll() {
        // Capture the IDs now: the task runs later, after a new activity may have
        // been requested, and must not end that one.
        let ids = Set(Activity<FocusActivityAttributes>.activities.map(\.id))
        guard !ids.isEmpty else { return }
        Task {
            for activity in Activity<FocusActivityAttributes>.activities where ids.contains(activity.id) {
                await activity.end(nil, dismissalPolicy: .immediate)
            }
        }
    }

    /// Makes the Live Activity match the session after the app was in the background.
    static func sync(with session: FocusSession?) {
        let running = Activity<FocusActivityAttributes>.activities
        if let session, session.isRunning(at: Date()) {
            let matches = running.contains { abs($0.attributes.startedAt.timeIntervalSince(session.startedAt)) < 1 }
            if !matches { start(for: session) }
        } else if !running.isEmpty {
            endAll()
        }
    }
}
