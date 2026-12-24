import AppIntents
import Foundation

// These intents are compiled into the app and the widget extension. Live
// Activity buttons and Control Center controls construct them in the widget
// extension, but as `LiveActivityIntent`s the system always performs them in the
// app's process, where `FocusIntentBridge` does the work. The widget target has
// a stub bridge that is never called.

/// Starts a timer session. Used by Shortcuts, Siri, the Control Center control
/// and widgets.
struct StartFocusSessionIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "Start Focus Session"
    static var description: IntentDescription {
        IntentDescription("Blocks your distracting apps for a set time. Leave Minutes empty to use your default length.")
    }

    @Parameter(title: "Minutes", inclusiveRange: (15, 240))
    var minutes: Int?

    init() {}

    init(minutes: Int?) {
        self.minutes = minutes
    }

    static var parameterSummary: some ParameterSummary {
        Summary("Start a focus session of \(\.$minutes) minutes")
    }

    func perform() async throws -> some IntentResult & ProvidesDialog {
        let started = try await FocusIntentBridge.startSession(minutes: minutes)
        return .result(dialog: "Focus session started for \(started) minutes.")
    }
}

/// Ends the running session or turns Focus Mode off. Strict sessions refuse.
struct StopFocusSessionIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "End Focus Session"
    static var description: IntentDescription {
        IntentDescription("Ends the running focus session or turns Focus Mode off. Strict sessions can't be ended early.")
    }

    init() {}

    func perform() async throws -> some IntentResult & ProvidesDialog {
        let message = try await FocusIntentBridge.stopSession()
        return .result(dialog: "\(message)")
    }
}
