import Foundation

/// The configuration handed to the JavaScript blockers (Safari extension and the
/// in-app Focus Browser). Keep the JSON shape in sync with `web/README.md`.
public struct WebBlockingConfig: Codable, Equatable, Sendable {
    public struct Sites: Codable, Equatable, Sendable {
        public var youtube: Bool
        public var instagram: Bool
        public var facebook: Bool
        public var tiktok: Bool
        public var snapchat: Bool

        public init(youtube: Bool, instagram: Bool, facebook: Bool, tiktok: Bool, snapchat: Bool) {
            self.youtube = youtube
            self.instagram = instagram
            self.facebook = facebook
            self.tiktok = tiktok
            self.snapchat = snapchat
        }
    }

    public var version: Int
    public var sites: Sites
    public var redirectShorts: Bool
    public var focusActive: Bool

    public init(version: Int = 1, sites: Sites, redirectShorts: Bool, focusActive: Bool) {
        self.version = version
        self.sites = sites
        self.redirectShorts = redirectShorts
        self.focusActive = focusActive
    }

    /// Resolves the user's settings into per-site switches.
    public static func make(settings: FocusSettings, focusActive: Bool) -> WebBlockingConfig {
        let web = settings.web
        let on = !web.onlyDuringFocus || focusActive
        return WebBlockingConfig(
            sites: Sites(
                youtube: on && web.youtubeShorts,
                instagram: on && web.instagramReels,
                facebook: on && web.facebookReels,
                tiktok: on && web.tiktok,
                snapchat: on && web.snapchatSpotlight
            ),
            redirectShorts: web.redirectShorts,
            focusActive: focusActive
        )
    }

    public var jsonObject: [String: Any] {
        [
            "version": version,
            "sites": [
                "youtube": sites.youtube,
                "instagram": sites.instagram,
                "facebook": sites.facebook,
                "tiktok": sites.tiktok,
                "snapchat": sites.snapchat,
            ],
            "redirectShorts": redirectShorts,
            "focusActive": focusActive,
        ]
    }

    public func jsonString() -> String {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        guard let data = try? encoder.encode(self), let string = String(data: data, encoding: .utf8) else { return "{}" }
        return string
    }
}

/// Website bundles that can be blocked during focus. The domain lists come from
/// the Android Block tab (BlockViewModel), where they were defined but never enforced.
public enum WebsiteCategory: String, Codable, CaseIterable, Sendable, Identifiable {
    case social, news, entertainment, shopping

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .social: "Social Media"
        case .news: "News"
        case .entertainment: "Entertainment"
        case .shopping: "Shopping"
        }
    }

    public var subtitle: String {
        switch self {
        case .social: "Facebook, Instagram, X, TikTok, Reddit…"
        case .news: "CNN, BBC, NYTimes, Guardian…"
        case .entertainment: "YouTube, Netflix, Twitch…"
        case .shopping: "Amazon, eBay, Etsy…"
        }
    }

    public var symbolName: String {
        switch self {
        case .social: "person.2.wave.2"
        case .news: "newspaper"
        case .entertainment: "tv"
        case .shopping: "bag"
        }
    }

    public var domains: [String] {
        switch self {
        case .social:
            ["facebook.com", "instagram.com", "twitter.com", "x.com", "tiktok.com", "snapchat.com", "linkedin.com", "reddit.com"]
        case .news:
            ["cnn.com", "bbc.com", "nytimes.com", "reuters.com", "theguardian.com", "washingtonpost.com"]
        case .entertainment:
            ["youtube.com", "netflix.com", "hulu.com", "twitch.tv", "spotify.com", "disneyplus.com"]
        case .shopping:
            ["amazon.com", "ebay.com", "walmart.com", "target.com", "bestbuy.com", "etsy.com"]
        }
    }
}

public enum DomainRules {
    /// Turns user input ("https://www.Example.com/page") into a bare domain
    /// ("example.com"), or nil when it is not a plausible domain.
    public static func normalize(_ input: String) -> String? {
        var text = input.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if let range = text.range(of: "://") { text = String(text[range.upperBound...]) }
        if let cut = text.firstIndex(where: { "/?#".contains($0) }) { text = String(text[..<cut]) }
        if let at = text.lastIndex(of: "@") { text = String(text[text.index(after: at)...]) }
        if let colon = text.firstIndex(of: ":") { text = String(text[..<colon]) }
        while text.hasSuffix(".") { text.removeLast() }
        if text.hasPrefix("www.") { text.removeFirst(4) }

        let labels = text.split(separator: ".", omittingEmptySubsequences: false)
        guard labels.count >= 2, text.count <= 253 else { return nil }
        for label in labels {
            guard !label.isEmpty, label.count <= 63,
                  label.first != "-", label.last != "-",
                  label.allSatisfy({ $0.isASCII && ($0.isLetter || $0.isNumber || $0 == "-") }) else { return nil }
        }
        guard let tld = labels.last, tld.count >= 2, !tld.allSatisfy(\.isNumber) else { return nil }
        return text
    }

    /// Custom domains plus category domains, de-duplicated and capped at the
    /// number of domains Screen Time accepts.
    public static func focusDomains(for settings: FocusSettings) -> [String] {
        var seen = Set<String>()
        var result: [String] = []
        let custom = settings.blockedWebsites.compactMap(normalize)
        let categories = WebsiteCategory.allCases
            .filter { settings.blockedWebsiteCategories.contains($0) }
            .flatMap(\.domains)
        for domain in custom + categories where seen.insert(domain).inserted {
            result.append(domain)
        }
        return Array(result.prefix(FocusConstants.maximumFilteredDomains))
    }
}
