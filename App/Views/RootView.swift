import FamilyControls
import FocusCore
import FocusDesign
import SwiftUI

struct RootView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var model = model
        Group {
            if model.hasCompletedOnboarding {
                MainTabView()
            } else {
                OnboardingView()
            }
        }
        .fullScreenCover(item: $model.intervention) { request in
            MindfulPauseView(request: request)
        }
        .fullScreenCover(item: $model.browser) { request in
            FocusBrowserView(initialSite: request.site, initialURL: request.url)
        }
        .alert(
            model.alert?.title ?? "",
            isPresented: Binding(get: { model.alert != nil }, set: { if !$0 { model.alert = nil } }),
            presenting: model.alert
        ) { _ in
            Button("OK", role: .cancel) {}
        } message: { alert in
            Text(alert.message)
        }
        .preferredColorScheme(model.settings.appearance.colorScheme)
    }
}

struct MainTabView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var model = model
        TabView(selection: $model.selectedTab) {
            Tab("Home", systemImage: "house.fill", value: AppTab.home) { HomeView() }
            Tab("Timer", systemImage: "timer", value: AppTab.timer) { TimerView() }
            Tab("Block", systemImage: "shield.lefthalf.filled", value: AppTab.block) { BlockView() }
            Tab("Progress", systemImage: "chart.bar.fill", value: AppTab.progress) { ProgressScreen() }
            Tab("Settings", systemImage: "gearshape.fill", value: AppTab.settings) { SettingsView() }
        }
        .tabBarMinimizeBehavior(.onScrollDown)
    }
}

// MARK: - Shared helpers

extension FocusSettings.Appearance {
    var colorScheme: ColorScheme? {
        switch self {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }
}

extension FamilyActivitySelection {
    /// "6 apps · 2 categories · 1 website", or nil when empty.
    var summary: String? {
        var parts: [String] = []
        func add(_ count: Int, _ singular: String, _ plural: String) {
            if count > 0 { parts.append("\(count) \(count == 1 ? singular : plural)") }
        }
        add(applicationTokens.count, "app", "apps")
        add(categoryTokens.count, "category", "categories")
        add(webDomainTokens.count, "website", "websites")
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }
}

/// A list row with an icon tile, title and subtitle.
struct IconRow: View {
    let title: String
    var subtitle: String?
    let symbol: String
    var tint: Color = Palette.primary

    var body: some View {
        HStack(spacing: 14) {
            Image(systemName: symbol)
                .font(.body.weight(.semibold))
                .foregroundStyle(.white)
                .frame(width: 32, height: 32)
                .background(tint.gradient, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                // Explicit colours: inside a List button, `.primary` would resolve
                // to the button's tint and turn the whole row blue.
                Text(title).foregroundStyle(Color.primary)
                if let subtitle {
                    Text(subtitle)
                        .font(.footnote)
                        .foregroundStyle(Color.secondary)
                }
            }
        }
        .padding(.vertical, 2)
    }
}

/// A small coloured capsule, for example "Active now".
struct StatusBadge: View {
    let text: String
    var tint: Color = Palette.success

    var body: some View {
        Text(text)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .foregroundStyle(tint)
            .background(tint.opacity(0.15), in: Capsule())
    }
}

extension Date {
    var shortTime: String { formatted(date: .omitted, time: .shortened) }
}
