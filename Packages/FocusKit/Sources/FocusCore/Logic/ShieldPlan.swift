import Foundation

/// What a shield shows and what its buttons do. Computed the same way by the
/// shield configuration extension (to draw it) and the shield action extension
/// (to handle taps), so the two always agree.
public struct ShieldPlan: Equatable, Sendable {
    public enum Action: Equatable, Sendable {
        case close
        case unlock(minutes: Int)
        case openApp
    }

    public var reason: ShieldReason
    public var primaryLabel: String
    public var secondaryLabel: String?
    /// Items of the secondary button's menu (iOS 26.4+). Nil shows a plain button.
    public var submenuItems: [String]?
    public var secondaryAction: Action?
    public var submenuActions: [Action]

    /// - Parameters:
    ///   - supportsSubmenu: iOS 26.4+ (`secondaryButtonSubmenuItems`).
    ///   - supportsOpenApp: iOS 26.5+ (`ShieldActionResponse.openParentalControlsApp`).
    public static func make(reason: ShieldReason, settings: FocusSettings, supportsSubmenu: Bool, supportsOpenApp: Bool) -> ShieldPlan {
        let minutes = max(1, settings.temporaryUnlockMinutes)
        let unlock: Action? = reason.allowsTemporaryUnlock(settings: settings) ? .unlock(minutes: minutes) : nil
        let unlockTitle = "Unlock for \(minutes) min"
        var plan = ShieldPlan(reason: reason, primaryLabel: "Close", secondaryLabel: nil, submenuItems: nil, secondaryAction: nil, submenuActions: [])

        switch (unlock, supportsSubmenu, supportsOpenApp) {
        case (let unlock?, true, true):
            // The extra tap of a menu is useful friction before unlocking.
            plan.secondaryLabel = "I need it"
            plan.submenuItems = [unlockTitle, "Open Focus"]
            plan.submenuActions = [unlock, .openApp]
        case (let unlock?, true, false):
            plan.secondaryLabel = "I need it"
            plan.submenuItems = [unlockTitle]
            plan.submenuActions = [unlock]
        case (let unlock?, false, _):
            plan.secondaryLabel = unlockTitle
            plan.secondaryAction = unlock
        case (nil, _, true):
            plan.secondaryLabel = "Open Focus"
            plan.secondaryAction = .openApp
        case (nil, _, false):
            break
        }
        return plan
    }

    /// The action for a tap on the secondary button or one of its menu items
    /// (`submenuIndex` 0...2), or `.close` when nothing matches.
    public func action(secondary submenuIndex: Int?) -> Action {
        if let submenuIndex {
            return submenuActions.indices.contains(submenuIndex) ? submenuActions[submenuIndex] : .close
        }
        return secondaryAction ?? .close
    }
}
