import FocusCore
import FocusDesign
import SwiftUI

/// A real focus timer. Android's Timer tab was a count-up stopwatch with fake
/// stats that blocked nothing; here a session blocks the distracting apps and
/// DeviceActivity ends it on time even if Focus is closed.
struct TimerView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 28) {
                    if let session = model.activeSession, session.isRunning(at: Date()) {
                        RunningSession(session: session)
                    } else if let breakState = model.breakState {
                        BreakTimer(state: breakState)
                    } else {
                        if model.breakSuggested { BreakSuggestion() }
                        SessionSetup()
                    }
                    TodaySummary()
                }
                .padding(20)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Timer")
        }
    }
}

// MARK: - Setup

private struct SessionSetup: View {
    @Environment(AppModel.self) private var model
    @State private var minutes: Int?
    @State private var intention = ""
    @FocusState private var intentionFocused: Bool

    private let presets = [15, 25, 45, 60, 90]

    var body: some View {
        let length = minutes ?? model.settings.sessionMinutes
        VStack(spacing: 22) {
            ZStack {
                ProgressRing(progress: 1, lineWidth: 16)
                VStack(spacing: 4) {
                    Text("\(length)")
                        .font(.system(size: 64, weight: .bold, design: .rounded))
                        .contentTransition(.numericText())
                    Text("minutes").font(.headline).foregroundStyle(.secondary)
                }
            }
            .frame(width: 230, height: 230)
            .accessibilityElement(children: .combine)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(presets, id: \.self) { preset in
                        Button("\(preset) min") { withAnimation { minutes = preset } }
                            .buttonStyle(.glass)
                            .tint(preset == length ? Palette.primary : nil)
                            .fontWeight(preset == length ? .semibold : .regular)
                    }
                }
                .padding(.horizontal, 2)
            }

            Stepper("Custom: \(length) min", value: Binding(get: { length }, set: { minutes = $0 }), in: FocusConstants.minimumSessionMinutes...FocusConstants.maximumSessionMinutes, step: 5)
                .focusCard(padding: 14)

            TextField("What will you focus on?", text: $intention)
                .focused($intentionFocused)
                .submitLabel(.done)
                .focusCard(padding: 14)

            Button {
                intentionFocused = false
                model.startTimer(minutes: length, intention: intention)
                intention = ""
            } label: {
                Label("Start focus session", systemImage: "play.fill")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
            }
            .buttonStyle(.glassProminent)
            .controlSize(.large)

            Text(blockingNote(minutes: length))
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
    }

    private func blockingNote(minutes: Int) -> String {
        let end = Date().addingTimeInterval(TimeInterval(minutes * 60)).shortTime
        var note: String
        if let summary = model.focusSelection.summary {
            note = "Blocks \(summary) until \(end)."
        } else {
            note = "Choose distracting apps in Block to have them blocked until \(end)."
        }
        if model.settings.strictMode { note += " Strict mode: you can't end it early." }
        return note
    }
}

// MARK: - Running

private struct RunningSession: View {
    @Environment(AppModel.self) private var model
    let session: FocusSession
    @State private var confirmEnd = false

