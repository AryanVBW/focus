#if os(iOS)
import FamilyControls
import FocusCore
import Foundation
import ManagedSettings

/// The only code that writes Screen Time restrictions.
///
/// It recomputes every restriction from the shared state each time it runs, so
/// the app and the extensions can call it after any change without tracking
/// what was applied before. Each reason for blocking has its own named store, and
/// Screen Time combines the stores, so ending a session never lifts a daily limit.
public struct ShieldEngine {
    public enum StoreName {
        public static var session: ManagedSettingsStore.Name { .init("focus.session") }
        public static var schedule: ManagedSettingsStore.Name { .init("focus.schedule") }
        public static var limits: ManagedSettingsStore.Name { .init("focus.limits") }
        public static var always: ManagedSettingsStore.Name { .init("focus.always") }
        public static var all: [ManagedSettingsStore.Name] { [session, schedule, limits, always] }
    }

    /// What `apply` decided, for logging and UI.
    public struct State: Equatable, Sendable {
        public var sessionActive: Bool
        public var activeScheduleIDs: [UUID]
        public var limitedIDs: [UUID]
        public var alwaysBlocking: Bool
    }

    private let shared: SharedStore
    private let calendar: Calendar

    public init(shared: SharedStore = .shared, calendar: Calendar = .current) {
        self.shared = shared
        self.calendar = calendar
    }

    /// Applies every store.
    /// - Parameters:
    ///   - forceActive: schedules to treat as active even if the clock disagrees
    ///     (a DeviceActivity start callback that arrived a moment early).
    ///   - forceInactive: schedules to treat as ended (an end callback).
    @discardableResult
    public func apply(now: Date = Date(), forceActive: Set<UUID> = [], forceInactive: Set<UUID> = []) -> State {
        guard FocusConstants.screenTimeAvailable else {
            return State(sessionActive: shared.activeSession?.isRunning(at: now) ?? false, activeScheduleIDs: [], limitedIDs: [], alwaysBlocking: false)
        }
        let settings = shared.settings
        let focus = SelectionCodec.decode(shared.focusSelectionData) ?? FamilyActivitySelection()
        let always = SelectionCodec.decode(shared.alwaysSelectionData) ?? FamilyActivitySelection()
        let exemptions = Exemptions(grants: shared.activeGrants(at: now))
        let focusDomains = Set(DomainRules.focusDomains(for: settings).map { WebDomain(domain: $0) })

        // Focus Mode and timer sessions.
        let session = shared.activeSession
        let sessionActive = session?.isRunning(at: now) ?? false
        write(
            ManagedSettingsStore(named: StoreName.session),
            selection: sessionActive ? focus : nil,
            domains: sessionActive ? focusDomains : [],
            adultFilter: false,
            denyAppRemoval: sessionActive && (session?.strict ?? false),
            exemptions: exemptions
        )

        // Schedules.
        let schedules = activeSchedules(at: now, forceActive: forceActive, forceInactive: forceInactive)
        let scheduleActive = !schedules.isEmpty
        write(
            ManagedSettingsStore(named: StoreName.schedule),
            selection: scheduleActive ? focus : nil,
            domains: scheduleActive ? focusDomains : [],
            adultFilter: false,
            denyAppRemoval: scheduleActive && settings.strictMode,
            exemptions: exemptions
        )

        // Daily limits reached today.
        let reached = shared.reachedLimitIDs(on: DayKey.string(for: now, calendar: calendar))
        let reachedLimits = shared.limits.filter { $0.isEnabled && reached.contains($0.id) }
        var limited = FamilyActivitySelection()
        for limit in reachedLimits {
            guard let selection = SelectionCodec.decode(limit.selectionData) else { continue }
            limited.applicationTokens.formUnion(selection.applicationTokens)
            limited.categoryTokens.formUnion(selection.categoryTokens)
            limited.webDomainTokens.formUnion(selection.webDomainTokens)
        }
        write(
            ManagedSettingsStore(named: StoreName.limits),
            selection: reachedLimits.isEmpty ? nil : limited,
            domains: [],
            adultFilter: false,
            denyAppRemoval: false,
            exemptions: exemptions
        )

        // Always blocked apps and the adult-content filter. Unlocks never apply here.
        write(
            ManagedSettingsStore(named: StoreName.always),
            selection: always.isEmpty ? nil : always,
            domains: [],
            adultFilter: settings.blockAdultContent,
            denyAppRemoval: false,
            exemptions: Exemptions()
        )

        return State(
            sessionActive: sessionActive,
            activeScheduleIDs: schedules.map(\.id),
            limitedIDs: reachedLimits.map(\.id),
            alwaysBlocking: !always.isEmpty || settings.blockAdultContent
        )
    }

    public func activeSchedules(at now: Date, forceActive: Set<UUID> = [], forceInactive: Set<UUID> = []) -> [FocusSchedule] {
        shared.schedules.filter { schedule in
            guard schedule.isEnabled, schedule.validationError == nil, !forceInactive.contains(schedule.id) else { return false }
            return forceActive.contains(schedule.id) || schedule.isActive(at: now, calendar: calendar)
        }
    }

    /// Removes every restriction Focus has set.
    public static func clearAll() {
        guard FocusConstants.screenTimeAvailable else { return }
        for name in StoreName.all {
            ManagedSettingsStore(named: name).clearAllSettings()
        }
    }

    private func write(
        _ store: ManagedSettingsStore,
        selection: FamilyActivitySelection?,
        domains: Set<WebDomain>,
        adultFilter: Bool,
        denyAppRemoval: Bool,
        exemptions: Exemptions
    ) {
        let applications = (selection?.applicationTokens ?? []).subtracting(exemptions.applications)
        let categories = (selection?.categoryTokens ?? []).subtracting(exemptions.categories)
        let webDomains = (selection?.webDomainTokens ?? []).subtracting(exemptions.webDomains)

        store.shield.applications = applications.isEmpty ? nil : applications
        store.shield.applicationCategories = categories.isEmpty ? nil : .specific(categories, except: exemptions.applications)
        store.shield.webDomains = webDomains.isEmpty ? nil : webDomains
        store.shield.webDomainCategories = categories.isEmpty ? nil : .specific(categories, except: exemptions.webDomains)

        if adultFilter {
            store.webContent.blockedByFilter = .auto(domains)
        } else if !domains.isEmpty {
            store.webContent.blockedByFilter = .specific(domains)
        } else {
            store.webContent.blockedByFilter = nil
        }
        store.application.denyAppRemoval = denyAppRemoval ? true : nil
    }
}

/// Tokens temporarily unlocked from a shield.
struct Exemptions {
    var applications: Set<ApplicationToken> = []
    var categories: Set<ActivityCategoryToken> = []
    var webDomains: Set<WebDomainToken> = []

    init() {}

    init(grants: [UnlockGrant]) {
        for grant in grants {
            switch grant.kind {
            case .application:
                if let token: ApplicationToken = SelectionCodec.decodeToken(grant.tokenData) { applications.insert(token) }
            case .category:
                if let token: ActivityCategoryToken = SelectionCodec.decodeToken(grant.tokenData) { categories.insert(token) }
            case .webDomain:
                if let token: WebDomainToken = SelectionCodec.decodeToken(grant.tokenData) { webDomains.insert(token) }
            }
        }
    }
}
#endif
