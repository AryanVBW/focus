import FocusCore
import FocusDesign
import SwiftUI

/// The pause shown when a Shortcuts automation reports that a distracting app
/// was opened. Android interrupted Reels with FocusDisruptActivity; iOS only
/// lets us step in when the app opens, so the pause asks for an intention.
struct MindfulPauseView: View {
    let request: InterventionRequest

    @Environment(AppModel.self) private var model
    @Environment(\.openURL) private var openURL
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phase: Phase = .breathing
    @State private var secondsLeft = 0
    @State private var inhale = false

    private enum Phase {
        case breathing, choosing, skipped
    }

    private var app: DistractingApp { request.app }

    var body: some View {
        ZStack {
            ColorBendsBackground()
                .overlay(Color.black.opacity(0.35))
            switch phase {
            case .breathing: breathing
            case .choosing: choosing
            case .skipped: skipped
            }
        }
        .foregroundStyle(.white)
        .task { await breathe() }
        .interactiveDismissDisabled()
    }

    // MARK: Breathing

    private var breathing: some View {
        VStack(spacing: 32) {
            Spacer()
            Text("Opening \(app.displayName)")
                .font(.headline)
                .opacity(0.85)
            ZStack {
                Circle()
                    .fill(.white.opacity(0.18))
                    .frame(width: 240, height: 240)
                    .scaleEffect(inhale ? 1 : 0.55)
                Circle()
                    .fill(.white.opacity(0.35))
                    .frame(width: 150, height: 150)
                    .scaleEffect(inhale ? 1 : 0.7)
                Text("\(secondsLeft)")
                    .font(.system(size: 56, weight: .bold, design: .rounded))
                    .contentTransition(.numericText(countsDown: true))
            }
            Text(inhale ? "Breathe in…" : "Breathe out…")
                .font(.title2.weight(.semibold))
                .contentTransition(.opacity)
                // A short crossfade, not the 4 s breathing animation, so the words don't overlap.
                .animation(.easeInOut(duration: 0.3), value: inhale)
            Spacer()
            Button("Close \(app.displayName)") { skip() }
                .buttonStyle(.glass)
                .controlSize(.large)
                .padding(.bottom, 24)
        }
        .padding(.horizontal, 24)
    }

    private func breathe() async {
        secondsLeft = max(3, model.settings.pauseSeconds)
        withAnimation(reduceMotion ? nil : .easeInOut(duration: 4)) { inhale = true }
        var elapsed = 0
        while secondsLeft > 0 {
            try? await Task.sleep(for: .seconds(1))
            guard !Task.isCancelled else { return }
            elapsed += 1
            withAnimation { secondsLeft -= 1 }
            if elapsed % 4 == 0 {
                withAnimation(reduceMotion ? nil : .easeInOut(duration: 4)) { inhale.toggle() }
            }
        }
        withAnimation(.smooth) { phase = .choosing }
    }

    // MARK: Choosing

    private var choosing: some View {
        ScrollView {
            VStack(spacing: 18) {
                Text("Why are you opening \(app.displayName)?")
                    .font(.title.bold())
                    .multilineTextAlignment(.center)
                    .padding(.top, 48)

                if model.isFocusActive {
                    Label("Focus Mode is on. \(app.displayName) may be blocked.", systemImage: "shield.fill")
                        .font(.subheadline)
                        .padding(12)
                        .glassEffect(.regular, in: Capsule())
                }

                VStack(spacing: 10) {
                    ForEach(InterceptPolicy.Intention.allCases) { intention in
                        Button { choose(intention) } label: {
                            HStack {
                                Label(intention.title, systemImage: intention.symbolName)
                                Spacer()
                                if let minutes = intention.minutes(default: model.settings.passMinutes) {
                                    Text("\(minutes) min").opacity(0.75)
                                }
                            }
                            .font(.headline)
                            .padding(16)
                            .frame(maxWidth: .infinity)
                            .glassEffect(.regular.interactive(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }

                if DistractingApp.browsable.contains(app) {
                    Button {
                        model.resolveIntervention(request, allowMinutes: nil)
                        model.intervention = nil
                        model.browser = BrowserRequest(site: app)
                    } label: {
                        Label("Use \(app.displayName) without \(app.shortFormName)", systemImage: "safari")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.glass)
                    .controlSize(.large)
                }

                Button { skip() } label: {
                    Text("I'll skip \(app.displayName)")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                .controlSize(.large)
                .tint(Palette.success)

                Text(FocusMessages.quote(for: Date()))
                    .font(.footnote)
                    .opacity(0.75)
                    .multilineTextAlignment(.center)
                    .padding(.top, 8)
            }
            .padding(24)
        }
    }

    private func choose(_ intention: InterceptPolicy.Intention) {
        guard let minutes = intention.minutes(default: model.settings.passMinutes) else {
            // "Just habit" is the honest answer; treat it as a reason to skip.
            skip()
            return
        }
        model.resolveIntervention(request, allowMinutes: minutes)
        model.intervention = nil
        if let url = app.appURL {
            openURL(url) { accepted in
                if !accepted { openURL(app.webURL) }
            }
        } else {
            openURL(app.webURL)
        }
    }

    // MARK: Skipped

    private func skip() {
        model.resolveIntervention(request, allowMinutes: nil)
        withAnimation(.smooth) { phase = .skipped }
    }

    private var skipped: some View {
        VStack(spacing: 20) {
            Spacer()
            Image(systemName: "hand.thumbsup.fill")
                .font(.system(size: 72))
                .symbolEffect(.bounce, value: phase)
            Text("Nice choice")
                .font(.largeTitle.bold())
            let count = model.resistedToday(app)
            Text(count == 1 ? "You skipped \(app.displayName) once today." : "You skipped \(app.displayName) \(count) times today.")
                .font(.title3)
                .opacity(0.9)
            Text("You can leave Focus now, or start a session while you're here.")
                .multilineTextAlignment(.center)
                .opacity(0.8)
            Spacer()
            VStack(spacing: 12) {
                Button {
                    model.intervention = nil
                    model.selectedTab = .timer
                    if !model.isFocusActive { model.startTimer(minutes: model.settings.sessionMinutes) }
                } label: {
                    Text("Start a \(model.settings.sessionMinutes)-min session").frame(maxWidth: .infinity)
                }
                .buttonStyle(.glassProminent)
                .controlSize(.large)
                Button {
                    model.intervention = nil
                } label: {
                    Text("Done").frame(maxWidth: .infinity)
                }
                .buttonStyle(.glass)
                .controlSize(.large)
            }
            .padding(.bottom, 24)
        }
        .padding(.horizontal, 24)
    }
}
