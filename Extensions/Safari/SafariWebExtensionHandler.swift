import FocusCore
import Foundation
import SafariServices

/// The native side of the Safari extension. background.js sends it messages; it
/// answers from the settings the Focus app keeps in the App Group and records
/// blocked Shorts and Reels so they show up in the app's statistics.
///
/// Messages (see Extensions/Safari/Tests/README.md):
///   {type: "getConfig"}              -> {ok, config}
///   {type: "blocked", site, kind}    -> {ok}
///   {type: "getStats"}               -> {ok, blockedToday, webBlockedToday, focusActive, sessionEndsAt}
final class SafariWebExtensionHandler: NSObject, NSExtensionRequestHandling {
    private static let sites: Set<String> = Set(DistractingApp.webCleanable.map(\.rawValue))
    private static let kinds: Set<String> = ["shorts", "reels", "spotlight", "feed"]

    func beginRequest(with context: NSExtensionContext) {
        let item = context.inputItems.first as? NSExtensionItem
        let message = item?.userInfo?[SFExtensionMessageKey] as? [String: Any] ?? [:]
        let response = NSExtensionItem()
        response.userInfo = [SFExtensionMessageKey: Self.handle(message)]
        context.completeRequest(returningItems: [response], completionHandler: nil)
    }

    static func handle(_ message: [String: Any], store: SharedStore = .shared, now: Date = Date()) -> [String: Any] {
        switch message["type"] as? String {
        case "getConfig":
            let config = WebBlockingConfig.make(settings: store.settings, focusActive: store.isFocusActive(at: now))
            return ["ok": true, "config": config.jsonObject]

        case "blocked":
            guard let site = message["site"] as? String, sites.contains(site),
                  let kind = message["kind"] as? String, kinds.contains(kind) else {
                return ["ok": false, "error": "unknown site or kind"]
            }
            store.record(.webBlocked, detail: site, at: now)
            return ["ok": true]

        case "getStats":
            let events = store.events()
            let start = Calendar.current.startOfDay(for: now)
            let today = events.filter { $0.date >= start }
            let session = store.activeSession.flatMap { $0.isRunning(at: now) ? $0 : nil }
            var stats: [String: Any] = [
                "ok": true,
                "blockedToday": today.filter(\.isBlockedAttempt).count,
                "webBlockedToday": today.filter { $0.kind == .webBlocked }.count,
                "focusActive": store.isFocusActive(at: now),
            ]
            stats["sessionEndsAt"] = session?.plannedEnd.map { $0.timeIntervalSince1970 * 1000 } ?? NSNull()
            return stats

        default:
            return ["ok": false, "error": "unknown message"]
        }
    }
}
