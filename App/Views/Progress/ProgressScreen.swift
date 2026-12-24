import Charts
import DeviceActivity
import FocusCore
import FocusDesign
import SwiftUI

/// Android's Progress tab showed constants ("25h 30m", "5 Days", "Wednesday").
/// Every number here comes from the session history and the event log.
struct ProgressScreen: View {
    @Environment(AppModel.self) private var model
    @State private var reportRange: ReportRange = .today

    enum ReportRange: String, CaseIterable, Identifiable {
        case today = "Today"
        case week = "This week"
        var id: String { rawValue }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 24) {
                    streaks
                    focusChart
                    blockedChart
                    insights
                    if model.isAuthorized && model.screenTimeAvailable { screenTime }
                    recentActivity
                }
                .padding(20)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Progress")
        }
    }

    // MARK: Streaks

    private var streaks: some View {
        HStack(spacing: 12) {
            StatTile(value: "\(model.streak()) days", label: "Current streak", symbol: "flame.fill", tint: Palette.warning)
            StatTile(value: "\(model.longestStreak) days", label: "Longest streak", symbol: "trophy.fill", tint: Palette.focus)
        }
    }

    // MARK: Charts

    private var focusChart: some View {
        let days = model.summaries(days: 7)
        let total = days.reduce(0) { $0 + $1.focusSeconds }
        return VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Weekly focus time") {
                Text(DurationText.short(total)).font(.headline).foregroundStyle(Palette.primary)
            }
            Chart {
                ForEach(days) { day in
                    BarMark(x: .value("Day", day.day, unit: .day), y: .value("Minutes", day.focusMinutes))
                        .foregroundStyle(Palette.brandGradient)
                        .cornerRadius(6)
                }
                RuleMark(y: .value("Goal", model.settings.dailyGoalMinutes))
                    .lineStyle(StrokeStyle(lineWidth: 1, dash: [4, 4]))
                    .foregroundStyle(Palette.success)
                    .annotation(position: .top, alignment: .leading) {
                        Text("Goal").font(.caption2).foregroundStyle(Palette.success)
                    }
            }
            .chartXAxis {
                AxisMarks(values: .stride(by: .day)) { _ in
                    AxisValueLabel(format: .dateTime.weekday(.narrow))
                }
            }
            .chartYAxisLabel("min")
            .frame(height: 180)
            Text("Last 7 days")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .focusCard()
    }

    private var blockedChart: some View {
        let days = model.summaries(days: 7)
        return VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Distractions blocked") {
                Text("\(days.reduce(0) { $0 + $1.blockedAttempts })").font(.headline).foregroundStyle(Palette.focus)
            }
            Chart(days) { day in
                BarMark(x: .value("Day", day.day, unit: .day), y: .value("Blocked", day.blockedAttempts))
                    .foregroundStyle(Palette.focus.gradient)
                    .cornerRadius(6)
            }
            .chartXAxis {
                AxisMarks(values: .stride(by: .day)) { _ in
                    AxisValueLabel(format: .dateTime.weekday(.narrow))
                }
            }
            .frame(height: 140)
            Text("Shields shown, Shorts and Reels stopped in Safari, and apps you skipped after a pause.")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .focusCard()
    }

    // MARK: Insights

    private var insights: some View {
        let week = model.interventionSummary(sinceDays: 7)
        let bestDay = model.bestWeekday.map { Calendar.current.standaloneWeekdaySymbols[$0 - 1] } ?? "Not yet"
        let weekSessions = model.summaries(days: 7).reduce(0) { $0 + $1.completedSessions }
        return VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Insights")
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                StatTile(value: bestDay, label: "Best focus day", symbol: "calendar", tint: Palette.primary)
                StatTile(value: DurationText.short(model.longestSession), label: "Longest session", symbol: "timer", tint: Palette.secondary)
                StatTile(value: week.resistRate.map { $0.formatted(.percent.precision(.fractionLength(0))) } ?? "–", label: "Pauses you kept", symbol: "wind", tint: Palette.success)
                StatTile(value: "\(weekSessions)", label: "Sessions this week", symbol: "checkmark.circle.fill", tint: Palette.focus)
            }
        }
    }

    // MARK: Screen Time (drawn by the FocusReport extension)

    private var screenTime: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Screen Time")
            Picker("Range", selection: $reportRange) {
                ForEach(ReportRange.allCases) { Text($0.rawValue).tag($0) }
            }
            .pickerStyle(.segmented)
            DeviceActivityReport(reportRange == .today ? .focusToday : .focusWeek, filter: filter)
                .frame(minHeight: 360)
            Text("Usage is read by iOS inside a private extension. Focus itself can't see or store it.")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .focusCard()
    }

    private var filter: DeviceActivityFilter {
        let calendar = Calendar.current
        let now = Date()
        switch reportRange {
        case .today:
            return DeviceActivityFilter(segment: .daily(during: DateInterval(start: calendar.startOfDay(for: now), end: now)), users: .all, devices: .init([.iPhone, .iPad]))
        case .week:
            let start = calendar.date(byAdding: .day, value: -6, to: calendar.startOfDay(for: now)) ?? now
            return DeviceActivityFilter(segment: .daily(during: DateInterval(start: start, end: now)), users: .all, devices: .init([.iPhone, .iPad]))
        }
    }

    // MARK: Recent activity

    private var recentActivity: some View {
        let recent = Array(model.events.suffix(15).reversed())
        return VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Recent activity")
            if recent.isEmpty {
                Text("Start a session or open a blocked app and it shows up here.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .focusCard()
            } else {
                VStack(spacing: 0) {
                    ForEach(recent) { event in
                        EventRow(event: event)
                        if event.id != recent.last?.id { Divider().padding(.leading, 44) }
                    }
                }
                .focusCard(padding: 4)
            }
        }
    }
}

