import FamilyControls
import FocusCore
import FocusScreenTime
import Foundation
import Observation
import SafariServices
import SwiftUI
import WidgetKit

enum AppTab: Hashable {
    case home, timer, block, progress, settings
}

struct AppAlert: Identifiable {
    let id = UUID()
    var title: String
    var message: String
}

/// A Mindful Pause shown full screen after a Shortcuts automation fired.
struct InterventionRequest: Identifiable, Equatable {
    let id = UUID()
    var app: DistractingApp
}

struct BrowserRequest: Identifiable, Equatable {
    let id = UUID()
    var site: DistractingApp
    /// A specific page to open instead of the site's home page.
    var url: URL?
}

/// A break between timer sessions (Pomodoro style). Breaks never block anything.
struct BreakState: Equatable {
    var endsAt: Date
    var isLong: Bool
}

/// The app's single source of truth. It mirrors the shared App Group state and
/// routes every change through `FocusController` / `ShieldEngine`, which the
/// extensions use too, so all processes agree on what is blocked.
@MainActor
@Observable
final class AppModel {
    static let shared = AppModel()

    @ObservationIgnored let store: SharedStore
    @ObservationIgnored private let controller: FocusController
    @ObservationIgnored private let calculator = FocusStatsCalculator()
    @ObservationIgnored private var lastActivation = Date.distantPast
    @ObservationIgnored private var isReloading = false

    // MARK: Persistent state (mirrors the App Group)

    var settings: FocusSettings {
        didSet {
            guard !isReloading, settings != oldValue else { return }
            store.settings = settings
            settingsChanged(from: oldValue)
        }
    }

    /// Blocked during Focus Mode, timer sessions and schedules.
    var focusSelection: FamilyActivitySelection {
        didSet {
            guard !isReloading, focusSelection != oldValue else { return }
            store.focusSelectionData = SelectionCodec.encode(focusSelection)
            ShieldEngine(shared: store).apply()
        }
    }

    /// Blocked at all times.
    var alwaysSelection: FamilyActivitySelection {
        didSet {
            guard !isReloading, alwaysSelection != oldValue else { return }
            store.alwaysSelectionData = SelectionCodec.encode(alwaysSelection)
            ShieldEngine(shared: store).apply()
        }
    }

    private(set) var activeSession: FocusSession?
    private(set) var schedules: [FocusSchedule] = []
    private(set) var limits: [AppLimit] = []
    private(set) var reachedLimitIDs: Set<UUID> = []
    private(set) var history: [FocusSession] = []
    private(set) var events: [ActivityEvent] = []
    private(set) var hasCompletedOnboarding: Bool

    // MARK: System state

    private(set) var authorizationStatus: AuthorizationStatus = .notDetermined
    private(set) var safariExtensionEnabled: Bool?
    private(set) var notificationsAllowed: Bool?
    private(set) var breakState: BreakState?

    // MARK: Navigation

    var selectedTab: AppTab = .home
    var intervention: InterventionRequest?
    var browser: BrowserRequest?
    var alert: AppAlert?

    init(store: SharedStore = .shared) {
        self.store = store
        controller = FocusController(shared: store)
        settings = store.settings
        focusSelection = SelectionCodec.decode(store.focusSelectionData) ?? FamilyActivitySelection()
        alwaysSelection = SelectionCodec.decode(store.alwaysSelectionData) ?? FamilyActivitySelection()
        hasCompletedOnboarding = store.hasCompletedOnboarding
        reload()
    }

    // MARK: Loading

    /// Re-reads everything the extensions may have changed.
    func reload() {
        isReloading = true
        defer { isReloading = false }
        settings = store.settings
        focusSelection = SelectionCodec.decode(store.focusSelectionData) ?? FamilyActivitySelection()
        alwaysSelection = SelectionCodec.decode(store.alwaysSelectionData) ?? FamilyActivitySelection()
        activeSession = store.activeSession
        schedules = store.schedules
        limits = store.limits
        reachedLimitIDs = store.reachedLimitIDs(on: DayKey.string(for: Date()))
        history = store.sessionHistory()
        events = store.events()
        hasCompletedOnboarding = store.hasCompletedOnboarding
        if screenTimeAvailable {
            authorizationStatus = AuthorizationCenter.shared.authorizationStatus
        }
    }

