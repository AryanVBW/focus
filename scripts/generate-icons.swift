#!/usr/bin/env swift
// Generates every icon and colour asset of the iOS app from vector geometry.
//
// The Android logo (a red bullseye hit by an arrow) only exists as a 598 px PNG,
// which is too small for a 1024 px iOS icon, so it is redrawn here with
// CoreGraphics. Run from the repository root after changing the design:
//
//     swift scripts/generate-icons.swift
//
// Outputs: App/Resources/Assets.xcassets, Extensions/Widgets/Assets.xcassets,
// Extensions/ShieldConfiguration/Assets.xcassets and the Safari extension icons.

import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let root = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
let red = CGColor(srgbRed: 0xE9 / 255, green: 0x40 / 255, blue: 0x57 / 255, alpha: 1)
let white = CGColor(srgbRed: 1, green: 1, blue: 1, alpha: 1)
let black = CGColor(srgbRed: 0, green: 0, blue: 0, alpha: 1)
let tintGray = CGColor(srgbRed: 0.93, green: 0.93, blue: 0.93, alpha: 1)

// MARK: - Logo geometry (unit: outer ring radius R)

struct LogoStyle {
    var color: CGColor
    var gapColor: CGColor? // colour behind the arrow shaft where it crosses the ring
    var withArrow = true
}

/// Draws the bullseye centred at `c` with outer radius `r`.
func drawLogo(_ ctx: CGContext, center c: CGPoint, radius r: CGFloat, style: LogoStyle) {
    ctx.setFillColor(style.color)

    func ring(_ outer: CGFloat, _ inner: CGFloat) {
        let path = CGMutablePath()
        path.addEllipse(in: CGRect(x: c.x - outer * r, y: c.y - outer * r, width: 2 * outer * r, height: 2 * outer * r))
        path.addEllipse(in: CGRect(x: c.x - inner * r, y: c.y - inner * r, width: 2 * inner * r, height: 2 * inner * r))
        ctx.addPath(path)
        ctx.fillPath(using: .evenOdd)
    }

    // Outer ring with four inward notches (top, right, bottom, left).
    ring(1.0, 0.77)
    for angle in stride(from: 0.0, to: 2 * Double.pi, by: Double.pi / 2) {
        let dir = CGPoint(x: cos(angle), y: sin(angle))
        let normal = CGPoint(x: -dir.y, y: dir.x)
        let base = 0.79 * r, tip = 0.63 * r, half = 0.085 * r
        ctx.beginPath()
        ctx.move(to: CGPoint(x: c.x + dir.x * base + normal.x * half, y: c.y + dir.y * base + normal.y * half))
        ctx.addLine(to: CGPoint(x: c.x + dir.x * base - normal.x * half, y: c.y + dir.y * base - normal.y * half))
        ctx.addLine(to: CGPoint(x: c.x + dir.x * tip, y: c.y + dir.y * tip))
        ctx.closePath()
        ctx.fillPath()
    }
    // Inner ring.
    ring(0.52, 0.29)

    if style.withArrow {
        // Arrow from the top-left (CoreGraphics y grows upwards, so up-left is (-1, 1)).
        let dir = CGPoint(x: -1 / sqrt(2), y: 1 / sqrt(2))
        let normal = CGPoint(x: -dir.y, y: dir.x)
        let shaftHalf = 0.055 * r
        let tailDistance = 1.42 * r
        func point(_ along: CGFloat, _ across: CGFloat) -> CGPoint {
            CGPoint(x: c.x + dir.x * along + normal.x * across, y: c.y + dir.y * along + normal.y * across)
        }
        // A gap around the shaft where it crosses the outer ring keeps the two readable.
        if let gap = style.gapColor {
            ctx.setFillColor(gap)
            let g = shaftHalf + 0.05 * r
            ctx.beginPath()
            ctx.move(to: point(0.6 * r, g)); ctx.addLine(to: point(1.06 * r, g))
            ctx.addLine(to: point(1.06 * r, -g)); ctx.addLine(to: point(0.6 * r, -g))
            ctx.closePath(); ctx.fillPath()
            ctx.setFillColor(style.color)
        }
        // Shaft.
        ctx.beginPath()
        ctx.move(to: point(0, shaftHalf)); ctx.addLine(to: point(tailDistance - 0.1 * r, shaftHalf))
        ctx.addLine(to: point(tailDistance - 0.1 * r, -shaftHalf)); ctx.addLine(to: point(0, -shaftHalf))
        ctx.closePath(); ctx.fillPath()
        // Two swept-back feathers.
        for side in [CGFloat(1), -1] {
            ctx.beginPath()
            ctx.move(to: point(tailDistance - 0.36 * r, side * shaftHalf * 0.6))
            ctx.addLine(to: point(tailDistance - 0.22 * r, side * 0.2 * r))
            ctx.addLine(to: point(tailDistance + 0.02 * r, side * 0.2 * r))
            ctx.addLine(to: point(tailDistance - 0.1 * r, side * shaftHalf * 0.6))
            ctx.closePath(); ctx.fillPath()
        }
    }

    // Centre dot (drawn last so the shaft ends inside it).
    let dot = 0.13 * r
    ctx.fillEllipse(in: CGRect(x: c.x - dot, y: c.y - dot, width: 2 * dot, height: 2 * dot))
}

