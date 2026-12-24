// swift-tools-version: 6.2
import PackageDescription

// FocusKit holds everything that the app and its extensions share.
//
// - FocusCore: pure Swift (Foundation only). Models, persistence in the App Group,
//   and every rule that decides what is blocked and when. Unit-tested on macOS
//   with `swift test`, so the logic can be verified without a device.
// - FocusScreenTime: thin wrappers over FamilyControls, ManagedSettings and
//   DeviceActivity. iOS only; the code is compiled out on other platforms.
// - FocusDesign: colours, gradients and small SwiftUI building blocks shared by
//   the app, the widgets and the Screen Time report extension.
let package = Package(
    name: "FocusKit",
    platforms: [
        .iOS(.v26),
        .macOS(.v15),
    ],
    products: [
        .library(name: "FocusCore", targets: ["FocusCore"]),
        .library(name: "FocusScreenTime", targets: ["FocusScreenTime"]),
        .library(name: "FocusDesign", targets: ["FocusDesign"]),
    ],
    targets: [
        .target(name: "FocusCore"),
        .target(name: "FocusScreenTime", dependencies: ["FocusCore"]),
        .target(name: "FocusDesign", dependencies: ["FocusCore"]),
        .testTarget(name: "FocusCoreTests", dependencies: ["FocusCore"]),
    ],
    swiftLanguageModes: [.v6]
)
