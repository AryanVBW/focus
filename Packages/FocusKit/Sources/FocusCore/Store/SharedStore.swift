import Foundation
#if canImport(Darwin)
import Darwin
#endif

/// State shared by the app, the Screen Time extensions, the Safari extension and
/// the widgets, kept in the App Group.
///
/// - Small state (settings, the running session, selections, schedules, limits,
///   grants) lives in the App Group `UserDefaults`. The DeviceActivity monitor has
///   about 6 MB of memory, so these values stay small.
/// - Growing history (events and finished sessions) is appended to JSON Lines
///   files. Extensions append one line with `O_APPEND`, so they never load the
///   whole history into memory. Only the app reads and compacts the files.
public final class SharedStore: @unchecked Sendable {
    public static let shared = SharedStore.makeDefault()

    private let kv: KeyValueStore
    public let directory: URL

    public init(kv: KeyValueStore, directory: URL) {
        self.kv = kv
        self.directory = directory
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    public static func makeDefault() -> SharedStore {
        let group = FocusConstants.appGroupIdentifier
        let defaults = UserDefaults(suiteName: group) ?? .standard
        let fileManager = FileManager.default
        let directory = fileManager.containerURL(forSecurityApplicationGroupIdentifier: group)?
            .appendingPathComponent("Focus", isDirectory: true)
            ?? fileManager.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("FocusShared", isDirectory: true)
        return SharedStore(kv: UserDefaultsStore(defaults), directory: directory)
    }

    enum Key: String, CaseIterable {
        case settings = "focus.settings.v1"
        case activeSession = "focus.activeSession.v1"
        case focusSelection = "focus.selection.focus.v1"
        case alwaysSelection = "focus.selection.always.v1"
        case schedules = "focus.schedules.v1"
        case limits = "focus.limits.v1"
        case reachedLimits = "focus.limits.reached.v1"
        case grants = "focus.grants.v1"
        case launchPasses = "focus.launchPasses.v1"
        case onboardingDone = "focus.onboardingDone.v1"
        case widgetSnapshot = "focus.widgetSnapshot.v1"
        case lastShield = "focus.lastShield.v1"
        case pendingRoute = "focus.pendingRoute.v1"
    }

    // MARK: Codable helpers

    private func value<T: Decodable>(_ type: T.Type, _ key: Key) -> T? {
        guard let data = kv.data(forKey: key.rawValue) else { return nil }
        return try? JSONDecoder().decode(T.self, from: data)
    }

    private func setValue<T: Encodable>(_ value: T?, _ key: Key) {
        guard let value else {
            kv.setData(nil, forKey: key.rawValue)
            return
        }
        kv.setData(try? JSONEncoder().encode(value), forKey: key.rawValue)
    }

    // MARK: Settings and state

    public var settings: FocusSettings {
        get { value(FocusSettings.self, .settings) ?? FocusSettings() }
        set { setValue(newValue, .settings) }
    }

    public var activeSession: FocusSession? {
        get { value(FocusSession.self, .activeSession) }
        set { setValue(newValue, .activeSession) }
    }

    /// Encoded `FamilyActivitySelection` blocked during Focus Mode, sessions and schedules.
    public var focusSelectionData: Data? {
        get { kv.data(forKey: Key.focusSelection.rawValue) }
        set { kv.setData(newValue, forKey: Key.focusSelection.rawValue) }
    }

    /// Encoded `FamilyActivitySelection` blocked at all times.
    public var alwaysSelectionData: Data? {
        get { kv.data(forKey: Key.alwaysSelection.rawValue) }
        set { kv.setData(newValue, forKey: Key.alwaysSelection.rawValue) }
    }

    public var schedules: [FocusSchedule] {
        get { value([FocusSchedule].self, .schedules) ?? [] }
        set { setValue(newValue, .schedules) }
    }

    public var limits: [AppLimit] {
        get { value([AppLimit].self, .limits) ?? [] }
        set { setValue(newValue, .limits) }
    }

    public var grants: [UnlockGrant] {
        get { value([UnlockGrant].self, .grants) ?? [] }
        set { setValue(newValue, .grants) }
    }

    public func activeGrants(at now: Date) -> [UnlockGrant] {
        let all = grants
        let active = all.filter { $0.isActive(at: now) }
        if active.count != all.count { grants = active }
        return active
    }

    public func removeGrant(id: UUID) {
        grants = grants.filter { $0.id != id }
    }

    public var launchPasses: [LaunchPass] {
        get { value([LaunchPass].self, .launchPasses) ?? [] }
        set { setValue(newValue, .launchPasses) }
    }

    public var hasCompletedOnboarding: Bool {
        get { kv.bool(forKey: Key.onboardingDone.rawValue) }
        set { kv.setBool(newValue, forKey: Key.onboardingDone.rawValue) }
    }

    public var widgetSnapshot: WidgetSnapshot? {
        get { value(WidgetSnapshot.self, .widgetSnapshot) }
        set { setValue(newValue, .widgetSnapshot) }
    }

    /// A deep link written by an extension (for example a shield on iOS 26.5+
    /// opening the app) for the app to handle on next launch.
    public var pendingRoute: String? {
        get { value(String.self, .pendingRoute) }
        set { setValue(newValue, .pendingRoute) }
    }

    // MARK: Daily limits

    public func reachedLimitIDs(on dayKey: String) -> Set<UUID> {
        Set(value([String: [UUID]].self, .reachedLimits)?[dayKey] ?? [])
    }

    /// Records a reached limit for `dayKey` and forgets earlier days.
    public func markLimitReached(_ id: UUID, on dayKey: String) {
        var ids = reachedLimitIDs(on: dayKey)
        ids.insert(id)
        setValue([dayKey: Array(ids)], .reachedLimits)
    }

    public func clearReachedLimit(_ id: UUID, on dayKey: String) {
        var ids = reachedLimitIDs(on: dayKey)
        ids.remove(id)
        setValue([dayKey: Array(ids)], .reachedLimits)
    }

    // MARK: Shield bookkeeping

    private struct LastShield: Codable {
        var key: String
        var date: Date
    }

    /// The shield configuration is requested several times per display. This
    /// returns true at most once per `key` within `window` seconds.
    public func shouldRecordShield(key: String, now: Date, window: TimeInterval = 30) -> Bool {
        if let last = value(LastShield.self, .lastShield), last.key == key, now.timeIntervalSince(last.date) < window {
            return false
        }
        setValue(LastShield(key: key, date: now), .lastShield)
        return true
    }

    // MARK: Logs (JSON Lines)

    public var eventsURL: URL { directory.appendingPathComponent("events.jsonl") }
    public var historyURL: URL { directory.appendingPathComponent("sessions.jsonl") }

    public func append(_ event: ActivityEvent) {
        appendLine(event, to: eventsURL)
    }

    public func record(_ kind: ActivityEvent.Kind, detail: String? = nil, at date: Date = Date()) {
        append(ActivityEvent(date: date, kind: kind, detail: detail))
    }

    public func events() -> [ActivityEvent] {
        readLines(ActivityEvent.self, from: eventsURL)
    }

    public func appendToHistory(_ session: FocusSession) {
        appendLine(session, to: historyURL)
    }

    public func sessionHistory() -> [FocusSession] {
        // A session can be written twice if two processes close it at the same
        // moment; keep the last copy of each id.
        var byID: [UUID: FocusSession] = [:]
        var order: [UUID] = []
        for session in readLines(FocusSession.self, from: historyURL) {
            if byID[session.id] == nil { order.append(session.id) }
            byID[session.id] = session
        }
        return order.compactMap { byID[$0] }
    }

    /// Drops log entries older than `cutoff`. Called by the app, never by extensions.
    public func compactLogs(olderThan cutoff: Date) {
        rewrite(readLines(ActivityEvent.self, from: eventsURL).filter { $0.date >= cutoff }, to: eventsURL)
        rewrite(sessionHistory().filter { ($0.endedAt ?? $0.startedAt) >= cutoff }, to: historyURL)
    }

    private func appendLine<T: Encodable>(_ value: T, to url: URL) {
        guard var data = try? JSONEncoder().encode(value) else { return }
        data.append(0x0A)
        let fd = open(url.path, O_WRONLY | O_APPEND | O_CREAT, 0o644)
        guard fd >= 0 else { return }
        defer { close(fd) }
        _ = data.withUnsafeBytes { buffer in write(fd, buffer.baseAddress, buffer.count) }
    }

    private func readLines<T: Decodable>(_ type: T.Type, from url: URL) -> [T] {
        guard let data = try? Data(contentsOf: url) else { return [] }
        let decoder = JSONDecoder()
        return data.split(separator: 0x0A).compactMap { try? decoder.decode(T.self, from: Data($0)) }
    }

    private func rewrite<T: Encodable>(_ values: [T], to url: URL) {
        let encoder = JSONEncoder()
        var data = Data()
        for value in values {
            guard let line = try? encoder.encode(value) else { continue }
            data.append(line)
            data.append(0x0A)
        }
        try? data.write(to: url, options: .atomic)
    }

    // MARK: Reset

    /// Erases all Focus data. Callers must also clear shields and monitoring.
    public func resetAll() {
        kv.removeAll(keys: Key.allCases.map(\.rawValue))
        try? FileManager.default.removeItem(at: eventsURL)
        try? FileManager.default.removeItem(at: historyURL)
    }
}

extension SharedStore {
    /// True while Focus Mode, a timer session or an enabled schedule is running.
    public func isFocusActive(at now: Date, calendar: Calendar = .current) -> Bool {
        if activeSession?.isRunning(at: now) == true { return true }
        return schedules.contains { $0.isEnabled && $0.validationError == nil && $0.isActive(at: now, calendar: calendar) }
    }
}