// MARK: - Rendering

func makeContext(_ size: Int, opaque: Bool) -> CGContext {
    let info = opaque ? CGImageAlphaInfo.noneSkipLast.rawValue : CGImageAlphaInfo.premultipliedLast.rawValue
    let ctx = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0,
                        space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: info)!
    ctx.setShouldAntialias(true)
    ctx.interpolationQuality = .high
    return ctx
}

func save(_ ctx: CGContext, to url: URL) {
    try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    let image = ctx.makeImage()!
    let destination = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil)!
    CGImageDestinationAddImage(destination, image, nil)
    guard CGImageDestinationFinalize(destination) else { fatalError("Could not write \(url.path)") }
    print("wrote \(url.path.replacingOccurrences(of: root.path + "/", with: "")) (\(ctx.width)px)")
}

/// The logo fitted into a square of `size` px, filling `fraction` of it.
func renderLogo(size: Int, fraction: CGFloat, style: LogoStyle, background: CGColor? = nil, tile: Bool = false) -> CGContext {
    let ctx = makeContext(size, opaque: background != nil && !tile)
    let s = CGFloat(size)
    if let background {
        ctx.setFillColor(background)
        if tile {
            let radius = s * 0.22
            ctx.addPath(CGPath(roundedRect: CGRect(x: 0, y: 0, width: s, height: s), cornerWidth: radius, cornerHeight: radius, transform: nil))
            ctx.fillPath()
        } else {
            ctx.fill(CGRect(x: 0, y: 0, width: s, height: s))
        }
    }
    // With the arrow the drawing spans about 2.1 R and leans up-left; shift it to centre it.
    let span: CGFloat = style.withArrow ? 2.12 : 2.0
    let r = s * fraction / span
    let shift: CGFloat = style.withArrow ? 0.06 * r : 0
    drawLogo(ctx, center: CGPoint(x: s / 2 + shift, y: s / 2 - shift), radius: r, style: style)
    return ctx
}

// MARK: - Asset catalog helpers

func writeJSON(_ object: Any, to url: URL) {
    try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    let data = try! JSONSerialization.data(withJSONObject: object, options: [.prettyPrinted, .sortedKeys])
    try! data.write(to: url)
}

let info: [String: Any] = ["author": "xcode", "version": 1]

func catalog(_ path: String) -> URL {
    let url = root.appendingPathComponent(path)
    writeJSON(["info": info], to: url.appendingPathComponent("Contents.json"))
    return url
}

func colorSet(_ catalog: URL, _ name: String, light: (Int, Int, Int), dark: (Int, Int, Int)) {
    func component(_ rgb: (Int, Int, Int)) -> [String: Any] {
        ["color-space": "srgb", "components": [
            "red": String(format: "0x%02X", rgb.0), "green": String(format: "0x%02X", rgb.1),
            "blue": String(format: "0x%02X", rgb.2), "alpha": "1.000",
        ]]
    }
    writeJSON([
        "info": info,
        "colors": [
            ["idiom": "universal", "color": component(light)],
            ["idiom": "universal", "appearances": [["appearance": "luminosity", "value": "dark"]], "color": component(dark)],
        ],
    ], to: catalog.appendingPathComponent("\(name).colorset/Contents.json"))
}

