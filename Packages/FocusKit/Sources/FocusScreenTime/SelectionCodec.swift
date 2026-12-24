#if os(iOS)
import FamilyControls
import FocusCore
import Foundation
import ManagedSettings

/// Encodes Screen Time selections and tokens for the App Group. Tokens are opaque
/// but Codable; they cannot be turned back into app names outside the shield
/// configuration extension.
public enum SelectionCodec {
    public static func encode(_ selection: FamilyActivitySelection) -> Data? {
        try? JSONEncoder().encode(selection)
    }

    public static func decode(_ data: Data?) -> FamilyActivitySelection? {
        guard let data, !data.isEmpty else { return nil }
        return try? JSONDecoder().decode(FamilyActivitySelection.self, from: data)
    }

    public static func itemCount(_ selection: FamilyActivitySelection) -> Int {
        selection.applicationTokens.count + selection.categoryTokens.count + selection.webDomainTokens.count
    }

    public static func encode<T>(token: Token<T>) -> Data? {
        try? JSONEncoder().encode(token)
    }

    public static func decodeToken<T>(_ data: Data, as type: Token<T>.Type = Token<T>.self) -> Token<T>? {
        try? JSONDecoder().decode(Token<T>.self, from: data)
    }
}

extension FamilyActivitySelection {
    public var isEmpty: Bool {
        applicationTokens.isEmpty && categoryTokens.isEmpty && webDomainTokens.isEmpty
    }
}
#endif
