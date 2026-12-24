import Foundation

/// The short-video apps Focus knows by name.
///
/// On iOS, Screen Time hands out opaque tokens instead of app identities, so the
/// app cannot tell which picked token is Instagram. This enum is used where we do
/// know the app: Mindful Pause automations (the user picks the app in Shortcuts),
/// the web blockers (matched by domain) and the in-app Focus Browser.
public enum DistractingApp: String, Codable, CaseIterable, Sendable, Identifiable {
    case youtube
    case instagram
    case tiktok
    case facebook
    case snapchat
    case x
    case reddit

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .youtube: "YouTube"
        case .instagram: "Instagram"
        case .tiktok: "TikTok"
        case .facebook: "Facebook"
        case .snapchat: "Snapchat"
        case .x: "X"
        case .reddit: "Reddit"
        }
    }

    /// The endless short-video feed of the app, as people call it.
    public var shortFormName: String {
        switch self {
        case .youtube: "Shorts"
        case .instagram: "Reels"
        case .tiktok: "For You feed"
        case .facebook: "Reels"
        case .snapchat: "Spotlight"
        case .x: "For You feed"
        case .reddit: "Popular feed"
        }
    }

    public var symbolName: String {
        switch self {
        case .youtube: "play.rectangle.fill"
        case .instagram: "camera.fill"
        case .tiktok: "music.note"
        case .facebook: "person.2.fill"
        case .snapchat: "bolt.fill"
        case .x: "xmark"
        case .reddit: "bubble.left.and.bubble.right.fill"
        }
    }

    /// Brand-adjacent tint used for small badges.
    public var tintHex: UInt32 {
        switch self {
        case .youtube: 0xFF0033
        case .instagram: 0xE1306C
        case .tiktok: 0x25F4EE
        case .facebook: 0x1877F2
        case .snapchat: 0xFFC800
        case .x: 0x6B7280
        case .reddit: 0xFF4500
        }
    }

    /// URL that opens the native app. Opening fails when the app is not installed;
    /// callers then fall back to `webURL`, which iOS routes to the app through
    /// universal links when it is installed.
    public var appURL: URL? {
        switch self {
        case .youtube: URL(string: "youtube://")
        case .instagram: URL(string: "instagram://")
        case .tiktok: URL(string: "snssdk1233://")
        case .facebook: URL(string: "fb://")
        case .snapchat: URL(string: "snapchat://")
        case .x: URL(string: "twitter://")
        case .reddit: URL(string: "reddit://")
        }
    }

    public var webURL: URL {
        switch self {
        case .youtube: URL(string: "https://m.youtube.com/")!
        case .instagram: URL(string: "https://www.instagram.com/")!
        case .tiktok: URL(string: "https://www.tiktok.com/")!
        case .facebook: URL(string: "https://m.facebook.com/")!
        case .snapchat: URL(string: "https://www.snapchat.com/")!
        case .x: URL(string: "https://x.com/")!
        case .reddit: URL(string: "https://www.reddit.com/")!
        }
    }

    /// Apps whose short-video surfaces the web blockers clean up.
    public static let webCleanable: [DistractingApp] = [.youtube, .instagram, .facebook, .tiktok, .snapchat]

    /// Apps offered in the in-app Focus Browser.
    public static let browsable: [DistractingApp] = [.youtube, .instagram, .facebook, .reddit]
}
