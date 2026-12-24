import ActivityKit
import AppIntents
import FocusCore
import FocusDesign
import SwiftUI
import WidgetKit

@main
struct FocusWidgetsBundle: WidgetBundle {
    var body: some Widget {
        FocusStatusWidget()
        FocusLiveActivity()
        StartFocusControl()
    }
}

/// The widget target only constructs the session intents. As Live Activity
/// intents they always run in the app's process, which has the real bridge.
enum FocusIntentBridge {
    static func startSession(minutes: Int?) async throws -> Int { minutes ?? 25 }
    static func stopSession() async throws -> String { "" }
}

// MARK: - Home Screen and Lock Screen widget

struct StatusEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetSnapshot
}

struct StatusProvider: TimelineProvider {
    func placeholder(in context: Context) -> StatusEntry {
        StatusEntry(date: Date(), snapshot: .placeholder)
    }

    func getSnapshot(in context: Context, completion: @escaping (StatusEntry) -> Void) {
        completion(StatusEntry(date: Date(), snapshot: context.isPreview ? .placeholder : current()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<StatusEntry>) -> Void) {
        let now = Date()
        let snapshot = current()
        var entries = [StatusEntry(date: now, snapshot: snapshot)]
        // Show the session as finished once it ends, even if the app is closed.
        if let end = snapshot.sessionEndsAt, end > now {
            var ended = snapshot
            ended.focusActive = false
            ended.sessionEndsAt = nil
            ended.sessionStartedAt = nil
            entries.append(StatusEntry(date: end, snapshot: ended))
        }
        completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(30 * 60))))
    }

    private func current() -> WidgetSnapshot {
        SharedStore.shared.widgetSnapshot ?? WidgetSnapshot(
            updatedAt: Date(), focusActive: false, sessionStartedAt: nil, sessionEndsAt: nil,
            todayFocusMinutes: 0, dailyGoalMinutes: 60, streakDays: 0, blockedToday: 0
        )
    }
}

struct FocusStatusWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "FocusStatus", provider: StatusProvider()) { entry in
            StatusWidgetView(entry: entry)
                .containerBackground(for: .widget) { Color("WidgetBackground") }
        }
        .configurationDisplayName("Focus")
        .description("Today's focus time, your streak and whether Focus Mode is on.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

struct StatusWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: StatusEntry

    private var snapshot: WidgetSnapshot { entry.snapshot }

    var body: some View {
        switch family {
        case .accessoryCircular:
            Gauge(value: snapshot.goalProgress) {
                Image(systemName: snapshot.focusActive ? "shield.fill" : "scope")
            } currentValueLabel: {
                Text("\(snapshot.todayFocusMinutes)")
            }
            .gaugeStyle(.accessoryCircularCapacity)
            .widgetURL(link("home"))
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 2) {
                Label(snapshot.focusActive ? "Focus on" : "Focus", systemImage: snapshot.focusActive ? "shield.fill" : "scope")
                    .font(.headline)
                if let end = snapshot.sessionEndsAt, end > entry.date {
                    Text(timerInterval: entry.date...end, countsDown: true).monospacedDigit()
                } else {
                    Text("\(DurationText.short(TimeInterval(snapshot.todayFocusMinutes * 60))) today")
                }
                Text("\(snapshot.streakDays)-day streak").foregroundStyle(.secondary)
            }
            .widgetURL(link("home"))
        case .accessoryInline:
            Label("\(DurationText.short(TimeInterval(snapshot.todayFocusMinutes * 60))) focused", systemImage: "scope")
        case .systemMedium:
            HStack(spacing: 16) {
                small
                VStack(alignment: .leading, spacing: 10) {
                    metric("\(snapshot.streakDays)", "day streak", "flame.fill", Palette.warning)
                    metric("\(snapshot.blockedToday)", "blocked today", "shield.fill", Palette.focus)
                    if snapshot.focusActive {
                        Link(destination: link("timer")) {
                            Label("Open session", systemImage: "timer").font(.caption.weight(.semibold))
                        }
                    } else {
                        Link(destination: link("start")) {
                            Label("Start focus", systemImage: "play.fill").font(.caption.weight(.semibold))
                        }
                    }
                }
                Spacer(minLength: 0)
            }
        default:
            small.widgetURL(link("home"))
        }
    }

    private var small: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Image("LogoMark").renderingMode(.template).resizable().frame(width: 18, height: 18)
                    .foregroundStyle(Palette.logo)
                Spacer()
                if snapshot.focusActive {
                    Text("ON").font(.caption2.weight(.heavy)).foregroundStyle(Palette.focus)
                }
            }
            ZStack {
                ProgressRing(progress: snapshot.goalProgress, lineWidth: 8)
                VStack(spacing: 0) {
                    if let end = snapshot.sessionEndsAt, end > entry.date {
                        Text(timerInterval: entry.date...end, countsDown: true)
                            .font(.system(.callout, design: .rounded).weight(.bold))
                            .monospacedDigit()
                            .multilineTextAlignment(.center)
                        Text("left").font(.caption2).foregroundStyle(.secondary)
                    } else {
                        Text(DurationText.short(TimeInterval(snapshot.todayFocusMinutes * 60)))
                            .font(.system(.title3, design: .rounded).weight(.bold))
                            .minimumScaleFactor(0.6)
                        Text("today").font(.caption2).foregroundStyle(.secondary)
                    }
                }
            }
        }
    }

    private func metric(_ value: String, _ label: String, _ symbol: String, _ tint: Color) -> some View {
        HStack(spacing: 6) {
            Image(systemName: symbol).foregroundStyle(tint)
            Text(value).font(.headline)
            Text(label).font(.caption).foregroundStyle(.secondary)
        }
    }

    private func link(_ host: String) -> URL {
        URL(string: "\(FocusConstants.urlScheme)://\(host)")!
    }
}

