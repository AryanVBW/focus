import SwiftUI

/// Brand colours carried over from the Android app (res/values/colors.xml and
/// values-night/colors.xml). Each colour adapts to light and dark mode.
public enum Palette {
    /// Indigo. Android `primary` #6366F1 / dark #818CF8.
    public static let primary = Color(light: 0x6366F1, dark: 0x818CF8)
    /// Violet used while Focus Mode is active. Android `focus_mode` #8B5CF6 / #A78BFA.
    public static let focus = Color(light: 0x8B5CF6, dark: 0xA78BFA)
    /// Cyan accent. Android `secondary` #06B6D4 / #22D3EE.
    public static let secondary = Color(light: 0x06B6D4, dark: 0x22D3EE)
    public static let success = Color(light: 0x10B981, dark: 0x34D399)
    public static let warning = Color(light: 0xF59E0B, dark: 0xFBBF24)
    public static let danger = Color(light: 0xEF4444, dark: 0xF87171)
    /// The red of the bullseye logo (#E94057).
    public static let logo = Color(hex: 0xE94057)

    public static let background = Color(light: 0xF8FAFC, dark: 0x0F172A)
    public static let surface = Color(light: 0xFFFFFF, dark: 0x1E293B)
    public static let surfaceVariant = Color(light: 0xF1F5F9, dark: 0x334155)
    public static let textSecondary = Color(light: 0x64748B, dark: 0xCBD5E1)

    /// Card colour on grouped backgrounds (white in light mode).
    public static var card: Color {
        #if canImport(UIKit)
        Color(uiColor: .secondarySystemGroupedBackground)
        #else
        surface
        #endif
    }

    /// The splash gradient (#667EEA → #764BA2 → #F093FB).
    public static let splashGradient = LinearGradient(
        colors: [Color(hex: 0x667EEA), Color(hex: 0x764BA2), Color(hex: 0xF093FB)],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    /// Primary → accent, used on the main buttons (Android `button_primary_gradient`).
    public static let brandGradient = LinearGradient(
        colors: [Color(hex: 0x6366F1), Color(hex: 0x8B5CF6)],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    /// Colour sets of Android's animated `ColorBendsBackgroundView`.
    public static let bendSets: [[Color]] = [
        [Color(hex: 0x667EEA), Color(hex: 0x764BA2), Color(hex: 0xF093FB)],
        [Color(hex: 0x4FACFE), Color(hex: 0x00F2FE), Color(hex: 0x43E97B)],
        [Color(hex: 0xFA709A), Color(hex: 0xFEE140), Color(hex: 0xFA8BFF)],
        [Color(hex: 0xA8EDEA), Color(hex: 0xFED6E3), Color(hex: 0xD299C2)],
    ]
}

extension Color {
    public init(hex: UInt32, opacity: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: opacity
        )
    }

    /// A colour that switches between two hex values with the colour scheme.
    public init(light: UInt32, dark: UInt32) {
        #if canImport(UIKit)
        self.init(uiColor: UIColor { traits in
            UIColor(Color(hex: traits.userInterfaceStyle == .dark ? dark : light))
        })
        #elseif canImport(AppKit)
        self.init(nsColor: NSColor(name: nil) { appearance in
            let isDark = appearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua
            return NSColor(Color(hex: isDark ? dark : light))
        })
        #else
        self.init(hex: light)
        #endif
    }
}
