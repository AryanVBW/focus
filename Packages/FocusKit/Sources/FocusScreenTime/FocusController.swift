#if os(iOS)
import FamilyControls
import FocusCore
import Foundation
import ManagedSettings

/// Starts and ends sessions. Used by the app, App Intents and the monitor
/// extension, so a session closes the same way wherever it ends.
public struct FocusController {
    public let shared: SharedStore

    public init(shared: SharedStore = .shared) {
        self.shared = shared
    }

    /// Starts `session`, replacing a running one, applies shields and schedules
    /// its end. If scheduling fails the session still runs; the app closes it on
    /// its next launch and the error is returned for display.
    @discardableResult
    public func start(_ session: FocusSession, now: Date = Date()) -> Error? {
        if shared.activeSession != nil { finish(at: now) }
        shared.activeSession = session
        shared.record(.sessionStarted, detail: session.kind.rawValue, at: now)
        ShieldEngine(shared: shared).apply(now: now)
        do {
            try ActivityScheduler().startSession(session, now: now)
            return nil
        } catch {
            return error
        }
    }

    /// Closes the running session and lifts its shields.
    @discardableResult
    public func finish(at now: Date = Date()) -> FocusSession? {
        guard let session = shared.activeSession else { return nil }
        let finished = session.finished(at: now)
        shared.activeSession = nil
        shared.appendToHistory(finished)
        shared.record(finished.outcome == .endedEarly ? .sessionEndedEarly : .sessionCompleted, detail: session.kind.rawValue, at: now)
        ActivityScheduler().stopSession()
        ShieldEngine(shared: shared).apply(now: now)
        return finished
    }

    /// Closes a timer that passed its end and re-applies every restriction.
    /// Call on launch and whenever the app becomes active.
    @discardableResult
    public func reconcile(now: Date = Date()) -> FocusSession? {
        if let session = shared.activeSession, session.hasExpired(at: now), let end = session.plannedEnd {
            return finish(at: end)
        }
        let grants = shared.activeGrants(at: now)
        ActivityScheduler().stopGrants(except: Set(grants.map(\.id)))
        ShieldEngine(shared: shared).apply(now: now)
        return nil
    }
}

/// Grants "Unlock for N minutes" from a shield.
public enum TemporaryUnlock {
    /// At most this many unlocks run at once, to stay under the DeviceActivity limit.
    static let maximumConcurrent = 3

    @discardableResult
    public static func grant(application token: ApplicationToken, minutes: Int, shared: SharedStore = .shared, now: Date = Date()) -> Bool {
        grant(kind: .application, data: SelectionCodec.encode(token: token), minutes: minutes, shared: shared, now: now)
    }

    @discardableResult
    public static func grant(category token: ActivityCategoryToken, minutes: Int, shared: SharedStore = .shared, now: Date = Date()) -> Bool {
        grant(kind: .category, data: SelectionCodec.encode(token: token), minutes: minutes, shared: shared, now: now)
    }

    @discardableResult
    public static func grant(webDomain token: WebDomainToken, minutes: Int, shared: SharedStore = .shared, now: Date = Date()) -> Bool {
        grant(kind: .webDomain, data: SelectionCodec.encode(token: token), minutes: minutes, shared: shared, now: now)
    }

    private static func grant(kind: UnlockGrant.TokenKind, data: Data?, minutes: Int, shared: SharedStore, now: Date) -> Bool {
        guard let data else { return false }
        let scheduler = ActivityScheduler()
        let (window, end) = MonitoringIntervals.grant(now: now)
        let grant = UnlockGrant(kind: kind, tokenData: data, createdAt: now, usageMinutes: minutes, expiresAt: end)

        var grants = shared.activeGrants(at: now).filter { $0.tokenData != data }
        while grants.count >= maximumConcurrent {
            scheduler.stopGrant(grants.removeFirst().id)
        }
        do {
            try scheduler.startGrant(grant, window: window)
        } catch {
            // Without monitoring nothing would bring the shield back, so refuse.
            return false
        }
        shared.grants = grants + [grant]
        shared.record(.temporaryUnlock, at: now)
        ShieldEngine(shared: shared).apply(now: now)
        return true
    }
}
#endif
