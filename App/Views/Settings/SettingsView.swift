import FocusCore
import FocusDesign
import SwiftUI

struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openURL) private var openURL
    @State private var confirmReset = false

    var body: some View {
        @Bindable var model = model
        NavigationStack {
            Form {
                Section("Focus sessions") {
                    Stepper("Session: \(model.settings.sessionMinutes) min", value: $model.settings.sessionMinutes, in: FocusConstants.minimumSessionMinutes...120, step: 5)
                    Stepper("Short break: \(model.settings.shortBreakMinutes) min", value: $model.settings.shortBreakMinutes, in: 3...15)
                    Stepper("Long break: \(model.settings.longBreakMinutes) min", value: $model.settings.longBreakMinutes, in: 10...45, step: 5)
                    Stepper("Long break every \(model.settings.sessionsBeforeLongBreak) sessions", value: $model.settings.sessionsBeforeLongBreak, in: 2...8)
                    Stepper("Daily goal: \(DurationText.short(TimeInterval(model.settings.dailyGoalMinutes * 60)))", value: $model.settings.dailyGoalMinutes, in: 15...480, step: 15)
                }

                Section {
                    if model.screenTimeAvailable {
                        Toggle("Strict mode", isOn: $model.settings.strictMode)
                        Toggle("Allow short unlocks", isOn: $model.settings.allowTemporaryUnlock)
                            .disabled(model.settings.strictMode)
                        if model.settings.temporaryUnlockAvailable {
                            Stepper("Unlock for \(model.settings.temporaryUnlockMinutes) min", value: $model.settings.temporaryUnlockMinutes, in: 1...15)
                        }
                    } else {
                        Text("Blocking apps needs the full version of Focus, built with a paid Apple Developer account.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                } header: {
                    Text("Blocking")
                } footer: {
                    if model.screenTimeAvailable {
                        Text("Strict mode: timer sessions can't be ended early, shields don't offer unlocks, and apps can't be deleted while a session runs. It applies to sessions you start after turning it on.")
                    }
                }

                Section("Notifications") {
                    if model.notificationsAllowed == false {
                        Button("Turn on notifications") {
                            Task {
                                await model.requestNotifications()
                                if model.notificationsAllowed == false, let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                                    openURL(url)
                                }
                            }
                        }
                    }
                    Toggle("When a session ends", isOn: $model.settings.notifySessionEnd)
                    Toggle("Break reminders", isOn: $model.settings.breakReminders)
                    Toggle("Daily limit alerts", isOn: $model.settings.limitAlerts)
                    Toggle("Motivational quotes", isOn: $model.settings.motivationalQuotes)
                }

                Section("Appearance") {
                    Picker("Theme", selection: $model.settings.appearance) {
                        ForEach(FocusSettings.Appearance.allCases) { Text($0.title).tag($0) }
                    }
                }

                Section("Permissions") {
                    if model.screenTimeAvailable {
                        permissionRow("Screen Time", granted: model.isAuthorized) {
                            Task { await model.requestScreenTimeAccess() }
                        }
                    }
                    permissionRow("Notifications", granted: model.notificationsAllowed == true) {
                        Task { await model.requestNotifications() }
                    }
                    NavigationLink { ShortsReelsView() } label: {
                        HStack {
                            Text("Safari extension")
                            Spacer()
                            Text(model.safariExtensionEnabled == true ? "On" : "Set up").foregroundStyle(.secondary)
                        }
                    }
                }

                Section {
                    Label("Everything stays on this iPhone. Focus has no account, no servers and no analytics. Screen Time hides app names and usage even from Focus.", systemImage: "lock.shield.fill")
                        .font(.subheadline)
                } header: {
                    Text("Privacy")
                }

                Section("About") {
                    LabeledContent("Version", value: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0")
                    if let url = URL(string: "https://github.com/AryanVBW/focus") {
                        Link("Source code on GitHub", destination: url)
                    }
                }

                Section {
                    Button("Reset all data", role: .destructive) { confirmReset = true }
                } footer: {
                    Text("Ends the session, removes every block, schedule and limit, and deletes your history.")
                }
            }
            .navigationTitle("Settings")
            .confirmationDialog("Reset all data?", isPresented: $confirmReset, titleVisibility: .visible) {
                Button("Reset", role: .destructive) { model.resetAllData() }
            } message: {
                Text("This can't be undone.")
            }
            .task { await model.refreshSystemState() }
        }
    }

    private func permissionRow(_ title: String, granted: Bool, request: @escaping () -> Void) -> some View {
        HStack {
            Text(title)
            Spacer()
            if granted {
                Label("Allowed", systemImage: "checkmark.circle.fill")
                    .labelStyle(.titleAndIcon)
                    .foregroundStyle(Palette.success)
            } else {
                Button("Allow", action: request)
            }
        }
    }
}
