import FamilyControls
import FocusCore
import FocusDesign
import SwiftUI

struct HomeView: View {
    @Environment(AppModel.self) private var model
    @State private var pickApps = false

    var body: some View {
        @Bindable var model = model
        NavigationStack {
            ScrollView {
                VStack(spacing: 28) {
                    hero
                    SetupChecklist(pickApps: $pickApps)
                    TodaySection()
                    QuickActions()
                    ProtectionStatusCard()
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 32)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle(FocusMessages.greeting(for: Date()))
            .navigationSubtitle(model.isFocusActive ? "Focus Mode is protecting you" : "Ready to focus today?")
            .familyActivityPicker(
                headerText: "Choose the apps that pull you in",
                footerText: "They're blocked while Focus Mode, a timer or a schedule is on. Include YouTube, Instagram, TikTok and Snapchat.",
                isPresented: $pickApps,
                selection: $model.focusSelection
            )
        }
    }

    private var hero: some View {
        VStack(spacing: 12) {
            Text(model.isFocusActive ? "Focus Mode is on" : "Tap to turn on Focus Mode")
                .font(.headline)
                .foregroundStyle(model.isFocusActive ? Palette.focus : .secondary)
                .contentTransition(.opacity)
            FocusOrb(isActive: model.isFocusActive) {
                withAnimation(.smooth) { model.toggleFocusMode() }
            }
            sessionCaption
        }
        .padding(.top, 8)
    }

    @ViewBuilder
    private var sessionCaption: some View {
        if let session = model.activeSession, session.isRunning(at: Date()) {
            if let end = session.plannedEnd {
                HStack(spacing: 6) {
                    Image(systemName: "timer")
                    Text(timerInterval: Date()...max(Date(), end), countsDown: true)
                        .monospacedDigit()
                    Text("left")
                }
                .font(.subheadline.weight(.medium))
            } else {
                HStack(spacing: 6) {
                    Text("Blocking distractions for")
                    Text(session.startedAt, style: .timer).monospacedDigit()
                }
                .font(.subheadline)
                .foregroundStyle(.secondary)
            }
        } else if let schedule = model.activeSchedules().first {
            Label("\(schedule.name) is blocking apps", systemImage: "calendar.badge.clock")
                .font(.subheadline)
                .foregroundStyle(.secondary)
        } else {
            Text("Block distractions and stay focused")
                .font(.subheadline)
                .foregroundStyle(.secondary)
        }
    }
}

// MARK: - Setup checklist

private struct SetupChecklist: View {
    @Environment(AppModel.self) private var model
    @Binding var pickApps: Bool
    @AppStorage("focus.home.hideChecklist") private var hidden = false

    private var items: [(title: String, detail: String, done: Bool, action: () -> Void)] {
        var items: [(title: String, detail: String, done: Bool, action: () -> Void)] = []
        if model.screenTimeAvailable {
            items.append(("Allow Screen Time access", "Lets Focus block apps. Your usage stays private.", model.isAuthorized, {
                Task { await model.requestScreenTimeAccess() }
            }))
            items.append(("Choose distracting apps", "Pick YouTube, Instagram and the apps you scroll.", !model.focusSelection.isEmpty, {
                pickApps = true
            }))
        }
        items.append(("Turn on the Safari extension", "Removes Shorts and Reels in Safari.", model.safariExtensionEnabled == true, {
            model.selectedTab = .block
        }))
        items.append(("Add a Mindful Pause", "A breathing pause before Instagram or YouTube opens.", model.events.contains { $0.kind == .interventionShown }, {
            model.selectedTab = .block
        }))
        return items
    }

    var body: some View {
        let items = items
        let remaining = items.filter { !$0.done }.count
        if remaining > 0, !hidden {
            VStack(alignment: .leading, spacing: 14) {
                SectionTitle("Finish setting up") {
                    Button("Hide") { withAnimation { hidden = true } }
                        .font(.subheadline)
                }
                ForEach(items.indices, id: \.self) { index in
                    let item = items[index]
                    Button(action: item.action) {
                        HStack(spacing: 12) {
                            Image(systemName: item.done ? "checkmark.circle.fill" : "circle")
                                .font(.title3)
                                .foregroundStyle(item.done ? Palette.success : Palette.primary)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(item.title).font(.subheadline.weight(.semibold))
                                    .strikethrough(item.done, color: .secondary)
                                Text(item.detail).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            if !item.done {
                                Image(systemName: "chevron.right").font(.caption.weight(.semibold)).foregroundStyle(.tertiary)
                            }
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .disabled(item.done)
                }
            }
            .focusCard()
        }
    }
}

// MARK: - Today

private struct TodaySection: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Today's progress")
            TimelineView(.periodic(from: Date(), by: 60)) { context in
                let focus = model.todayFocusSeconds(at: context.date)
                let goal = Double(max(1, model.settings.dailyGoalMinutes) * 60)
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                    StatTile(value: DurationText.short(focus), label: "Focus time", symbol: "clock.fill", tint: Palette.primary)
                    StatTile(value: "\(model.blockedToday)", label: "Blocked today", symbol: "shield.fill", tint: Palette.focus)
                    StatTile(value: "\(model.streak(at: context.date))", label: "Day streak", symbol: "flame.fill", tint: Palette.warning)
                    StatTile(value: "\(Int(min(1, focus / goal) * 100))%", label: "Daily goal", symbol: "target", tint: Palette.success)
                }
            }
        }
    }
}