private struct EventRow: View {
    let event: ActivityEvent

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: symbol)
                .foregroundStyle(tint)
                .frame(width: 28)
            Text(title).font(.subheadline)
            Spacer()
            Text(event.date, format: .relative(presentation: .named))
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
    }

    private var appName: String {
        event.detail.flatMap(DistractingApp.init(rawValue:))?.displayName ?? event.detail ?? ""
    }

    private var title: String {
        switch event.kind {
        case .sessionStarted: "Focus started"
        case .sessionCompleted: "Focus session completed"
        case .sessionEndedEarly: "Session ended early"
        case .shieldShown: event.detail.map { "Blocked \($0)" } ?? "Blocked an app"
        case .shieldClosed: "Closed a blocked app"
        case .temporaryUnlock: "Unlocked an app for a few minutes"
        case .interventionShown: "Paused before \(appName)"
        case .interventionResisted: "Skipped \(appName)"
        case .interventionContinued: "Opened \(appName) on purpose"
        case .webBlocked: "Stopped \(appName) short videos"
        case .limitReached: "Daily limit reached: \(appName)"
        case .scheduleStarted: "\(appName) started"
        case .scheduleEnded: "\(appName) ended"
        }
    }

    private var symbol: String {
        switch event.kind {
        case .sessionStarted: "play.circle.fill"
        case .sessionCompleted: "checkmark.circle.fill"
        case .sessionEndedEarly: "stop.circle.fill"
        case .shieldShown, .webBlocked: "shield.fill"
        case .shieldClosed: "xmark.circle.fill"
        case .temporaryUnlock: "lock.open.fill"
        case .interventionShown: "wind"
        case .interventionResisted: "hand.thumbsup.fill"
        case .interventionContinued: "arrow.up.forward.app.fill"
        case .limitReached: "hourglass"
        case .scheduleStarted, .scheduleEnded: "calendar.badge.clock"
        }
    }

    private var tint: Color {
        switch event.kind {
        case .sessionCompleted, .interventionResisted: Palette.success
        case .sessionEndedEarly, .limitReached: Palette.warning
        case .shieldShown, .webBlocked: Palette.focus
        default: Palette.primary
        }
    }
}
