#if DEBUG
import FocusCore
import Foundation

/// Debug-only launch arguments for screenshots and manual testing in the
/// Simulator, where Screen Time cannot be authorized. Not compiled into Release.
///
///     -FocusResetData          start from a clean install (runs first)
///     -FocusSkipOnboarding     open straight into the tabs
///     -FocusDemoData           fill the history with a few weeks of sample data
///     -FocusTab <tab>          home, timer, block, progress or settings
///     -FocusBrowse <site>      open the Focus Browser on youtube, instagram...
///     -FocusBrowseURL <url>    open the Focus Browser on a specific page
///     -FocusPause <app>        show the Mindful Pause for an app
///     -FocusStartTimer <min>   start a timer session (to check the Live Activity)
enum DebugLaunchOptions {
    @MainActor
    static func apply(to model: AppModel) {
        let arguments = ProcessInfo.processInfo.arguments
        func value(after flag: String) -> String? {
            guard let index = arguments.firstIndex(of: flag), arguments.indices.contains(index + 1) else { return nil }
            return arguments[index + 1]
        }
        if arguments.contains("-FocusResetData") {
            model.resetAllData()
            for key in ["focus.home.hideChecklist", "focus.lastCompaction"] {
                UserDefaults.standard.removeObject(forKey: key)
            }
        }
        if arguments.contains("-FocusDemoData"), model.history.isEmpty {
            seedDemoData(into: model.store)
            model.reload()
        }
        if arguments.contains("-FocusSkipOnboarding"), !model.hasCompletedOnboarding {
            model.completeOnboarding()
        }
        if let tab = value(after: "-FocusTab"), let url = URL(string: "\(FocusConstants.urlScheme)://\(tab)") {
            model.handle(url)
        }
        if let site = value(after: "-FocusBrowse").flatMap(DistractingApp.init(rawValue:)) {
            model.browser = BrowserRequest(site: site)
        }
        if let page = value(after: "-FocusBrowseURL").flatMap(URL.init(string:)) {
            model.browser = BrowserRequest(site: .youtube, url: page)
        }
        if let app = value(after: "-FocusPause").flatMap(DistractingApp.init(rawValue:)) {
            model.presentIntervention(for: app)
        }
        if let minutes = value(after: "-FocusStartTimer").flatMap(Int.init) {
            model.startTimer(minutes: minutes, intention: "Debug session")
            model.alert = nil
        }
    }

    private static func seedDemoData(into store: SharedStore) {
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())
        let sites = ["youtube", "instagram", "youtube", "tiktok"]
        for offset in (1...20).reversed() {
            guard let day = calendar.date(byAdding: .day, value: -offset, to: today), offset % 6 != 0 else { continue }
            let sessions = 1 + (offset % 3)
            for index in 0..<sessions {
                let start = day.addingTimeInterval(TimeInterval((9 + index * 3) * 3600))
                let minutes = [25, 45, 25, 60][(offset + index) % 4]
                var session = FocusSession.timer(minutes: minutes, startingAt: start, strict: false)
                session = session.finished(at: start.addingTimeInterval(TimeInterval(minutes * 60)))
                store.appendToHistory(session)
                store.append(ActivityEvent(date: start, kind: .sessionStarted, detail: "timer"))
                store.append(ActivityEvent(date: start.addingTimeInterval(TimeInterval(minutes * 60)), kind: .sessionCompleted, detail: "timer"))
            }
            for index in 0..<(2 + offset % 5) {
                let date = day.addingTimeInterval(TimeInterval(12 * 3600 + index * 1800))
                store.append(ActivityEvent(date: date, kind: index % 2 == 0 ? .webBlocked : .shieldShown, detail: sites[index % sites.count]))
            }
            store.append(ActivityEvent(date: day.addingTimeInterval(20 * 3600), kind: offset % 3 == 0 ? .interventionContinued : .interventionResisted, detail: "instagram"))
        }
        let morning = today.addingTimeInterval(9 * 3600)
        if morning < Date() {
            let done = FocusSession.timer(minutes: 25, startingAt: morning, strict: false).finished(at: morning.addingTimeInterval(1500))
            store.appendToHistory(done)
            store.append(ActivityEvent(date: morning.addingTimeInterval(1500), kind: .sessionCompleted, detail: "timer"))
            store.append(ActivityEvent(date: morning.addingTimeInterval(2000), kind: .webBlocked, detail: "youtube"))
            store.append(ActivityEvent(date: morning.addingTimeInterval(2600), kind: .interventionResisted, detail: "instagram"))
        }
        store.schedules = [
            FocusSchedule(name: "Deep work", weekdays: FocusSchedule.weekdaysMondayToFriday, start: TimeOfDay(hour: 9, minute: 0), end: TimeOfDay(hour: 12, minute: 0)),
            FocusSchedule(name: "Bedtime", weekdays: FocusSchedule.everyDay, start: TimeOfDay(hour: 22, minute: 30), end: TimeOfDay(hour: 7, minute: 0)),
        ]
    }
}
#endif