// MARK: - Quick actions

private struct QuickActions: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Quick actions")
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                action("\(model.settings.sessionMinutes)-min session", "timer", Palette.primary) {
                    model.selectedTab = .timer
                    if !model.isFocusActive { model.startTimer(minutes: model.settings.sessionMinutes) }
                }
                action("YouTube, no Shorts", "play.rectangle.fill", Palette.danger) {
                    model.browser = BrowserRequest(site: .youtube)
                }
                if model.screenTimeAvailable {
                    NavigationLink { SchedulesView() } label: { tile("Schedules", "calendar.badge.clock", Palette.secondary) }
                        .buttonStyle(.plain)
                    NavigationLink { LimitsView() } label: { tile("Daily limits", "hourglass", Palette.warning) }
                        .buttonStyle(.plain)
                } else {
                    action("Instagram, no Reels", "camera.fill", Palette.focus) {
                        model.browser = BrowserRequest(site: .instagram)
                    }
                    NavigationLink { MindfulPauseSetupView() } label: { tile("Mindful Pause", "wind", Palette.secondary) }
                        .buttonStyle(.plain)
                }
            }
        }
    }

    private func action(_ title: String, _ symbol: String, _ tint: Color, perform: @escaping () -> Void) -> some View {
        Button(action: perform) { tile(title, symbol, tint) }
            .buttonStyle(.plain)
    }

    private func tile(_ title: String, _ symbol: String, _ tint: Color) -> some View {
        HStack(spacing: 10) {
            Image(systemName: symbol)
                .font(.body.weight(.semibold))
                .foregroundStyle(tint)
            Text(title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(1)
                .minimumScaleFactor(0.8)
            Spacer(minLength: 0)
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassEffect(.regular.interactive(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

// MARK: - Protection status (Android's "Blocking Protection" card)

private struct ProtectionStatusCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionTitle("Blocking protection")
            VStack(spacing: 0) {
                row("Focus Mode", model.isFocusActive ? "On" : (model.activeSchedules().isEmpty ? "Off" : "On by schedule"), on: model.isFocusActive || !model.activeSchedules().isEmpty, symbol: "shield.lefthalf.filled")
                Divider().padding(.leading, 40)
                row("Shorts & Reels in Safari", safariText, on: model.safariExtensionEnabled == true, symbol: "safari")
                if model.screenTimeAvailable {
                    Divider().padding(.leading, 40)
                    row("Distracting apps", model.focusSelection.summary ?? "None chosen", on: !model.focusSelection.isEmpty, symbol: "app.badge")
                    Divider().padding(.leading, 40)
                    row("Daily limits", limitsText, on: model.limits.contains(where: \.isEnabled), symbol: "hourglass")
                    Divider().padding(.leading, 40)
                    row("Always blocked", alwaysText, on: !model.alwaysSelection.isEmpty || model.settings.blockAdultContent, symbol: "lock.fill")
                } else {
                    Divider().padding(.leading, 40)
                    row("Blocking apps", "Full version only", on: false, symbol: "app.badge")
                }
            }
            .focusCard(padding: 4)
        }
    }

    private var safariText: String {
        switch model.safariExtensionEnabled {
        case true?: "Extension on"
        case false?: "Extension off"
        case nil: "Check in Safari settings"
        }
    }

    private var limitsText: String {
        let enabled = model.limits.filter(\.isEnabled).count
        guard enabled > 0 else { return "None" }
        let reached = model.limits.filter { model.reachedLimitIDs.contains($0.id) }.count
        return reached > 0 ? "\(enabled) set · \(reached) reached today" : "\(enabled) set"
    }

    private var alwaysText: String {
        var parts: [String] = []
        if let summary = model.alwaysSelection.summary { parts.append(summary) }
        if model.settings.blockAdultContent { parts.append("adult sites") }
        return parts.isEmpty ? "Nothing" : parts.joined(separator: " · ")
    }

    private func row(_ title: String, _ value: String, on: Bool, symbol: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: symbol)
                .foregroundStyle(on ? Palette.success : Color.secondary)
                .frame(width: 24)
            Text(title).font(.subheadline)
            Spacer()
            Text(value)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.trailing)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 12)
        .accessibilityElement(children: .combine)
    }
}
