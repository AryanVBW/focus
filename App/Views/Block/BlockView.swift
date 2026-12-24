import FamilyControls
import FocusCore
import FocusDesign
import SwiftUI

struct BlockView: View {
    @Environment(AppModel.self) private var model
    @State private var pickFocusApps = false
    @State private var pickAlwaysApps = false

    var body: some View {
        @Bindable var model = model
        NavigationStack {
            List {
                if !model.screenTimeAvailable {
                    Section {
                        IconRow(
                            title: "Focus Free",
                            subtitle: "Removes Shorts and Reels on the web and adds Mindful Pause. Blocking the YouTube and Instagram apps, schedules and limits need the full version, which Apple only allows with a paid developer account.",
                            symbol: "info.circle.fill",
                            tint: Palette.secondary
                        )
                    }
                } else if !model.isAuthorized {
                    Section {
                        Button {
                            Task { await model.requestScreenTimeAccess() }
                        } label: {
                            IconRow(title: "Allow Screen Time access", subtitle: "Needed to block apps. Focus never sees which apps you use.", symbol: "hourglass", tint: Palette.warning)
                        }
                    }
                }

                Section {
                    NavigationLink { ShortsReelsView() } label: {
                        IconRow(title: "Shorts & Reels", subtitle: shortsSubtitle, symbol: "rectangle.stack.badge.minus", tint: Palette.danger)
                    }
                    Button {
                        model.browser = BrowserRequest(site: .youtube)
                    } label: {
                        IconRow(title: "Focus Browser", subtitle: "YouTube and Instagram without Shorts or Reels", symbol: "safari", tint: Palette.secondary)
                    }
                    NavigationLink { MindfulPauseSetupView() } label: {
                        IconRow(title: "Mindful Pause", subtitle: "A breathing pause before an app opens", symbol: "wind", tint: Palette.focus)
                    }
                } header: {
                    Text("Short videos")
                } footer: {
                    Text("iOS doesn't let apps change what's inside YouTube or Instagram. Focus removes Shorts and Reels on the web, blocks the apps while you focus, and adds a pause before they open.")
                }

                if model.screenTimeAvailable {
                    screenTimeSections
                }
            }
            .navigationTitle("Block")
        }
    }

    @ViewBuilder
    private var screenTimeSections: some View {
        @Bindable var model = model
        Section("During focus") {
                    Button { pickFocusApps = true } label: {
                        IconRow(title: "Distracting apps", subtitle: model.focusSelection.summary ?? "Choose apps, categories or websites", symbol: "app.badge", tint: Palette.primary)
                    }
                    .familyActivityPicker(
                        headerText: "Choose the apps that pull you in",
                        footerText: "Blocked while Focus Mode, a timer or a schedule is on.",
                        isPresented: $pickFocusApps,
                        selection: $model.focusSelection
                    )
                    NavigationLink { WebsitesView() } label: {
                        IconRow(title: "Websites", subtitle: websitesSubtitle, symbol: "globe", tint: Palette.secondary)
                    }
                }

                Section("Automatic") {
                    NavigationLink { SchedulesView() } label: {
                        IconRow(title: "Schedules", subtitle: schedulesSubtitle, symbol: "calendar.badge.clock", tint: Palette.success)
                    }
                    NavigationLink { LimitsView() } label: {
                        IconRow(title: "Daily limits", subtitle: limitsSubtitle, symbol: "hourglass", tint: Palette.warning)
                    }
                }

                Section {
                    Button { pickAlwaysApps = true } label: {
                        IconRow(title: "Always blocked", subtitle: model.alwaysSelection.summary ?? "Nothing yet", symbol: "lock.fill", tint: .gray)
                    }
                    .familyActivityPicker(
                        headerText: "Always blocked",
                        footerText: "These stay blocked all the time, even when Focus Mode is off.",
                        isPresented: $pickAlwaysApps,
                        selection: $model.alwaysSelection
                    )
                    Toggle(isOn: $model.settings.blockAdultContent) {
                        IconRow(title: "Adult content filter", subtitle: "Apple's web filter, in Safari and in apps", symbol: "eye.slash.fill", tint: .gray)
                    }
                } header: {
                    Text("Always")
                }
    }

    private var shortsSubtitle: String {
        let on = DistractingApp.webCleanable.filter { model.settings.web.isEnabled($0) }.count
        let safari = model.safariExtensionEnabled == false ? " · Safari extension off" : ""
        return "Removed on \(on) of \(DistractingApp.webCleanable.count) sites\(safari)"
    }

    private var websitesSubtitle: String {
        let count = DomainRules.focusDomains(for: model.settings).count
        return count == 0 ? "None" : "\(count) blocked during focus"
    }

    private var schedulesSubtitle: String {
        let enabled = model.schedules.filter(\.isEnabled).count
        if let active = model.activeSchedules().first { return "\(active.name) is on now" }
        return enabled == 0 ? "Block apps at set times" : "\(enabled) on"
    }

    private var limitsSubtitle: String {
        let enabled = model.limits.filter(\.isEnabled).count
        return enabled == 0 ? "Daily time limits for apps" : "\(enabled) on"
    }
}

// MARK: - Shorts & Reels

