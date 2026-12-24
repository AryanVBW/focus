import DeviceActivity
import SwiftUI

/// Report scenes drawn by the FocusReport extension. The app embeds them with
/// `DeviceActivityReport(.focusToday, filter: ...)`; only the extension can read
/// Screen Time usage, and it cannot pass the numbers back to the app.
extension DeviceActivityReport.Context {
    static let focusToday = Self("focus.today")
    static let focusWeek = Self("focus.week")
}
