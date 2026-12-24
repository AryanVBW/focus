import Foundation
@testable import FocusCore

/// A fixed Gregorian calendar in UTC so tests do not depend on the machine.
let utc: Calendar = {
    var calendar = Calendar(identifier: .gregorian)
    calendar.timeZone = TimeZone(identifier: "UTC")!
    calendar.locale = Locale(identifier: "en_US_POSIX")
    return calendar
}()

/// 2026-12-02 is a Wednesday.
func date(_ year: Int = 2026, _ month: Int = 12, _ day: Int = 2, _ hour: Int = 0, _ minute: Int = 0, _ second: Int = 0) -> Date {
    utc.date(from: DateComponents(year: year, month: month, day: day, hour: hour, minute: minute, second: second))!
}

func makeStore() -> SharedStore {
    let directory = FileManager.default.temporaryDirectory.appendingPathComponent("FocusCoreTests-\(UUID().uuidString)")
    return SharedStore(kv: InMemoryStore(), directory: directory)
}

func session(_ start: Date, minutes: Double, kind: FocusSession.Kind = .timer, completed: Bool = true) -> FocusSession {
    var s = FocusSession(kind: kind, startedAt: start, plannedEnd: kind == .timer ? start.addingTimeInterval(minutes * 60) : nil, strict: false)
    let end = start.addingTimeInterval(minutes * 60)
    s.endedAt = end
    s.outcome = completed ? .completed : .endedEarly
    return s
}
