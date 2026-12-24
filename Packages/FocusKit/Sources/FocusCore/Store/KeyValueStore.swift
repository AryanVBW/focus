import Foundation

/// Minimal storage used by `SharedStore`, so tests can run without an App Group.
public protocol KeyValueStore: AnyObject {
    func data(forKey key: String) -> Data?
    func setData(_ data: Data?, forKey key: String)
    func bool(forKey key: String) -> Bool
    func setBool(_ value: Bool, forKey key: String)
    func removeAll(keys: [String])
}

/// `UserDefaults` in the App Group suite. UserDefaults is thread-safe and is
/// synchronised across processes by the system.
public final class UserDefaultsStore: KeyValueStore, @unchecked Sendable {
    private let defaults: UserDefaults

    public init(_ defaults: UserDefaults) {
        self.defaults = defaults
    }

    public func data(forKey key: String) -> Data? { defaults.data(forKey: key) }
    public func setData(_ data: Data?, forKey key: String) {
        if let data { defaults.set(data, forKey: key) } else { defaults.removeObject(forKey: key) }
    }
    public func bool(forKey key: String) -> Bool { defaults.bool(forKey: key) }
    public func setBool(_ value: Bool, forKey key: String) { defaults.set(value, forKey: key) }
    public func removeAll(keys: [String]) { keys.forEach(defaults.removeObject(forKey:)) }
}

/// In-memory storage for tests and previews.
public final class InMemoryStore: KeyValueStore, @unchecked Sendable {
    private var values: [String: Any] = [:]
    private let lock = NSLock()

    public init() {}

    public func data(forKey key: String) -> Data? { lock.withLock { values[key] as? Data } }
    public func setData(_ data: Data?, forKey key: String) { lock.withLock { values[key] = data } }
    public func bool(forKey key: String) -> Bool { lock.withLock { values[key] as? Bool ?? false } }
    public func setBool(_ value: Bool, forKey key: String) { lock.withLock { values[key] = value } }
    public func removeAll(keys: [String]) { lock.withLock { keys.forEach { values[$0] = nil } } }
}
