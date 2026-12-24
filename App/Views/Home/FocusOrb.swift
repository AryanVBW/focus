import FocusDesign
import SwiftUI

/// The big Focus Mode button, ported from Android's `AnimatedFocusButton`: an
/// organic four-lobed shape that, while active, breathes and sends out pulse
/// rings and wave outlines. Android only started these animations when the
/// screen was recreated (a bug); here they run whenever Focus Mode is on.
struct FocusOrb: View {
    var isActive: Bool
    var action: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Button(action: action) {
            TimelineView(.animation(minimumInterval: 1 / 30, paused: !isActive || reduceMotion)) { context in
                let time = reduceMotion ? 0 : context.date.timeIntervalSinceReferenceDate
                Canvas { canvas, size in
                    draw(in: &canvas, size: size, time: time)
                }
            }
            .overlay {
                Image(systemName: isActive ? "shield.fill" : "power")
                    .font(.system(size: 40, weight: .semibold))
                    .foregroundStyle(.white)
                    .contentTransition(.symbolEffect(.replace))
                    .shadow(color: .black.opacity(0.15), radius: 4, y: 2)
            }
        }
        .buttonStyle(OrbPressStyle())
        .frame(width: 250, height: 250)
        .sensoryFeedback(.impact(weight: .medium), trigger: isActive)
        .accessibilityLabel("Focus Mode")
        .accessibilityValue(isActive ? "On" : "Off")
        .accessibilityHint(isActive ? "Turns Focus Mode off." : "Blocks your distracting apps until you turn it off.")
    }

    private var color: Color { isActive ? Palette.focus : Palette.primary }

    private func draw(in canvas: inout GraphicsContext, size: CGSize, time: Double) {
        let center = CGPoint(x: size.width / 2, y: size.height / 2)
        let radius = min(size.width, size.height) / 4.6

        if isActive {
            // Wave outlines (Android: 12, 8 and 6 lobes at 1.6R, 2.1R, 2.6R, scaled to fit).
            let waves: [(base: Double, lobes: Int, amplitude: Double, width: CGFloat, opacity: Double, period: Double)] = [
                (1.45, 12, 0.045, 3, 0.30, 3.0),
                (1.68, 8, 0.055, 2, 0.20, 4.5),
                (1.90, 6, 0.065, 1.5, 0.12, 6.0),
            ]
            for wave in waves {
                let offset = 2 * Double.pi * time / wave.period
                let path = wavePath(center: center, radius: radius * wave.base, lobes: wave.lobes, amplitude: wave.amplitude, offset: offset)
                canvas.stroke(path, with: .color(color.opacity(wave.opacity)), lineWidth: wave.width)
            }
            // Two pulse rings, the second one offset by half a beat.
            for (period, delay, width) in [(1.5, 0.0, 5.0), (2.0, 0.75, 3.5)] {
                let progress = ((time + delay) / period).truncatingRemainder(dividingBy: 1)
                let r = radius * (1.15 + 0.65 * progress)
                let ring = Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: 2 * r, height: 2 * r))
                canvas.stroke(ring, with: .color(color.opacity(0.45 * (1 - progress))), lineWidth: width)
            }
        }

        let phase = isActive ? time * 0.9 : 0
        let blob = blobPath(center: center, radius: radius * 1.05, phase: phase)
        canvas.drawLayer { layer in
            layer.addFilter(.shadow(color: color.opacity(0.45), radius: 18, x: 0, y: 8))
            layer.fill(
                blob,
                with: .linearGradient(
                    Gradient(colors: [color, isActive ? Palette.primary : Palette.focus]),
                    startPoint: CGPoint(x: center.x - radius, y: center.y - radius),
                    endPoint: CGPoint(x: center.x + radius, y: center.y + radius)
                )
            )
        }
        // Soft highlight, as the Android version drew a 70% white copy.
        canvas.fill(blobPath(center: center, radius: radius * 0.72, phase: phase + 0.6), with: .color(.white.opacity(0.14)))
    }

    /// A smooth four-lobed shape whose lobes slowly rotate with `phase`.
    private func blobPath(center: CGPoint, radius: Double, phase: Double) -> Path {
        closedPath(center: center, samples: 96) { angle in
            radius * (1 + 0.075 * sin(4 * angle + phase) + 0.035 * cos(3 * angle - phase * 0.7))
        }
    }

    private func wavePath(center: CGPoint, radius: Double, lobes: Int, amplitude: Double, offset: Double) -> Path {
        let f = Double(lobes)
        let g = Double(max(1, lobes / 2))
        return closedPath(center: center, samples: 120) { angle in
            radius * (1 + amplitude * (sin(f * angle + offset) + 0.4 * sin(2 * f * angle + 1.3 * offset) + 0.3 * cos(g * angle + 0.8 * offset)))
        }
    }

    /// A closed curve through `samples` points, smoothed with quadratic segments.
    private func closedPath(center: CGPoint, samples: Int, radius: (Double) -> Double) -> Path {
        let points: [CGPoint] = (0..<samples).map { index in
            let angle = Double(index) / Double(samples) * 2 * Double.pi
            let r = radius(angle)
            return CGPoint(x: center.x + r * cos(angle), y: center.y + r * sin(angle))
        }
        var path = Path()
        guard let first = points.first, let last = points.last else { return path }
        path.move(to: midpoint(last, first))
        for index in points.indices {
            let point = points[index]
            let next = points[(index + 1) % points.count]
            path.addQuadCurve(to: midpoint(point, next), control: point)
        }
        path.closeSubpath()
        return path
    }

    private func midpoint(_ a: CGPoint, _ b: CGPoint) -> CGPoint {
        CGPoint(x: (a.x + b.x) / 2, y: (a.y + b.y) / 2)
    }
}

private struct OrbPressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.6), value: configuration.isPressed)
    }
}

#Preview {
    VStack {
        FocusOrb(isActive: false) {}
        FocusOrb(isActive: true) {}
    }
}
