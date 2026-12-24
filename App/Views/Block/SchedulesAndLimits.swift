import FamilyControls
import FocusCore
import FocusDesign
import FocusScreenTime
import SwiftUI

// MARK: - Schedules

/// Explains that a feature is saved but inactive until Screen Time access is allowed.
private struct AccessNeededSection: View {
    @Environment(AppModel.self) private var model
    let feature: String

    var body: some View {
        Section {
            Button {
                Task { await model.requestScreenTimeAccess() }
            } label: {
                IconRow(title: "Allow Screen Time access", subtitle: "\(feature) are saved, but start working only after you allow access.", symbol: "hourglass", tint: Palette.warning)
            }
        }
    }
}

struct SchedulesView: View {
    @Environment(AppModel.self) private var model
    @State private var editing: FocusSchedule?

    var body: some View {
        List {
            if !model.isAuthorized {
                AccessNeededSection(feature: "Schedules")
            }
            if model.schedules.isEmpty {
                ContentUnavailableView(
                    "No schedules yet",
                    systemImage: "calendar.badge.clock",
                    description: Text("Block your distracting apps automatically, for example during work hours or at bedtime.")
                )
            }
            ForEach(model.schedules) { schedule in
                Button { editing = schedule } label: {
                    ScheduleRow(schedule: schedule, isActive: model.activeSchedules().contains { $0.id == schedule.id })
                }
                .buttonStyle(.plain)
                .swipeActions {
                    Button("Delete", role: .destructive) { model.delete(schedule) }
                }
            }
        }
        .navigationTitle("Schedules")
        .toolbar {
            Button("Add", systemImage: "plus") { editing = .newDefault() }
                .disabled(model.schedules.count >= FocusConstants.maximumSchedules)
        }
        .sheet(item: $editing) { schedule in
            ScheduleEditor(schedule: schedule, isNew: !model.schedules.contains { $0.id == schedule.id })
        }
    }
}

private struct ScheduleRow: View {
    @Environment(AppModel.self) private var model
    let schedule: FocusSchedule
    let isActive: Bool

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 8) {
                    Text(schedule.name).font(.headline)
                    if isActive { StatusBadge(text: "On now") }
                }
                Text("\(WeekdayText.summary(schedule.weekdays)) · \(timeText(schedule.start)) – \(timeText(schedule.end))")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Toggle("Enabled", isOn: Binding(get: { schedule.isEnabled }, set: { model.setEnabled($0, schedule: schedule) }))
                .labelsHidden()
        }
        .contentShape(Rectangle())
    }

    private func timeText(_ time: TimeOfDay) -> String { time.date(on: Date()).shortTime }
}

private struct ScheduleEditor: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State var schedule: FocusSchedule
    let isNew: Bool
    @State private var error: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Name", text: $schedule.name)
                }
                Section("Days") {
                    WeekdayPicker(selection: $schedule.weekdays)
                }
                Section {
                    DatePicker("Starts", selection: time(\.start), displayedComponents: .hourAndMinute)
                    DatePicker("Ends", selection: time(\.end), displayedComponents: .hourAndMinute)
                } footer: {
                    Text(schedule.spansMidnight ? "Ends the next morning. \(DurationText.short(TimeInterval(schedule.durationMinutes * 60))) long." : "\(DurationText.short(TimeInterval(schedule.durationMinutes * 60))) long.")
                }
                if let error {
                    Section { Text(error).foregroundStyle(Palette.danger) }
                }
                if !isNew {
                    Section {
                        Button("Delete schedule", role: .destructive) {
                            model.delete(schedule)
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle(isNew ? "New schedule" : "Edit schedule")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        error = model.save(schedule)
                        if error == nil { dismiss() }
                    }
                }
            }
        }
    }

    private func time(_ keyPath: WritableKeyPath<FocusSchedule, TimeOfDay>) -> Binding<Date> {
        Binding(
            get: { schedule[keyPath: keyPath].date(on: Date()) },
            set: { schedule[keyPath: keyPath] = TimeOfDay(date: $0) }
        )
    }
}

