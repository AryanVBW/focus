import Foundation
import Testing
@testable import FocusCore

@Suite("Statistics")
struct StatsTests {
    let stats = FocusStatsCalculator(calendar: utc)

    @Test func focusTimeIsSplitAtMidnight() {
        let s = session(date(2026, 12, 1, 23, 30), minutes: 60)
        let byDay = stats.focusByDay(sessions: [s], now: date(2026, 12, 2, 12, 0))
        #expect(byDay[date(2026, 12, 1)] == TimeInterval(30 * 60))
        #expect(byDay[date(2026, 12, 2)] == TimeInterval(30 * 60))
    }

    @Test func runningSessionCountsUpToNow() {
        let running = FocusSession(kind: .manual, startedAt: date(2026, 12, 2, 10, 0))
        #expect(stats.focusSeconds(on: date(2026, 12, 2), sessions: [running], now: date(2026, 12, 2, 10, 20)) == 20 * 60)
    }

    @Test func expiredTimerStopsAtItsPlannedEnd() {
        let timer = FocusSession.timer(minutes: 25, startingAt: date(2026, 12, 2, 10, 0), strict: false)
        #expect(timer.elapsed(at: date(2026, 12, 2, 13, 0)) == 25 * 60)
        #expect(timer.hasExpired(at: date(2026, 12, 2, 10, 25)))
        #expect(!timer.isRunning(at: date(2026, 12, 2, 10, 25)))
    }

    @Test func finishingEarlyIsRecorded() {
        let timer = FocusSession.timer(minutes: 25, startingAt: date(2026, 12, 2, 10, 0), strict: false)
        #expect(timer.finished(at: date(2026, 12, 2, 10, 10)).outcome == .endedEarly)
        let done = timer.finished(at: date(2026, 12, 2, 11, 0))
        #expect(done.outcome == .completed)
        #expect(done.endedAt == date(2026, 12, 2, 10, 25))
    }

    @Test func streakCountsConsecutiveQualifyingDays() {
        let sessions = [
            session(date(2026, 11, 29, 9), minutes: 25),
            session(date(2026, 11, 30, 9), minutes: 25),
            session(date(2026, 12, 1, 9), minutes: 25),
        ]
        // Today (Dec 2) has nothing yet: the streak that ended yesterday is still alive.
        #expect(stats.currentStreak(sessions: sessions, now: date(2026, 12, 2, 8)) == 3)
        // A gap of one full day resets it.
        #expect(stats.currentStreak(sessions: sessions, now: date(2026, 12, 3, 8)) == 0)
    }

    @Test func shortManualFocusDoesNotQualify() {
        let short = session(date(2026, 12, 2, 9), minutes: 10, kind: .manual)
        #expect(stats.currentStreak(sessions: [short], now: date(2026, 12, 2, 12)) == 0)
        let long = session(date(2026, 12, 2, 9), minutes: 20, kind: .manual)
        #expect(stats.currentStreak(sessions: [long], now: date(2026, 12, 2, 12)) == 1)
    }

    @Test func endedEarlyTimerNeedsFifteenMinutes() {
        let quit = session(date(2026, 12, 2, 9), minutes: 5, completed: false)
        #expect(stats.currentStreak(sessions: [quit], now: date(2026, 12, 2, 12)) == 0)
    }

    @Test func longestStreak() {
        let sessions = [1, 2, 3, 5, 6].map { session(date(2026, 11, $0, 9), minutes: 25) }
        #expect(stats.longestStreak(sessions: sessions, now: date(2026, 12, 2)) == 3)
    }

    @Test func bestWeekdayAndLongestSession() {
        let sessions = [
            session(date(2026, 12, 2, 9), minutes: 90),   // Wednesday
            session(date(2026, 11, 30, 9), minutes: 30),  // Monday
        ]
        #expect(stats.bestWeekday(sessions: sessions, now: date(2026, 12, 2, 12)) == 4)
        #expect(stats.longestSession(sessions: sessions, now: date(2026, 12, 2, 12)) == 90 * 60)
    }

    @Test func blockedAttemptsAndInterventions() {
        let events = [
            ActivityEvent(date: date(2026, 12, 2, 9), kind: .shieldShown),
            ActivityEvent(date: date(2026, 12, 2, 10), kind: .webBlocked, detail: "youtube"),
            ActivityEvent(date: date(2026, 12, 2, 11), kind: .interventionResisted),
            ActivityEvent(date: date(2026, 12, 2, 11, 5), kind: .interventionContinued),
            ActivityEvent(date: date(2026, 12, 2, 12), kind: .shieldClosed),
            ActivityEvent(date: date(2026, 12, 1, 12), kind: .shieldShown),
        ]
        #expect(stats.blockedAttempts(on: date(2026, 12, 2), events: events) == 3)
        let summary = stats.interventions(events: events, since: date(2026, 12, 2))
        #expect(summary.resisted == 1)
        #expect(summary.continued == 1)
        #expect(summary.resistRate == 0.5)
    }

    @Test func weeklySummariesEndToday() {
        let series = stats.summaries(days: 7, endingOn: date(2026, 12, 2, 15), sessions: [session(date(2026, 12, 2, 9), minutes: 30)], events: [], now: date(2026, 12, 2, 15))
        #expect(series.count == 7)
        #expect(series.first?.day == date(2026, 11, 26))
        #expect(series.last?.day == date(2026, 12, 2))
        #expect(series.last?.focusMinutes == 30)
        #expect(series.last?.completedSessions == 1)
    }

    @Test func durationText() {
        #expect(DurationText.short(0) == "0m")
        #expect(DurationText.short(45 * 60) == "45m")
        #expect(DurationText.short(125 * 60) == "2h 05m")
        #expect(DurationText.clock(65) == "01:05")
        #expect(DurationText.clock(3725) == "1:02:05")
    }
}