// MARK: - Live Activity

struct FocusLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FocusActivityAttributes.self) { context in
            LockScreenView(context: context)
                .activityBackgroundTint(Color(red: 0.12, green: 0.11, blue: 0.29).opacity(0.85))
                .activitySystemActionForegroundColor(.white)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label("Focus", systemImage: "shield.fill").font(.headline).foregroundStyle(Palette.focus)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    RemainingText(context: context).font(.title3.weight(.semibold)).monospacedDigit()
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(spacing: 8) {
                        if let intention = context.attributes.intention {
                            Text(intention).font(.subheadline).lineLimit(1)
                        }
                        if let end = context.state.endsAt {
                            ProgressView(timerInterval: context.attributes.startedAt...max(context.attributes.startedAt, end), countsDown: false) {
                                EmptyView()
                            } currentValueLabel: {
                                EmptyView()
                            }
                            .tint(Palette.focus)
                        }
                        if !context.state.isStrict {
                            Button(intent: StopFocusSessionIntent()) {
                                Label("End", systemImage: "stop.fill").font(.caption.weight(.semibold))
                            }
                            .tint(.white.opacity(0.2))
                        }
                    }
                }
            } compactLeading: {
                Image(systemName: "shield.fill").foregroundStyle(Palette.focus)
            } compactTrailing: {
                RemainingText(context: context).monospacedDigit().frame(maxWidth: 52)
            } minimal: {
                Image(systemName: "shield.fill").foregroundStyle(Palette.focus)
            }
            .widgetURL(URL(string: "\(FocusConstants.urlScheme)://timer"))
        }
    }
}

private struct RemainingText: View {
    let context: ActivityViewContext<FocusActivityAttributes>

    var body: some View {
        if let end = context.state.endsAt {
            if context.isStale || end <= Date() {
                Text("Done")
            } else {
                Text(timerInterval: Date()...end, countsDown: true)
            }
        } else {
            Text(context.attributes.startedAt, style: .timer)
        }
    }
}

private struct LockScreenView: View {
    let context: ActivityViewContext<FocusActivityAttributes>

    var body: some View {
        HStack(spacing: 14) {
            Image(systemName: "shield.fill")
                .font(.title)
                .foregroundStyle(Palette.focus)
            VStack(alignment: .leading, spacing: 4) {
                Text(context.isStale ? "Session complete" : (context.state.endsAt == nil ? "Focus Mode is on" : "Focus session"))
                    .font(.headline)
                    .foregroundStyle(.white)
                if let intention = context.attributes.intention {
                    Text(intention).font(.subheadline).foregroundStyle(.white.opacity(0.8)).lineLimit(1)
                } else {
                    Text("Distracting apps are blocked").font(.subheadline).foregroundStyle(.white.opacity(0.8))
                }
                if let end = context.state.endsAt, !context.isStale {
                    ProgressView(timerInterval: context.attributes.startedAt...max(context.attributes.startedAt, end), countsDown: false) {
                        EmptyView()
                    } currentValueLabel: {
                        EmptyView()
                    }
                    .tint(Palette.focus)
                }
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 8) {
                RemainingText(context: context)
                    .font(.title2.weight(.bold))
                    .monospacedDigit()
                    .foregroundStyle(.white)
                if !context.state.isStrict && !context.isStale {
                    Button(intent: StopFocusSessionIntent()) {
                        Text("End").font(.caption.weight(.semibold))
                    }
                    .tint(.white.opacity(0.25))
                }
            }
        }
        .padding(16)
    }
}

// MARK: - Control Center

struct StartFocusControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.aryanvbw.focus.control.start") {
            ControlWidgetButton(action: StartFocusSessionIntent()) {
                Label("Start Focus", systemImage: "timer")
            }
        }
        .displayName("Start Focus Session")
        .description("Blocks your distracting apps for your default session length.")
    }
}
