import FamilyControls
import FocusCore
import FocusDesign
import SwiftUI

/// The Android onboarding (four pages over the animated "colour bends"
/// background), followed by the permission steps iOS needs.
struct OnboardingView: View {
    @Environment(AppModel.self) private var model
    @State private var page = 0
    @State private var pickApps = false

    private let pages: [(title: String, subtitle: String, text: String, symbol: String)] = [
        ("Welcome to Focus", "Regain control of your digital life",
         "Focus helps you break free from digital distractions and build healthier technology habits.", "scope"),
        ("Two Powerful Modes", "Monitor & Focus for digital wellness",
         "Limits and schedules run quietly in the background. Focus Mode blocks your distracting apps until you turn it off.", "circle.lefthalf.filled"),
        ("Smart Content Blocking", "Block what matters, when it matters",
         "Removes Shorts and Reels on the web, blocks the apps while you focus, and adds a pause before you open them.", "rectangle.stack.badge.minus"),
        ("Privacy First", "Your data stays on your device",
         "Everything happens on your iPhone. Screen Time keeps your app usage private, even from Focus.", "lock.shield"),
    ]

    private var pageCount: Int { pages.count + (model.screenTimeAvailable ? 2 : 1) }

    var body: some View {
        @Bindable var model = model
        ZStack {
            // The pastel gradient is bright in places; a light scrim keeps white text readable.
            ColorBendsBackground()
                .overlay(Color.black.opacity(0.22).ignoresSafeArea())
            VStack(spacing: 24) {
                ProgressView(value: Double(page + 1), total: Double(pageCount))
                    .tint(.white)
                    .padding(.horizontal, 24)
                    .padding(.top, 12)

                TabView(selection: $page) {
                    ForEach(pages.indices, id: \.self) { index in
                        InfoPage(title: pages[index].title, subtitle: pages[index].subtitle, text: pages[index].text, symbol: pages[index].symbol)
                            .tag(index)
                    }
                    PermissionsPage().tag(pages.count)
                    if model.screenTimeAvailable {
                        AppsPage(pickApps: $pickApps).tag(pages.count + 1)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .always))

                buttons
                    .padding(.horizontal, 24)
                    .padding(.bottom, 16)
            }
        }
        .foregroundStyle(.white)
        .familyActivityPicker(
            headerText: "Choose the apps that pull you in",
            footerText: "Tip: YouTube, Instagram, TikTok, Snapchat.",
            isPresented: $pickApps,
            selection: $model.focusSelection
        )
    }

    private var buttons: some View {
        HStack(spacing: 12) {
            if page < pageCount - 1 {
                Button("Skip") { withAnimation { page = pages.count } }
                    .buttonStyle(.glass)
                    .controlSize(.large)
                    .opacity(page < pages.count ? 1 : 0)
                    .disabled(page >= pages.count)
                Button {
                    withAnimation { page += 1 }
                } label: {
                    Text("Next").frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                .controlSize(.large)
            } else {
                Button {
                    model.completeOnboarding()
                } label: {
                    Label("Get Started", systemImage: "arrow.right").frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                .controlSize(.large)
            }
        }
        .tint(Palette.primary)
    }
}

private struct InfoPage: View {
    let title: String
    let subtitle: String
    let text: String
    let symbol: String
    @State private var appeared = false

    var body: some View {
        VStack(spacing: 18) {
            Spacer()
            Image(systemName: symbol)
                .font(.system(size: 96, weight: .light))
                .symbolRenderingMode(.hierarchical)
                .frame(width: 200, height: 200)
                .glassEffect(.regular, in: Circle())
                .offset(y: appeared ? 0 : 40)
                .opacity(appeared ? 1 : 0)
            Text(title)
                .font(.largeTitle.bold())
                .multilineTextAlignment(.center)
            Text(subtitle)
                .font(.title3.weight(.medium))
                .opacity(0.95)
                .multilineTextAlignment(.center)
            Text(text)
                .font(.body)
                .opacity(0.9)
                .multilineTextAlignment(.center)
            Spacer()
            Spacer()
        }
        .padding(.horizontal, 28)
        .onAppear { withAnimation(.smooth(duration: 0.6)) { appeared = true } }
    }
}

private struct PermissionsPage: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(spacing: 18) {
            Spacer()
            Text(model.screenTimeAvailable ? "Two permissions" : "One permission")
                .font(.largeTitle.bold())
            Text(model.screenTimeAvailable
                 ? "Screen Time lets Focus block apps. Your usage stays private: iOS shows Focus only anonymous tokens, never app names or history."
                 : "Notifications tell you when a session ends. This free version removes Shorts and Reels on the web; blocking apps needs the full version.")
                .multilineTextAlignment(.center)
                .opacity(0.85)
            VStack(spacing: 12) {
                if model.screenTimeAvailable {
                    permission("Screen Time access", "hourglass", granted: model.isAuthorized) {
                        Task { await model.requestScreenTimeAccess() }
                    }
                }
                permission("Notifications", "bell.badge", granted: model.notificationsAllowed == true) {
                    Task { await model.requestNotifications() }
                }
            }
            .padding(.top, 8)
            Spacer()
            Spacer()
        }
        .padding(.horizontal, 28)
    }

    private func permission(_ title: String, _ symbol: String, granted: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Label(title, systemImage: symbol).font(.headline)
                Spacer()
                Image(systemName: granted ? "checkmark.circle.fill" : "chevron.right")
            }
            .padding(16)
            .frame(maxWidth: .infinity)
            .glassEffect(.regular.interactive(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        }
        .buttonStyle(.plain)
        .disabled(granted)
    }
}

private struct AppsPage: View {
    @Environment(AppModel.self) private var model
    @Binding var pickApps: Bool

    var body: some View {
        VStack(spacing: 18) {
            Spacer()
            Text("What do you scroll?")
                .font(.largeTitle.bold())
                .multilineTextAlignment(.center)
            Text("Pick the apps Focus Mode should block. You can change this any time in Block.")
                .multilineTextAlignment(.center)
                .opacity(0.85)
            Button {
                pickApps = true
            } label: {
                HStack {
                    Label(model.focusSelection.summary ?? "Choose apps", systemImage: "app.badge").font(.headline)
                    Spacer()
                    Image(systemName: model.focusSelection.isEmpty ? "chevron.right" : "checkmark.circle.fill")
                }
                .padding(16)
                .glassEffect(.regular.interactive(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            }
            .buttonStyle(.plain)
            .disabled(!model.isAuthorized)
            if !model.isAuthorized {
                Text("Allow Screen Time access on the previous page first.")
                    .font(.footnote)
                    .opacity(0.8)
            }
            Spacer()
            Spacer()
        }
        .padding(.horizontal, 28)
    }
}
