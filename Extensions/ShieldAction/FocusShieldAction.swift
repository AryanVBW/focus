import FocusCore
import FocusScreenTime
import Foundation
import ManagedSettings

/// Handles taps on the shield buttons drawn by FocusShieldConfiguration.
final class FocusShieldAction: ShieldActionDelegate {
    override func handle(action: ShieldAction, for application: ApplicationToken, completionHandler: @escaping (ShieldActionResponse) -> Void) {
        let reason = ShieldReasonResolver().reason(application: application, category: nil, webDomain: nil)
        respond(to: action, reason: reason, completionHandler: completionHandler) { minutes in
            TemporaryUnlock.grant(application: application, minutes: minutes)
        }
    }

    override func handle(action: ShieldAction, for category: ActivityCategoryToken, completionHandler: @escaping (ShieldActionResponse) -> Void) {
        let reason = ShieldReasonResolver().reason(application: nil, category: category, webDomain: nil)
        respond(to: action, reason: reason, completionHandler: completionHandler) { minutes in
            TemporaryUnlock.grant(category: category, minutes: minutes)
        }
    }

    override func handle(action: ShieldAction, for webDomain: WebDomainToken, completionHandler: @escaping (ShieldActionResponse) -> Void) {
        let reason = ShieldReasonResolver().reason(application: nil, category: nil, webDomain: webDomain)
        respond(to: action, reason: reason, completionHandler: completionHandler) { minutes in
            TemporaryUnlock.grant(webDomain: webDomain, minutes: minutes)
        }
    }

    private func respond(
        to action: ShieldAction,
        reason: ShieldReason,
        completionHandler: (ShieldActionResponse) -> Void,
        unlock: (Int) -> Bool
    ) {
        let shared = SharedStore.shared
        let plan = ShieldPlan.make(reason: reason, settings: shared.settings, supportsSubmenu: Self.supportsSubmenu, supportsOpenApp: Self.supportsOpenApp)

        let chosen: ShieldPlan.Action
        if action == .primaryButtonPressed {
            chosen = .close
        } else if action == .secondaryButtonPressed {
            chosen = plan.action(secondary: nil)
        } else if let index = Self.submenuIndex(action) {
            chosen = plan.action(secondary: index)
        } else {
            chosen = .close
        }

        switch chosen {
        case .close:
            shared.record(.shieldClosed)
            completionHandler(.close)
        case .unlock(let minutes):
            // The token is removed from the shield stores, so `.none` returns the
            // user to the now unblocked app. If scheduling failed, keep it closed.
            completionHandler(unlock(minutes) ? .none : .close)
        case .openApp:
            if #available(iOS 26.5, *) {
                shared.pendingRoute = "\(FocusConstants.urlScheme)://home"
                completionHandler(.openParentalControlsApp)
            } else {
                completionHandler(.close)
            }
        }
    }

    private static func submenuIndex(_ action: ShieldAction) -> Int? {
        if #available(iOS 26.4, *) {
            switch action {
            case .firstSecondarySubmenuItemPressed: return 0
            case .secondSecondarySubmenuItemPressed: return 1
            case .thirdSecondarySubmenuItemPressed: return 2
            default: return nil
            }
        }
        return nil
    }

    private static var supportsSubmenu: Bool {
        if #available(iOS 26.4, *) { return true }
        return false
    }

    private static var supportsOpenApp: Bool {
        if #available(iOS 26.5, *) { return true }
        return false
    }
}
