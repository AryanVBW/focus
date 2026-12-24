import AppIntents
import FocusCore
import Foundation

/// The apps a Mindful Pause automation can be set up for.
enum DistractingAppOption: String, AppEnum {
    case youtube, instagram, tiktok, facebook, snapchat, x, reddit

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "App"

    // Must be a literal: the App Intents metadata processor reads it at build time.
    static let caseDisplayRepresentations: [DistractingAppOption: DisplayRepresentation] = [
        .youtube: DisplayRepresentation(title: "YouTube", image: .init(systemName: "play.rectangle.fill")),
        .instagram: DisplayRepresentation(title: "Instagram", image: .init(systemName: "camera.fill")),
        .tiktok: DisplayRepresentation(title: "TikTok", image: .init(systemName: "music.note")),
        .facebook: DisplayRepresentation(title: "Facebook", image: .init(systemName: "person.2.fill")),
        .snapchat: DisplayRepresentation(title: "Snapchat", image: .init(systemName: "bolt.fill")),
        .x: DisplayRepresentation(title: "X", image: .init(systemName: "xmark")),
        .reddit: DisplayRepresentation(title: "Reddit", image: .init(systemName: "bubble.left.and.bubble.right.fill")),
    ]

    var app: DistractingApp { DistractingApp(rawValue: rawValue) ?? .instagram }
}

/// Runs from a Shortcuts "When <app> is opened" automation (iOS cannot detect
/// app launches any other way). It stays in the background when the user
/// already chose to open the app recently; otherwise it brings Focus forward for
/// a breathing pause. This is the iOS take on Android's FocusDisruptActivity.
struct MindfulPauseIntent: AppIntent {
    static let title: LocalizedStringResource = "Mindful Pause"
    static var description: IntentDescription {
        IntentDescription("Shows a short breathing pause before a distracting app opens. Add it to a “When app is opened” automation in Shortcuts.")
    }

    // iOS 26: start in the background and only come forward when needed. This is
    // what prevents the automation from looping when the app is opened afterwards.
    static let supportedModes: IntentModes = [.background, .foreground(.dynamic)]

    @Parameter(title: "App")
    var app: DistractingAppOption

    init() {}

    init(app: DistractingAppOption) {
        self.app = app
    }

    static var parameterSummary: some ParameterSummary {
        Summary("Pause before opening \(\.$app)")
    }

    func perform() async throws -> some IntentResult {
        let target = app.app
        if case .allow = InterceptPolicy.decision(for: target, passes: SharedStore.shared.launchPasses, now: Date()) {
            return .result()
        }
        guard systemContext.currentMode.canContinueInForeground else { return .result() }
        try await continueInForeground(alwaysConfirm: false)
        await MainActor.run { AppModel.shared.presentIntervention(for: target) }
        return .result()
    }
}

/// Lets an iOS Focus (Work, Study, Sleep...) switch Focus Mode on and off.
/// Settings → Focus → <Focus> → Focus Filters → Focus.
struct FocusModeFilter: SetFocusFilterIntent {
    static let title: LocalizedStringResource = "Block distracting apps"
    static var description: IntentDescription? {
        IntentDescription("Turns on Focus Mode while this Focus is on.")
    }

    // When the iOS Focus turns off, the system runs the filter with its default
    // values, so the default must mean "off".
    @Parameter(title: "Turn on Focus Mode", default: false)
    var enableFocusMode: Bool

    init() {}

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: enableFocusMode ? "Focus Mode on" : "Focus Mode off")
    }

    func perform() async throws -> some IntentResult {
        let enabled = enableFocusMode
        await MainActor.run { AppModel.shared.applyFocusFilter(enabled: enabled) }
        return .result()
    }
}

struct FocusShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: StartFocusSessionIntent(),
            phrases: ["Start a focus session in \(.applicationName)", "Start focusing with \(.applicationName)"],
            shortTitle: "Start Focus",
            systemImageName: "timer"
        )
        AppShortcut(
            intent: StopFocusSessionIntent(),
            phrases: ["End my focus session in \(.applicationName)"],
            shortTitle: "End Focus",
            systemImageName: "stop.circle"
        )
        AppShortcut(
            intent: MindfulPauseIntent(),
            phrases: ["Take a mindful pause with \(.applicationName)"],
            shortTitle: "Mindful Pause",
            systemImageName: "wind"
        )
    }
}

/// App-side implementation of the shared session intents.
enum FocusIntentBridge {
    @MainActor
    static func startSession(minutes: Int?) async throws -> Int {
        let model = AppModel.shared
        let length = min(max(minutes ?? model.settings.sessionMinutes, FocusConstants.minimumSessionMinutes), FocusConstants.maximumSessionMinutes)
        if model.isFocusActive {
            throw FocusIntentError.alreadyRunning
        }
        model.startTimer(minutes: length)
        return length
    }

    @MainActor
    static func stopSession() async throws -> String {
        let model = AppModel.shared
        guard let session = model.activeSession, session.isRunning(at: Date()) else {
            return "No focus session is running."
        }
        guard model.endSession() else {
            throw FocusIntentError.strict(session.plannedEnd ?? Date())
        }
        return session.kind == .timer ? "Focus session ended." : "Focus Mode is off."
    }
}

enum FocusIntentError: Error, CustomLocalizedStringResourceConvertible {
    case alreadyRunning
    case strict(Date)

    var localizedStringResource: LocalizedStringResource {
        switch self {
        case .alreadyRunning:
            "A focus session is already running."
        case .strict(let end):
            "This is a strict session. It ends at \(end.formatted(date: .omitted, time: .shortened))."
        }
    }
}