struct ShortsReelsView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.openURL) private var openURL

    var body: some View {
        @Bindable var model = model
        List {
            Section {
                IconRow(title: "In Safari", subtitle: "The Focus Safari extension removes Shorts, Reels and Spotlight, and opens Shorts as normal videos.", symbol: "safari", tint: Palette.secondary)
                if model.screenTimeAvailable {
                    IconRow(title: "In the apps", subtitle: "Add YouTube and Instagram to your distracting apps. They're blocked while you focus.", symbol: "app.badge", tint: Palette.primary)
                } else {
                    IconRow(title: "In the Focus Browser", subtitle: "YouTube, Instagram, Facebook and Reddit inside Focus, with Shorts and Reels removed.", symbol: "app.badge", tint: Palette.primary)
                }
                IconRow(title: "Before opening", subtitle: "Mindful Pause asks why you're opening the app, every time.", symbol: "wind", tint: Palette.focus)
            } header: {
                Text("How it works on iPhone")
            }

            Section {
                HStack {
                    Label("Safari extension", systemImage: "puzzlepiece.extension")
                    Spacer()
                    switch model.safariExtensionEnabled {
                    case true?: StatusBadge(text: "On")
                    case false?: StatusBadge(text: "Off", tint: Palette.danger)
                    case nil: StatusBadge(text: "Check", tint: .gray)
                    }
                }
                VStack(alignment: .leading, spacing: 8) {
                    step(1, "Open Settings → Apps → Safari → Extensions.")
                    step(2, "Turn on “Focus Shorts & Reels Blocker”.")
                    step(3, "Allow it on youtube.com, instagram.com, facebook.com, tiktok.com and snapchat.com.")
                }
                .font(.subheadline)
                .padding(.vertical, 4)
                Button("Open Settings") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                }
            } header: {
                Text("Turn on in Safari")
            } footer: {
                Text("The extension only runs on these five sites. It reports counts to Focus, never what you watch.")
            }

            Section("Remove on the web") {
                ForEach(DistractingApp.webCleanable) { app in
                    Toggle(isOn: Binding(
                        get: { model.settings.web.isEnabled(app) },
                        set: { model.settings.web.setEnabled($0, for: app) }
                    )) {
                        Label(app == .tiktok ? "TikTok (whole site)" : "\(app.displayName) \(app.shortFormName)", systemImage: app.symbolName)
                    }
                }
            }

            Section {
                Toggle("Open Shorts as regular videos", isOn: $model.settings.web.redirectShorts)
                Toggle("Only while Focus Mode is on", isOn: $model.settings.web.onlyDuringFocus)
            } footer: {
                Text("A Short someone sends you still plays, but you can't swipe to the next one.")
            }

            Section {
                ForEach(DistractingApp.browsable) { site in
                    Button {
                        model.browser = BrowserRequest(site: site)
                    } label: {
                        Label("Open \(site.displayName) in Focus Browser", systemImage: site.symbolName)
                    }
                }
            } header: {
                Text("Focus Browser")
            } footer: {
                Text("Works without the Safari extension. Google may not allow signing in to YouTube inside other apps.")
            }

            Section("More ways to cut down") {
                Text("In the YouTube app: Settings → Time management → Shorts feed limit. You can set it as low as zero.")
                Text("Remove YouTube and Instagram from your Home Screen and use them in Safari, where Shorts and Reels are gone.")
            }
            .font(.subheadline)
        }
        .navigationTitle("Shorts & Reels")
        .task { await model.refreshSystemState() }
    }

    private func step(_ number: Int, _ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text("\(number)")
                .font(.caption.weight(.bold))
                .foregroundStyle(.white)
                .frame(width: 20, height: 20)
                .background(Palette.primary, in: Circle())
            Text(text)
        }
    }
}

// MARK: - Websites

struct WebsitesView: View {
    @Environment(AppModel.self) private var model
    @State private var input = ""
    @State private var error: String?

    var body: some View {
        @Bindable var model = model
        List {
            Section {
                ForEach(WebsiteCategory.allCases) { category in
                    Toggle(isOn: Binding(
                        get: { model.settings.blockedWebsiteCategories.contains(category) },
                        set: { on in
                            if on { model.settings.blockedWebsiteCategories.insert(category) } else { model.settings.blockedWebsiteCategories.remove(category) }
                        }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Label(category.title, systemImage: category.symbolName)
                            Text(category.subtitle).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            } header: {
                Text("Categories")
            }

            Section {
                HStack {
                    TextField("example.com", text: $input)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .submitLabel(.done)
                        .onSubmit(add)
                    Button("Add", action: add)
                        .disabled(input.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                if let error {
                    Text(error).font(.footnote).foregroundStyle(Palette.danger)
                }
                ForEach(model.settings.blockedWebsites, id: \.self) { domain in
                    Label(domain, systemImage: "globe")
                }
                .onDelete { model.settings.blockedWebsites.remove(atOffsets: $0) }
            } header: {
                Text("Your websites")
            } footer: {
                Text("\(DomainRules.focusDomains(for: model.settings).count) of \(FocusConstants.maximumFilteredDomains) websites. They're blocked in Safari and in apps that show web pages while Focus Mode, a timer or a schedule is on.")
            }
        }
        .navigationTitle("Websites")
    }

    private func add() {
        error = model.addBlockedWebsite(input)
        if error == nil { input = "" }
    }
}