struct WeekdayPicker: View {
    @Binding var selection: Set<Int>

    var body: some View {
        HStack(spacing: 6) {
            ForEach(WeekdayText.orderedWeekdays, id: \.self) { day in
                let on = selection.contains(day)
                Button {
                    if on { selection.remove(day) } else { selection.insert(day) }
                } label: {
                    Text(WeekdayText.veryShort(day))
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity, minHeight: 36)
                        .foregroundStyle(on ? .white : .primary)
                        .background(on ? AnyShapeStyle(Palette.primary) : AnyShapeStyle(.quaternary), in: Circle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(WeekdayText.full(day))
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(.vertical, 4)
    }
}

enum WeekdayText {
    /// Calendar weekday numbers starting at the user's first weekday.
    static var orderedWeekdays: [Int] {
        let first = Calendar.current.firstWeekday
        return (0..<7).map { ((first - 1 + $0) % 7) + 1 }
    }

    static func veryShort(_ day: Int) -> String { Calendar.current.veryShortStandaloneWeekdaySymbols[day - 1] }
    static func short(_ day: Int) -> String { Calendar.current.shortStandaloneWeekdaySymbols[day - 1] }
    static func full(_ day: Int) -> String { Calendar.current.standaloneWeekdaySymbols[day - 1] }

    static func summary(_ days: Set<Int>) -> String {
        if days == FocusSchedule.everyDay { return "Every day" }
        if days == FocusSchedule.weekdaysMondayToFriday { return "Weekdays" }
        if days == [1, 7] { return "Weekends" }
        return orderedWeekdays.filter(days.contains).map(short).joined(separator: ", ")
    }
}

// MARK: - Daily limits

struct LimitsView: View {
    @Environment(AppModel.self) private var model
    @State private var editing: AppLimit?

    var body: some View {
        List {
            if !model.isAuthorized {
                AccessNeededSection(feature: "Daily limits")
            }
            if model.limits.isEmpty {
                ContentUnavailableView(
                    "No daily limits",
                    systemImage: "hourglass",
                    description: Text("Give an app a daily budget. When it runs out, the app is blocked until midnight.")
                )
            }
            ForEach(model.limits) { limit in
                Button { editing = limit } label: {
                    LimitRow(limit: limit, reached: model.reachedLimitIDs.contains(limit.id))
                }
                .buttonStyle(.plain)
                .swipeActions {
                    Button("Delete", role: .destructive) { model.delete(limit) }
                }
            }
        }
        .navigationTitle("Daily limits")
        .toolbar {
            Button("Add", systemImage: "plus") { editing = AppLimit(name: "", dailyMinutes: 30) }
                .disabled(model.limits.count >= FocusConstants.maximumLimits)
        }
        .sheet(item: $editing) { limit in
            LimitEditor(limit: limit, isNew: !model.limits.contains { $0.id == limit.id })
        }
    }
}

private struct LimitRow: View {
    @Environment(AppModel.self) private var model
    let limit: AppLimit
    let reached: Bool

    var body: some View {
        HStack(spacing: 12) {
            AppIcons(selection: SelectionCodec.decode(limit.selectionData))
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 8) {
                    Text(limit.name).font(.headline)
                    if reached { StatusBadge(text: "Used up", tint: Palette.warning) }
                }
                Text("\(DurationText.short(TimeInterval(limit.dailyMinutes * 60))) a day")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Toggle("Enabled", isOn: Binding(get: { limit.isEnabled }, set: { model.setEnabled($0, limit: limit) }))
                .labelsHidden()
        }
        .contentShape(Rectangle())
    }
}

/// Up to three app icons from a selection, drawn by Screen Time.
private struct AppIcons: View {
    let selection: FamilyActivitySelection?

    var body: some View {
        HStack(spacing: -8) {
            if let selection {
                ForEach(Array(selection.applicationTokens.prefix(3)), id: \.self) { token in
                    Label(token).labelStyle(.iconOnly).frame(width: 28, height: 28)
                }
                if selection.applicationTokens.isEmpty {
                    ForEach(Array(selection.categoryTokens.prefix(3)), id: \.self) { token in
                        Label(token).labelStyle(.iconOnly).frame(width: 28, height: 28)
                    }
                }
            }
        }
        .frame(minWidth: 28)
    }
}

private struct LimitEditor: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State var limit: AppLimit
    let isNew: Bool
    @State private var selection = FamilyActivitySelection()
    @State private var picking = false
    @State private var error: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Name, for example Social", text: $limit.name)
                }
                Section {
                    Button { picking = true } label: {
                        HStack {
                            Text("Apps and websites")
                            Spacer()
                            Text(selection.summary ?? "Choose").foregroundStyle(.secondary)
                        }
                    }
                    .familyActivityPicker(headerText: "Apps that share this daily limit", isPresented: $picking, selection: $selection)
                    Picker("Daily limit", selection: $limit.dailyMinutes) {
                        ForEach(AppLimit.minuteOptions, id: \.self) { minutes in
                            Text(DurationText.short(TimeInterval(minutes * 60))).tag(minutes)
                        }
                    }
                } footer: {
                    Text("Time is shared across everything you pick. Earlier use today counts too. Limits reset at midnight.")
                }
                if let error {
                    Section { Text(error).foregroundStyle(Palette.danger) }
                }
                if !isNew {
                    Section {
                        Button("Delete limit", role: .destructive) {
                            model.delete(limit)
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle(isNew ? "New limit" : "Edit limit")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        limit.selectionData = SelectionCodec.encode(selection) ?? Data()
                        limit.itemCount = SelectionCodec.itemCount(selection)
                        error = model.save(limit)
                        if error == nil { dismiss() }
                    }
                }
            }
            .onAppear {
                selection = SelectionCodec.decode(limit.selectionData) ?? FamilyActivitySelection()
            }
        }
    }
}

