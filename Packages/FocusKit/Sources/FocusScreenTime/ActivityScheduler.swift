#if os(iOS)
import DeviceActivity
import FamilyControls
import FocusCore
import Foundation
import ManagedSettings

/// Registers DeviceActivity schedules so restrictions start and end on time even
/// when Focus is not running. The callbacks land in the FocusMonitor extension.
public struct ActivityScheduler {
    private let center = DeviceActivityCenter()
    /// False in the Focus Free build, which has no Screen Time capability.
    private let enabled = FocusConstants.screenTimeAvailable

    public init() {}

    // MARK: Sessions

    /// Monitors the end of a timer session. Focus Mode (no end) needs no monitoring.
    public func startSession(_ session: FocusSession, now: Date = Date()) throws {
        guard enabled else { return }
        stopSession()
        guard let end = session.plannedEnd, end > now else { return }
        for (index, window) in MonitoringIntervals.session(now: now, end: end).enumerated() {
            try center.startMonitoring(name(.session(part: index)), during: schedule(window))
        }
    }

    public func stopSession() {
        guard enabled else { return }
        center.stopMonitoring(MonitoredActivity.sessionParts.map(name))
    }

    // MARK: Schedules

    /// Makes the monitored schedules match `schedules`, restarting only the ones
    /// that changed. Restarting fires an end callback, which the monitor ignores
    /// unless it matches a real window end.
    /// - Returns: schedules that could not be registered, with the reason.
    @discardableResult
    public func syncSchedules(_ schedules: [FocusSchedule]) -> [UUID: String] {
        guard enabled else { return [:] }
        var desired: [DeviceActivityName: DeviceActivitySchedule] = [:]
        var ids: [DeviceActivityName: UUID] = [:]
        for item in schedules where item.isEnabled && item.validationError == nil {
            let activity = name(.schedule(item.id))
            desired[activity] = schedule(MonitoringIntervals.schedule(item))
            ids[activity] = item.id
        }

        let current = center.activities.filter {
            if case .schedule = MonitoredActivity(rawValue: $0.rawValue) { return true }
            return false
        }
        let stale = current.filter { activity in
            guard let wanted = desired[activity] else { return true }
            return center.schedule(for: activity) != wanted
        }
        if !stale.isEmpty { center.stopMonitoring(stale) }

        var failures: [UUID: String] = [:]
        for (activity, wanted) in desired where stale.contains(activity) || !current.contains(activity) {
            do {
                try center.startMonitoring(activity, during: wanted)
            } catch {
                if let id = ids[activity] { failures[id] = Self.describe(error) }
            }
        }
        return failures
    }

    // MARK: Daily limits

    public func syncLimits(_ limits: [AppLimit]) throws {
        guard enabled else { return }
        let activity = name(.limits)
        var events: [DeviceActivityEvent.Name: DeviceActivityEvent] = [:]
        for limit in limits where limit.isEnabled {
            guard let selection = SelectionCodec.decode(limit.selectionData), !selection.isEmpty else { continue }
            events[DeviceActivityEvent.Name(MonitoredEvent.limit(limit.id).rawValue)] = DeviceActivityEvent(
                applications: selection.applicationTokens,
                categories: selection.categoryTokens,
                webDomains: selection.webDomainTokens,
                threshold: Self.threshold(minutes: limit.dailyMinutes),
                // Count today's earlier use too, so a limit set at 6 pm applies at once.
                includesPastActivity: true
            )
        }
        guard !events.isEmpty else {
            center.stopMonitoring([activity])
            return
        }
        if center.activities.contains(activity), center.events(for: activity) == events { return }
        center.stopMonitoring([activity])
        try center.startMonitoring(activity, during: schedule(MonitoringIntervals.dailyLimits), events: events)
    }

    // MARK: Temporary unlocks

    /// The grant ends after `usageMinutes` of use, or when its window ends.
    public func startGrant(_ grant: UnlockGrant, window: MonitoringWindow) throws {
        guard enabled else { return }
        let threshold = Self.threshold(minutes: grant.usageMinutes)
        let event: DeviceActivityEvent
        switch grant.kind {
        case .application:
            guard let token: ApplicationToken = SelectionCodec.decodeToken(grant.tokenData) else { throw SchedulerError.invalidToken }
            event = DeviceActivityEvent(applications: [token], threshold: threshold, includesPastActivity: false)
        case .category:
            guard let token: ActivityCategoryToken = SelectionCodec.decodeToken(grant.tokenData) else { throw SchedulerError.invalidToken }
            event = DeviceActivityEvent(categories: [token], threshold: threshold, includesPastActivity: false)
        case .webDomain:
            guard let token: WebDomainToken = SelectionCodec.decodeToken(grant.tokenData) else { throw SchedulerError.invalidToken }
            event = DeviceActivityEvent(webDomains: [token], threshold: threshold, includesPastActivity: false)
        }
        try center.startMonitoring(
            name(.grant(grant.id)),
            during: schedule(window),
            events: [DeviceActivityEvent.Name(MonitoredEvent.grantUsage(grant.id).rawValue): event]
        )
    }

    public func stopGrant(_ id: UUID) {
        guard enabled else { return }
        center.stopMonitoring([name(.grant(id))])
    }

    /// Stops grant activities that no longer have a stored grant.
    public func stopGrants(except active: Set<UUID>) {
        guard enabled else { return }
        let stale = center.activities.filter {
            guard case .grant(let id) = MonitoredActivity(rawValue: $0.rawValue) else { return false }
            return !active.contains(id)
        }
        if !stale.isEmpty { center.stopMonitoring(stale) }
    }

    public func stopAll() {
        guard enabled else { return }
        center.stopMonitoring()
    }

    public var monitoredActivityCount: Int { enabled ? center.activities.count : 0 }

    // MARK: Helpers

    public enum SchedulerError: LocalizedError {
        case invalidToken

        public var errorDescription: String? {
            switch self {
            case .invalidToken: "Screen Time could not read this app. Pick it again."
            }
        }
    }

    static func threshold(minutes: Int) -> DateComponents {
        let total = max(1, minutes)
        return DateComponents(hour: total / 60, minute: total % 60)
    }

    /// A user-facing explanation of a DeviceActivity error.
    public static func describe(_ error: Error) -> String {
        if let monitoring = error as? DeviceActivityCenter.MonitoringError {
            switch monitoring {
            case .intervalTooShort: return "Screen Time needs at least 15 minutes."
            case .intervalTooLong: return "This window is too long for Screen Time."
            case .excessiveActivities: return "Too many schedules are active. Turn one off."
            case .invalidDateComponents: return "Screen Time rejected this time window."
            case .unauthorized: return "Screen Time access is off. Turn it on in Settings."
            @unknown default: return monitoring.localizedDescription
            }
        }
        return error.localizedDescription
    }

    private func name(_ activity: MonitoredActivity) -> DeviceActivityName {
        DeviceActivityName(activity.rawValue)
    }

    private func schedule(_ window: MonitoringWindow) -> DeviceActivitySchedule {
        DeviceActivitySchedule(intervalStart: window.start, intervalEnd: window.end, repeats: window.repeats)
    }
}
#endif
