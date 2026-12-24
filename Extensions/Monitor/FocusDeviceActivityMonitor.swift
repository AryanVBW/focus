import DeviceActivity
import FocusCore
import FocusScreenTime
import Foundation
import UserNotifications

/// Runs when DeviceActivity windows start or end and when usage thresholds are
/// reached, even if the Focus app is not running. It has about 6 MB of memory,
/// so all logic lives in `MonitorEventHandler` and only small state is read.
final class FocusDeviceActivityMonitor: DeviceActivityMonitor {
    override func intervalDidStart(for activity: DeviceActivityName) {
        super.intervalDidStart(for: activity)
        MonitorEventHandler().intervalDidStart(activity.rawValue)
    }

    override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        MonitorEventHandler().intervalDidEnd(activity.rawValue)
    }

    override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        guard let limit = MonitorEventHandler().eventDidReachThreshold(event.rawValue),
              SharedStore.shared.settings.limitAlerts else { return }
        notify(
            id: "focus.limit.\(limit.id.uuidString)",
            title: "Daily limit reached",
            body: "You've used your \(limit.dailyMinutes) min for \(limit.name) today. It unlocks at midnight."
        )
    }

    private func notify(id: String, title: String, body: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: id, content: content, trigger: nil), withCompletionHandler: nil)
    }
}