    var body: some View {
        VStack(spacing: 22) {
            TimelineView(.periodic(from: Date(), by: 1)) { context in
                ZStack {
                    ProgressRing(progress: session.progress(at: context.date) ?? 1, lineWidth: 16, tint: Palette.brandGradient)
                    VStack(spacing: 6) {
                        if let end = session.plannedEnd {
                            Text(DurationText.clock(end.timeIntervalSince(context.date)))
                                .font(.system(size: 54, weight: .bold, design: .rounded))
                                .monospacedDigit()
                            Text("until \(end.shortTime)").font(.subheadline).foregroundStyle(.secondary)
                        } else {
                            Text(DurationText.clock(session.elapsed(at: context.date)))
                                .font(.system(size: 54, weight: .bold, design: .rounded))
                                .monospacedDigit()
                            Text("in Focus Mode").font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                }
                .frame(width: 260, height: 260)
            }
            .accessibilityElement(children: .combine)

            if let intention = session.intention {
                Label(intention, systemImage: "scope")
                    .font(.headline)
                    .multilineTextAlignment(.center)
            }

            Text(model.settings.motivationalQuotes ? FocusMessages.quote(for: Date()) : "Your distracting apps are blocked.")
                .font(.callout)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)

            if session.strict && session.kind == .timer {
                Label("Strict session. It can't be ended early.", systemImage: "lock.fill")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            } else {
                Button(role: .destructive) {
                    confirmEnd = true
                } label: {
                    Text(session.kind == .timer ? "End session" : "Turn off Focus Mode")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.glass)
                .controlSize(.large)
                .confirmationDialog("End this focus session?", isPresented: $confirmEnd, titleVisibility: .visible) {
                    Button("End now", role: .destructive) { model.endSession() }
                    Button("Keep focusing", role: .cancel) {}
                } message: {
                    Text("Your apps will unlock now.")
                }
            }
        }
        .task(id: session.id) {
            // Close the session the moment it ends while the app is open.
            guard let remaining = session.remaining(at: Date()) else { return }
            try? await Task.sleep(for: .seconds(remaining + 0.5))
            guard !Task.isCancelled else { return }
            if let current = model.activeSession, current.id == session.id, current.hasExpired(at: Date()) {
                model.endSession(force: true)
            }
        }
    }
}

// MARK: - Breaks

private struct BreakSuggestion: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let long = model.nextBreakIsLong
        let minutes = long ? model.settings.longBreakMinutes : model.settings.shortBreakMinutes
        VStack(alignment: .leading, spacing: 12) {
            Label("Session complete", systemImage: "checkmark.seal.fill")
                .font(.headline)
                .foregroundStyle(Palette.success)
            Text("Time for a \(minutes)-minute \(long ? "long " : "")break. Your apps stay unlocked during it.")
                .font(.subheadline)
            HStack {
                Button("Start break") { model.startBreak() }
                    .buttonStyle(.glassProminent)
                Button("Skip") { model.dismissBreakSuggestion() }
                    .buttonStyle(.glass)
            }
        }
        .focusCard()
    }
}

private struct BreakTimer: View {
    @Environment(AppModel.self) private var model
    let state: BreakState

    var body: some View {
        VStack(spacing: 22) {
            TimelineView(.periodic(from: Date(), by: 1)) { context in
                let remaining = state.endsAt.timeIntervalSince(context.date)
                let total = Double((state.isLong ? model.settings.longBreakMinutes : model.settings.shortBreakMinutes) * 60)
                ZStack {
                    ProgressRing(progress: max(0, remaining) / max(1, total), lineWidth: 16, tint: Palette.success)
                    VStack(spacing: 6) {
                        Text(remaining > 0 ? DurationText.clock(remaining) : "Done")
                            .font(.system(size: 54, weight: .bold, design: .rounded))
                            .monospacedDigit()
                        Text(state.isLong ? "long break" : "break").font(.subheadline).foregroundStyle(.secondary)
                    }
                }
                .frame(width: 260, height: 260)
            }
            Text("Stand up, drink some water, look at something far away.")
                .font(.callout)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
            HStack {
                Button("Start next session") {
                    model.endBreak()
                    model.startTimer(minutes: model.settings.sessionMinutes)
                }
                .buttonStyle(.glassProminent)
                Button("End break") { model.endBreak() }
                    .buttonStyle(.glass)
            }
        }
    }
}

// MARK: - Summary

private struct TodaySummary: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        HStack(spacing: 12) {
            StatTile(value: DurationText.short(model.todayFocusSeconds()), label: "Focused today", symbol: "clock.fill", tint: Palette.primary)
            StatTile(value: "\(model.completedTimersToday)", label: "Sessions done", symbol: "checkmark.circle.fill", tint: Palette.success)
            StatTile(value: "\(model.blockedToday)", label: "Blocked", symbol: "shield.fill", tint: Palette.focus)
        }
    }
}