// MARK: - Mindful Pause setup

struct MindfulPauseSetupView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openURL) private var openURL

    var body: some View {
        @Bindable var model = model
        let week = model.interventionSummary(sinceDays: 7)
        List {
            Section {
                Text("Each time you open a chosen app, Focus shows a short breathing pause and asks why you're opening it. You can still continue; most of the time you won't want to.")
                    .font(.subheadline)
            }

            Section {
                ForEach(DistractingApp.allCases) { app in
                    DisclosureGroup {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("1. Open Shortcuts and go to Automation.")
                            Text("2. Tap + and choose App.")
                            Text("3. Pick \(app.displayName), check “Is Opened” and choose “Run Immediately”.")
                            Text("4. Add the action “Mindful Pause” from Focus.")
                            Text("5. Tap App in the action and choose \(app.displayName).")
                        }
                        .font(.subheadline)
                        .padding(.vertical, 4)
                    } label: {
                        Label(app.displayName, systemImage: app.symbolName)
                    }
                }
                Button("Open Shortcuts") {
                    if let url = URL(string: "shortcuts://") { openURL(url) }
                }
            } header: {
                Text("Set up an automation per app")
            } footer: {
                Text("On iOS 27 automations live inside a shortcut: create one with the Mindful Pause action, then add the “When app is opened” trigger. iOS may show the app for a moment before the pause appears.")
            }

            Section("Pause") {
                Stepper("Breathe for \(model.settings.pauseSeconds) seconds", value: $model.settings.pauseSeconds, in: 3...30)
                Stepper("Then allow \(model.settings.passMinutes) min without pausing", value: $model.settings.passMinutes, in: 1...60)
                Button("Try it now") { model.presentIntervention(for: .instagram) }
            }

            Section("Last 7 days") {
                LabeledContent("Pauses", value: "\(week.total)")
                LabeledContent("Skipped the app", value: "\(week.resisted)")
                if let rate = week.resistRate {
                    LabeledContent("Kept your intention", value: rate.formatted(.percent.precision(.fractionLength(0))))
                }
            }
        }
        .navigationTitle("Mindful Pause")
    }
}