func imageSet(_ catalog: URL, _ name: String, points: Int, style: LogoStyle, template: Bool) {
    let folder = catalog.appendingPathComponent("\(name).imageset")
    var images: [[String: Any]] = []
    for scale in 1...3 {
        let file = "\(name)@\(scale)x.png"
        save(renderLogo(size: points * scale, fraction: 1, style: style), to: folder.appendingPathComponent(file))
        images.append(["idiom": "universal", "scale": "\(scale)x", "filename": file])
    }
    writeJSON([
        "info": info,
        "images": images,
        "properties": ["template-rendering-intent": template ? "template" : "original"],
    ], to: folder.appendingPathComponent("Contents.json"))
}

// MARK: - Outputs

let brandLight = (0x63, 0x66, 0xF1), brandDark = (0x81, 0x8C, 0xF8)
let full = LogoStyle(color: red, gapColor: white)
let fullOnClear = LogoStyle(color: red, gapColor: nil)

// App
let app = catalog("App/Resources/Assets.xcassets")
let iconFolder = app.appendingPathComponent("AppIcon.appiconset")
save(renderLogo(size: 1024, fraction: 0.7, style: full, background: white), to: iconFolder.appendingPathComponent("AppIcon.png"))
save(renderLogo(size: 1024, fraction: 0.7, style: fullOnClear), to: iconFolder.appendingPathComponent("AppIcon-Dark.png"))
save(renderLogo(size: 1024, fraction: 0.7, style: LogoStyle(color: tintGray, gapColor: nil)), to: iconFolder.appendingPathComponent("AppIcon-Tinted.png"))
writeJSON([
    "info": info,
    "images": [
        ["idiom": "universal", "platform": "ios", "size": "1024x1024", "filename": "AppIcon.png"],
        ["idiom": "universal", "platform": "ios", "size": "1024x1024", "filename": "AppIcon-Dark.png",
         "appearances": [["appearance": "luminosity", "value": "dark"]]],
        ["idiom": "universal", "platform": "ios", "size": "1024x1024", "filename": "AppIcon-Tinted.png",
         "appearances": [["appearance": "luminosity", "value": "tinted"]]],
    ],
], to: iconFolder.appendingPathComponent("Contents.json"))
colorSet(app, "AccentColor", light: brandLight, dark: brandDark)
colorSet(app, "LaunchBackground", light: (0xF8, 0xFA, 0xFC), dark: (0x0F, 0x17, 0x2A))
imageSet(app, "Logo", points: 120, style: fullOnClear, template: false)
imageSet(app, "LogoMark", points: 28, style: LogoStyle(color: black, gapColor: nil), template: true)

// Widgets
let widgets = catalog("Extensions/Widgets/Assets.xcassets")
colorSet(widgets, "AccentColor", light: brandLight, dark: brandDark)
colorSet(widgets, "WidgetBackground", light: (0xFF, 0xFF, 0xFF), dark: (0x1E, 0x29, 0x3B))
imageSet(widgets, "LogoMark", points: 28, style: LogoStyle(color: black, gapColor: nil), template: true)

// Shield (shown on a dark indigo background)
let shield = catalog("Extensions/ShieldConfiguration/Assets.xcassets")
imageSet(shield, "ShieldIcon", points: 64, style: LogoStyle(color: white, gapColor: nil), template: false)

// Safari extension
let images = root.appendingPathComponent("Extensions/Safari/Resources/images")
for size in [48, 64, 96, 128, 256, 512] {
    save(renderLogo(size: size, fraction: 0.72, style: full, background: white, tile: true), to: images.appendingPathComponent("icon-\(size).png"))
}
// Toolbar icons are tinted by Safari; a simpler mark stays legible at 16 px.
for size in [16, 19, 32, 38, 48, 72] {
    save(renderLogo(size: size, fraction: 0.94, style: LogoStyle(color: black, gapColor: nil, withArrow: false)), to: images.appendingPathComponent("toolbar-icon-\(size).png"))
}
print("done")
