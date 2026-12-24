import DeviceActivity
import ExtensionKit
import FamilyControls
import FocusCore
import FocusDesign
import ManagedSettings
import SwiftUI

/// Draws Screen Time usage inside the Focus app (Android: UsageAnalytics).
/// iOS runs this extension in a sandbox: it can read usage but cannot send it
/// anywhere, not even back to the app, which is what keeps the data private.
@main
struct FocusReportExtension: DeviceActivityReportExtension {
    var body: some DeviceActivityReportScene {
        UsageReport(context: .focusToday) { UsageReportView(report: $0, title: "Today") }
        UsageReport(context: .focusWeek) { UsageReportView(report: $0, title: "Last 7 days") }
    }
}

/// An immutable snapshot of usage. Tokens are plain value types, so sharing the
/// snapshot between the report's background work and its view is safe.
struct UsageReportData: @unchecked Sendable {
    struct AppUsage: Identifiable {
        let id: String
        let token: ApplicationToken?
        let name: String
        let duration: TimeInterval
        let pickups: Int
    }

    var total: TimeInterval = 0
    var pickups = 0
    var notifications = 0
    var days = 1
    var apps: [AppUsage] = []
}

/// `nonisolated` opts out of the main-actor isolation inherited from
/// ExtensionKit's `AppExtensionScene`: DeviceActivity calls these requirements
/// from outside the main actor.
nonisolated struct UsageReport: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context
    let content: (UsageReportData) -> UsageReportView

    // Reading usage is plain async work on data that never leaves this call.
    func makeConfiguration(representing data: DeviceActivityResults<DeviceActivityData>) async -> UsageReportData {
        var report = UsageReportData()
        var perApp: [String: (token: ApplicationToken?, name: String, duration: TimeInterval, pickups: Int)] = [:]
        var segmentDays = Set<Date>()

        for await device in data {
            for await segment in device.activitySegments {
                report.total += segment.totalActivityDuration
                segmentDays.insert(Calendar.current.startOfDay(for: segment.dateInterval.start))
                for await category in segment.categories {
                    for await app in category.applications {
                        let name = app.application.localizedDisplayName ?? app.application.bundleIdentifier ?? "App"
                        let key = app.application.bundleIdentifier ?? name
                        var entry = perApp[key] ?? (app.application.token, name, 0, 0)
                        entry.duration += app.totalActivityDuration
                        entry.pickups += app.numberOfPickups
                        perApp[key] = entry
                        report.pickups += app.numberOfPickups
                        report.notifications += app.numberOfNotifications
                    }
                }
            }
        }
        report.days = max(1, segmentDays.count)
        report.apps = perApp
            .map { UsageReportData.AppUsage(id: $0.key, token: $0.value.token, name: $0.value.name, duration: $0.value.duration, pickups: $0.value.pickups) }
            .sorted { $0.duration > $1.duration }
            .prefix(8)
            .map { $0 }
        return report
    }
}

struct UsageReportView: View {
    nonisolated let report: UsageReportData
    nonisolated let title: String

    nonisolated init(report: UsageReportData, title: String) {
        self.report = report
        self.title = title
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.subheadline).foregroundStyle(.secondary)
                    Text(DurationText.short(report.total))
                        .font(.system(size: 34, weight: .bold, design: .rounded))
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text("\(report.pickups)").font(.title3.weight(.semibold))
                    Text("pickups").font(.caption).foregroundStyle(.secondary)
                }
            }
            if report.days > 1 {
                Text("\(DurationText.short(report.total / Double(report.days))) a day on average")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }

            if report.apps.isEmpty {
                Text("No usage recorded yet.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            } else {
                let longest = max(1, report.apps.first?.duration ?? 1)
                VStack(spacing: 12) {
                    ForEach(report.apps) { app in
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                if let token = app.token {
                                    Label(token).labelStyle(.iconOnly).frame(width: 24, height: 24)
                                }
                                Text(app.name).font(.subheadline.weight(.medium)).lineLimit(1)
                                Spacer()
                                Text(DurationText.short(app.duration)).font(.subheadline).foregroundStyle(.secondary)
                            }
                            GeometryReader { proxy in
                                Capsule()
                                    .fill(Palette.brandGradient)
                                    .frame(width: max(6, proxy.size.width * app.duration / longest))
                            }
                            .frame(height: 6)
                        }
                    }
                }
            }
        }
        .padding(4)
    }
}
