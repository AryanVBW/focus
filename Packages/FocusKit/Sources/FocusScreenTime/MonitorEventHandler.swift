#if os(iOS)
import FamilyControls
import FocusCore
import Foundation
import ManagedSettings

/// The logic behind the DeviceActivityMonitor extension, kept here so the
/// extension itself stays a thin, low-memory forwarder.
///
/// DeviceActivity also fires end callbacks when an activity is stopped or
/// restarted (for example after the user edits a schedule). Each handler therefore
/// checks the clock and only acts on callbacks that match a real window edge.
public struct MonitorEventHandler {
    private let shared: SharedStore
    private let calendar: Calendar
    private let tolerance = MonitoringIntervals.callbackTolerance

    public init(shared: SharedStore = .shared, calendar: Calendar = .current) {
        self.shared = shared
        self.calendar = calendar
    }

    private var engine: ShieldEngine { ShieldEngine(shared: shared, calendar: calendar) }

    public func intervalDidStart(_ rawName: String, now: Date = Date()) {
        guard case .schedule(let id) = MonitoredActivity(rawValue: rawName),
              let schedule = shared.schedules.first(where: { $0.id == id }), schedule.isEnabled else {
            // Sessions, grants and the daily limits activity: a new day or a new
            // window only needs the restrictions recomputed.
            engine.apply(now: now)
            return
        }
        // The activity repeats daily; days the schedule does not include have no window.
        if let window = schedule.window(containing: now.addingTimeInterval(tolerance), calendar: calendar),
           abs(window.start.timeIntervalSince(now)) <= tolerance {
            shared.record(.scheduleStarted, detail: schedule.name, at: now)
            engine.apply(now: now, forceActive: [id])
        } else {
            engine.apply(now: now)
        }
    }

    /// - Returns: the session closed by this callback, if any.
    @discardableResult
    public func intervalDidEnd(_ rawName: String, now: Date = Date()) -> FocusSession? {
        switch MonitoredActivity(rawValue: rawName) {
        case .session:
            if let session = shared.activeSession, let end = session.plannedEnd,
               end.timeIntervalSince(now) <= tolerance {
                return FocusController(shared: shared).finish(at: max(now, end))
            }
            engine.apply(now: now)
        case .schedule(let id):
            if let schedule = shared.schedules.first(where: { $0.id == id }),
               let window = schedule.window(containing: now.addingTimeInterval(-tolerance), calendar: calendar),
               abs(window.end.timeIntervalSince(now)) <= tolerance {
                shared.record(.scheduleEnded, detail: schedule.name, at: now)
                engine.apply(now: now, forceInactive: [id])
            } else {
                engine.apply(now: now)
            }
        case .grant(let id):
            shared.removeGrant(id: id)
            engine.apply(now: now)
        case .limits, nil:
            engine.apply(now: now)
        }
        return nil
    }

    /// - Returns: the limit that was reached for the first time today, so the
    ///   extension can notify the user.
    @discardableResult
    public func eventDidReachThreshold(_ rawEvent: String, now: Date = Date()) -> AppLimit? {
        switch MonitoredEvent(rawValue: rawEvent) {
        case .limit(let id):
            guard let limit = shared.limits.first(where: { $0.id == id }), limit.isEnabled else { return nil }
            let day = DayKey.string(for: now, calendar: calendar)
            let alreadyReached = shared.reachedLimitIDs(on: day).contains(id)
            shared.markLimitReached(id, on: day)
            engine.apply(now: now)
            guard !alreadyReached else { return nil }
            shared.record(.limitReached, detail: limit.name, at: now)
            return limit
        case .grantUsage(let id):
            shared.removeGrant(id: id)
            ActivityScheduler().stopGrant(id)
            engine.apply(now: now)
            return nil
        case nil:
            return nil
        }
    }
}

/// Works out why a token is shielded, for the shield extensions.
public struct ShieldReasonResolver {
    private let shared: SharedStore
    private let calendar: Calendar

    public init(shared: SharedStore = .shared, calendar: Calendar = .current) {
        self.shared = shared
        self.calendar = calendar
    }

    public func reason(application: ApplicationToken?, category: ActivityCategoryToken?, webDomain: WebDomainToken?, now: Date = Date()) -> ShieldReason {
        func contains(_ selection: FamilyActivitySelection?) -> Bool {
            guard let selection else { return false }
            if let application, selection.applicationTokens.contains(application) { return true }
            if let category, selection.categoryTokens.contains(category) { return true }
            if let webDomain, selection.webDomainTokens.contains(webDomain) { return true }
            return false
        }

        let reached = shared.reachedLimitIDs(on: DayKey.string(for: now, calendar: calendar))
        if let limit = shared.limits.first(where: { $0.isEnabled && reached.contains($0.id) && contains(SelectionCodec.decode($0.selectionData)) }) {
            return .limit(name: limit.name, minutes: limit.dailyMinutes)
        }
        if contains(SelectionCodec.decode(shared.alwaysSelectionData)) {
            return .always
        }
        if let session = shared.activeSession, session.isRunning(at: now) {
            return .session(endsAt: session.plannedEnd, strict: session.strict)
        }
        if let schedule = ShieldEngine(shared: shared, calendar: calendar).activeSchedules(at: now).first {
            return .schedule(name: schedule.name, endsAt: schedule.window(containing: now, calendar: calendar)?.end)
        }
        return .always
    }
}
#endif
