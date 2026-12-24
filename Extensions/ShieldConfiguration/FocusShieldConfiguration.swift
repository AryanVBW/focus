import FocusCore
import FocusScreenTime
import ManagedSettings
import ManagedSettingsUI
import UIKit

/// Draws the screen iOS shows over a blocked app or website. This replaces
/// Android's FocusDisruptActivity. Text and buttons come from `ShieldPlan`, which
/// the shield action extension uses too, so a tap always matches its label.
final class FocusShieldConfiguration: ShieldConfigurationDataSource {
    override func configuration(shielding application: Application) -> ShieldConfiguration {
        make(name: application.localizedDisplayName, application: application.token, category: nil, webDomain: nil)
    }

    override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        make(name: application.localizedDisplayName, application: application.token, category: category.token, webDomain: nil)
    }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        make(name: webDomain.domain, application: nil, category: nil, webDomain: webDomain.token)
    }

    override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
        make(name: webDomain.domain, application: nil, category: category.token, webDomain: webDomain.token)
    }

    private func make(name: String?, application: ApplicationToken?, category: ActivityCategoryToken?, webDomain: WebDomainToken?) -> ShieldConfiguration {
        let shared = SharedStore.shared
        let now = Date()
        let settings = shared.settings
        let reason = ShieldReasonResolver(shared: shared).reason(application: application, category: category, webDomain: webDomain, now: now)
        let plan = ShieldPlan.make(reason: reason, settings: settings, supportsSubmenu: ShieldSupport.submenus, supportsOpenApp: ShieldSupport.openApp)

        // iOS asks for the configuration several times per display; count it once.
        if shared.shouldRecordShield(key: name ?? "unknown", now: now) {
            shared.record(.shieldShown, detail: name, at: now)
        }

        var subtitle = reason.subtitle(appName: name, now: now)
        if settings.motivationalQuotes {
            subtitle += "\n\n“\(FocusMessages.quote(for: now))”"
        }

        let background = UIColor(red: 0x1E / 255, green: 0x1B / 255, blue: 0x4B / 255, alpha: 1)
        let title = ShieldConfiguration.Label(text: reason.title, color: .white)
        let body = ShieldConfiguration.Label(text: subtitle, color: UIColor.white.withAlphaComponent(0.85))
        let primary = ShieldConfiguration.Label(text: plan.primaryLabel, color: UIColor(red: 0x43 / 255, green: 0x38 / 255, blue: 0xCA / 255, alpha: 1))
        let secondary = plan.secondaryLabel.map { ShieldConfiguration.Label(text: $0, color: .white) }
        let icon = UIImage(named: "ShieldIcon")

        if #available(iOS 26.4, *), let items = plan.submenuItems {
            return ShieldConfiguration(
                backgroundBlurStyle: .systemUltraThinMaterialDark,
                backgroundColor: background,
                icon: icon,
                title: title,
                subtitle: body,
                primaryButtonLabel: primary,
                primaryButtonBackgroundColor: .white,
                secondaryButtonLabel: secondary,
                secondaryButtonSubmenuItems: items
            )
        }
        return ShieldConfiguration(
            backgroundBlurStyle: .systemUltraThinMaterialDark,
            backgroundColor: background,
            icon: icon,
            title: title,
            subtitle: body,
            primaryButtonLabel: primary,
            primaryButtonBackgroundColor: .white,
            secondaryButtonLabel: secondary
        )
    }
}

enum ShieldSupport {
    static var submenus: Bool {
        if #available(iOS 26.4, *) { return true }
        return false
    }

    static var openApp: Bool {
        if #available(iOS 26.5, *) { return true }
        return false
    }
}
