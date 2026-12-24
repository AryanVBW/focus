import ActivityKit
import Foundation

/// The Live Activity shown on the Lock Screen and in the Dynamic Island while a
/// focus session runs. Compiled into the app (which starts and ends it) and the
/// widget extension (which draws it).
struct FocusActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        /// Nil for Focus Mode, which has no end.
        var endsAt: Date?
        /// Strict sessions cannot be ended early, so the End button is hidden.
        var isStrict: Bool
    }

    var startedAt: Date
    var intention: String?
}