    /// Runs at launch and whenever the app comes to the foreground: closes expired
    /// sessions, re-applies restrictions and refreshes permissions.
    func becameActive() async {
        let now = Date()
        guard now.timeIntervalSince(lastActivation) > 1 else { return }
        lastActivation = now

        if let finished = controller.reconcile(now: now) {
            NotificationService.cancelSessionNotifications()
            if finished.kind == .timer, finished.isCompleted { suggestBreak() }
        }
        reload()
        LiveActivityService.sync(with: activeSession)
        if let ends = breakState?.endsAt, ends <= now { breakState = nil }
        if let route = store.pendingRoute, let url = URL(string: route) {
            store.pendingRoute = nil
            handle(url)
        }
        writeWidgetSnapshot()
        compactLogsIfNeeded(now: now)
        await refreshSystemState()
    }

    func refreshSystemState() async {
        if screenTimeAvailable {
            authorizationStatus = AuthorizationCenter.shared.authorizationStatus
        }
        notificationsAllowed = await NotificationService.isAllowed()
        if #available(iOS 26.2, *) {
            let state = try? await SFSafariExtensionManager.stateOfExtension(withIdentifier: FocusConstants.safariExtensionIdentifier)
            safariExtensionEnabled = state?.isEnabled
        }
    }

    private func compactLogsIfNeeded(now: Date) {
        let key = "focus.lastCompaction"
        let last = UserDefaults.standard.object(forKey: key) as? Date ?? .distantPast
        guard now.timeIntervalSince(last) > 7 * 86_400 else { return }
        UserDefaults.standard.set(now, forKey: key)
        if let cutoff = Calendar.current.date(byAdding: .day, value: -400, to: now) {
            store.compactLogs(olderThan: cutoff)
        }
    }

    // MARK: Permissions

    /// False in the Focus Free build (no Screen Time capability).
    var screenTimeAvailable: Bool { FocusConstants.screenTimeAvailable }

    var isAuthorized: Bool {
        if authorizationStatus == .approved { return true }
        if #available(iOS 26.4, *), authorizationStatus == .approvedWithDataAccess { return true }
        return false
    }

    func requestScreenTimeAccess() async {
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        } catch let error as FamilyControlsError where error == .authorizationCanceled {
            // The user closed the sheet; nothing to report.
        } catch {
            alert = AppAlert(
                title: "Screen Time access was not granted",
                message: "\(error.localizedDescription)\n\nFocus needs Screen Time access to block apps. You can try again from Settings → Permissions."
            )
        }
        authorizationStatus = AuthorizationCenter.shared.authorizationStatus
        if isAuthorized {
            resyncMonitoring()
        }
    }

    func requestNotifications() async {
        notificationsAllowed = await NotificationService.requestAuthorization()
    }

    func completeOnboarding() {
        store.hasCompletedOnboarding = true
        hasCompletedOnboarding = true
        selectedTab = .home
    }

    // MARK: Sessions

    var isFocusActive: Bool { activeSession?.isRunning(at: Date()) ?? false }

    func activeSchedules(at date: Date = Date()) -> [FocusSchedule] {
        ShieldEngine(shared: store).activeSchedules(at: date)
    }

    func toggleFocusMode() {
        if isFocusActive {
            endSession()
        } else {
            start(FocusSession(kind: .manual, startedAt: Date(), strict: settings.strictMode))
        }
    }

    func startTimer(minutes: Int, intention: String? = nil) {
        let length = min(max(minutes, FocusConstants.minimumSessionMinutes), FocusConstants.maximumSessionMinutes)
        let trimmed = intention?.trimmingCharacters(in: .whitespacesAndNewlines)
        start(.timer(minutes: length, startingAt: Date(), intention: trimmed?.isEmpty == false ? trimmed : nil, strict: settings.strictMode))
    }

    /// Called by the iOS Focus filter: turns Focus Mode on while an iOS Focus
    /// (Work, Study...) is on, and off again only if the filter turned it on.
    func applyFocusFilter(enabled: Bool) {
        if enabled {
            guard !isFocusActive else { return }
            start(FocusSession(kind: .focusFilter, startedAt: Date(), strict: settings.strictMode))
        } else if activeSession?.kind == .focusFilter {
            endSession(force: true)
        }
    }

    private func start(_ session: FocusSession) {
        breakState = nil
        NotificationService.cancelBreakNotifications()
        let error = controller.start(session)
        if !screenTimeAvailable {
            // The free build never blocks apps, so there is nothing to warn about.
        } else if !isAuthorized {
            alert = AppAlert(
                title: "Apps won't be blocked yet",
                message: "The timer is running, but Focus needs Screen Time access to block apps. Allow it from the checklist on Home."
            )
        } else if let error {
            alert = AppAlert(title: "Couldn't schedule the session end", message: ActivityScheduler.describe(error))
        }
        NotificationService.scheduleSessionEnd(session, settings: settings)
        LiveActivityService.start(for: session)
        reload()
        writeWidgetSnapshot()
    }

    /// Ends the running session. Strict timer sessions refuse unless forced.
    @discardableResult
    func endSession(force: Bool = false) -> Bool {
        guard let session = activeSession else { return true }
        if session.strict, session.kind == .timer, session.isRunning(at: Date()), !force {
            let end = session.plannedEnd.map { $0.formatted(date: .omitted, time: .shortened) } ?? "later"
            alert = AppAlert(title: "Strict session", message: "This session can't be ended early. It ends at \(end).")
            return false
        }
        let finished = controller.finish()
        NotificationService.cancelSessionNotifications()
        LiveActivityService.endAll()
        reload()
        if let finished, finished.kind == .timer, finished.isCompleted {
            suggestBreak()
        }
        writeWidgetSnapshot()
        return true
    }

    // MARK: Breaks

    var completedTimersToday: Int {
        let start = Calendar.current.startOfDay(for: Date())
        return history.filter { $0.kind == .timer && $0.isCompleted && ($0.endedAt ?? $0.startedAt) >= start }.count
    }

    /// Every `sessionsBeforeLongBreak`-th completed session earns a long break.
    var nextBreakIsLong: Bool {
        let done = completedTimersToday
        return done > 0 && done % max(1, settings.sessionsBeforeLongBreak) == 0
    }

    private(set) var breakSuggested = false

    private func suggestBreak() {
        breakSuggested = true
    }

    func startBreak() {
        let long = nextBreakIsLong
        let minutes = long ? settings.longBreakMinutes : settings.shortBreakMinutes
        let end = Date().addingTimeInterval(TimeInterval(minutes * 60))
        breakState = BreakState(endsAt: end, isLong: long)
        breakSuggested = false
        if settings.breakReminders {
            NotificationService.scheduleBreakEnd(at: end, long: long)
        }
    }

    func endBreak() {
        breakState = nil
        breakSuggested = false
        NotificationService.cancelBreakNotifications()
    }

    func dismissBreakSuggestion() {
        breakSuggested = false
    }

    // MARK: Settings side effects

    private func settingsChanged(from old: FocusSettings) {
        let blockingChanged = old.blockAdultContent != settings.blockAdultContent
            || old.blockedWebsites != settings.blockedWebsites
            || old.blockedWebsiteCategories != settings.blockedWebsiteCategories
            || old.strictMode != settings.strictMode
            || old.allowTemporaryUnlock != settings.allowTemporaryUnlock
        if blockingChanged {
            ShieldEngine(shared: store).apply()
        }
        if old.notifySessionEnd != settings.notifySessionEnd, let session = activeSession {
            NotificationService.scheduleSessionEnd(session, settings: settings)
        }
        if old.dailyGoalMinutes != settings.dailyGoalMinutes {
            writeWidgetSnapshot()
        }
    }

    // MARK: Websites

    /// Adds a domain blocked during focus. Returns an error message, or nil.
    func addBlockedWebsite(_ input: String) -> String? {
        guard let domain = DomainRules.normalize(input) else { return "That doesn't look like a website address." }
        guard !settings.blockedWebsites.contains(domain) else { return "\(domain) is already on the list." }
        guard DomainRules.focusDomains(for: settings).count < FocusConstants.maximumFilteredDomains else {
            return "Screen Time can block up to \(FocusConstants.maximumFilteredDomains) websites."
        }
        settings.blockedWebsites.append(domain)
        return nil
    }

    // MARK: Schedules

    /// Saves a new or edited schedule. Returns an error message, or nil.
    func save(_ schedule: FocusSchedule) -> String? {
        if let error = schedule.validationError { return error.message }
        var list = schedules
        if let index = list.firstIndex(where: { $0.id == schedule.id }) {
            list[index] = schedule
        } else {
            guard list.count < FocusConstants.maximumSchedules else {
                return "You can have up to \(FocusConstants.maximumSchedules) schedules."
            }
            list.append(schedule)
        }
        return applySchedules(list)
    }

    func delete(_ schedule: FocusSchedule) {
        _ = applySchedules(schedules.filter { $0.id != schedule.id })
    }

    func setEnabled(_ enabled: Bool, schedule: FocusSchedule) {
        var copy = schedule
        copy.isEnabled = enabled
        if let message = save(copy) { alert = AppAlert(title: "Couldn't update the schedule", message: message) }
    }

    private func applySchedules(_ list: [FocusSchedule]) -> String? {
        store.schedules = list
        schedules = list
        writeWidgetSnapshot()
        // Without Screen Time access nothing can be registered yet. The schedules
        // are saved and registered as soon as access is granted.
        guard isAuthorized else { return nil }
        let failures = ActivityScheduler().syncSchedules(list)
        ShieldEngine(shared: store).apply()
        writeWidgetSnapshot()
        return failures.values.first
    }

    // MARK: Limits

    func save(_ limit: AppLimit) -> String? {
        guard !limit.name.trimmingCharacters(in: .whitespaces).isEmpty else { return "Give the limit a name." }
        guard limit.itemCount > 0 else { return "Choose at least one app, category or website." }
        var list = limits
        if let index = list.firstIndex(where: { $0.id == limit.id }) {
            list[index] = limit
        } else {
            guard list.count < FocusConstants.maximumLimits else {
                return "You can have up to \(FocusConstants.maximumLimits) limits."
            }
            list.append(limit)
        }
        return applyLimits(list)
    }

    func delete(_ limit: AppLimit) {
        store.clearReachedLimit(limit.id, on: DayKey.string(for: Date()))
        _ = applyLimits(limits.filter { $0.id != limit.id })
    }

    func setEnabled(_ enabled: Bool, limit: AppLimit) {
        var copy = limit
        copy.isEnabled = enabled
        if let message = save(copy) { alert = AppAlert(title: "Couldn't update the limit", message: message) }
    }

    private func applyLimits(_ list: [AppLimit]) -> String? {
        store.limits = list
        limits = list
        // Registered once Screen Time access is granted.
        guard isAuthorized else { return nil }
        var message: String?
        do {
            try ActivityScheduler().syncLimits(list)
        } catch {
            message = ActivityScheduler.describe(error)
        }
        ShieldEngine(shared: store).apply()
        reachedLimitIDs = store.reachedLimitIDs(on: DayKey.string(for: Date()))
        return message
    }

    private func resyncMonitoring() {
        ActivityScheduler().syncSchedules(schedules)
        try? ActivityScheduler().syncLimits(limits)
        controller.reconcile()
    }

    // MARK: Mindful Pause

    func presentIntervention(for app: DistractingApp) {
        store.record(.interventionShown, detail: app.rawValue)
        intervention = InterventionRequest(app: app)
    }

    /// Records the user's choice. With `minutes`, the app may open without another
    /// pause for that long.
    func resolveIntervention(_ request: InterventionRequest, allowMinutes minutes: Int?) {
        if let minutes {
            store.launchPasses = InterceptPolicy.granting(request.app, minutes: minutes, to: store.launchPasses, now: Date())
            store.record(.interventionContinued, detail: request.app.rawValue)
        } else {
            store.record(.interventionResisted, detail: request.app.rawValue)
        }
        events = store.events()
        writeWidgetSnapshot()
    }

    func recordWebBlock(site: String) {
        guard DistractingApp(rawValue: site) != nil else { return }
        store.record(.webBlocked, detail: site)
        events = store.events()
    }

    // MARK: Deep links (widgets, notifications, shields)

    func handle(_ url: URL) {
        guard url.scheme == FocusConstants.urlScheme else { return }
        let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
        func value(_ name: String) -> String? { items.first { $0.name == name }?.value }

        switch url.host() {
        case "start":
            selectedTab = .timer
            // Any app can open this URL. A strict session can't be ended, so in
            // strict mode the user has to press Start themselves.
            if !isFocusActive, !settings.strictMode {
                startTimer(minutes: value("minutes").flatMap(Int.init) ?? settings.sessionMinutes)
            }
        case "pause":
            if let app = value("app").flatMap(DistractingApp.init(rawValue:)) { presentIntervention(for: app) }
        case "browse":
            if let site = value("site").flatMap(DistractingApp.init(rawValue:)) { browser = BrowserRequest(site: site) }
        case "timer": selectedTab = .timer
        case "block": selectedTab = .block
        case "progress": selectedTab = .progress
        case "settings": selectedTab = .settings
        default: selectedTab = .home
        }
    }

    // MARK: Statistics

    var allSessions: [FocusSession] { history + (activeSession.map { [$0] } ?? []) }

    func todayFocusSeconds(at now: Date = Date()) -> TimeInterval {
        calculator.focusSeconds(on: now, sessions: allSessions, now: now)
    }

    func streak(at now: Date = Date()) -> Int {
        calculator.currentStreak(sessions: allSessions, now: now)
    }

    var longestStreak: Int { calculator.longestStreak(sessions: allSessions, now: Date()) }

    var blockedToday: Int { calculator.blockedAttempts(on: Date(), events: events) }

    func webBlockedToday() -> Int {
        let start = Calendar.current.startOfDay(for: Date())
        return events.filter { $0.kind == .webBlocked && $0.date >= start }.count
    }

    func summaries(days: Int, now: Date = Date()) -> [DaySummary] {
        calculator.summaries(days: days, endingOn: now, sessions: allSessions, events: events, now: now)
    }

    var bestWeekday: Int? { calculator.bestWeekday(sessions: allSessions, now: Date()) }

    var longestSession: TimeInterval { calculator.longestSession(sessions: allSessions, now: Date()) }

    func interventionSummary(sinceDays days: Int) -> FocusStatsCalculator.InterventionSummary {
        let since = Calendar.current.date(byAdding: .day, value: -days, to: Calendar.current.startOfDay(for: Date())) ?? Date()
        return calculator.interventions(events: events, since: since)
    }

    func resistedToday(_ app: DistractingApp? = nil) -> Int {
        let start = Calendar.current.startOfDay(for: Date())
        return events.filter { $0.kind == .interventionResisted && $0.date >= start && (app == nil || $0.detail == app?.rawValue) }.count
    }

    // MARK: Widgets

    func writeWidgetSnapshot() {
        let now = Date()
        let snapshot = WidgetSnapshot(
            updatedAt: now,
            focusActive: isFocusActive || !activeSchedules(at: now).isEmpty,
            sessionStartedAt: activeSession?.startedAt,
            sessionEndsAt: activeSession?.plannedEnd,
            todayFocusMinutes: Int(todayFocusSeconds(at: now) / 60),
            dailyGoalMinutes: settings.dailyGoalMinutes,
            streakDays: streak(at: now),
            blockedToday: blockedToday
        )
        var previous = store.widgetSnapshot
        previous?.updatedAt = now
        guard previous != snapshot else { return }
        store.widgetSnapshot = snapshot
        WidgetCenter.shared.reloadAllTimelines()
    }

    // MARK: Reset

    func resetAllData() {
        ShieldEngine.clearAll()
        ActivityScheduler().stopAll()
        LiveActivityService.endAll()
        NotificationService.cancelAll()
        store.resetAll()
        breakState = nil
        reload()
        writeWidgetSnapshot()
    }
}
