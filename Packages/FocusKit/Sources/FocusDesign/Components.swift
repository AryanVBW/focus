import FocusCore
import SwiftUI

/// Animated background ported from Android's `ColorBendsBackgroundView`: the four
/// colour sets drift and blend over a 15 second loop. Implemented with a
/// MeshGradient instead of four redrawn linear gradients, which is far cheaper.
public struct ColorBendsBackground: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private let period: Double = 15

    public init() {}

    public var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 30, paused: reduceMotion)) { context in
            let p = reduceMotion ? 0.2 : context.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: period) / period
            MeshGradient(width: 3, height: 3, points: points(p), colors: colors(p), smoothsColors: true)
        }
        .ignoresSafeArea()
    }

    private func points(_ p: Double) -> [SIMD2<Float>] {
        let wobble = Float(0.12 * sin(2 * .pi * p))
        let drift = Float(0.10 * cos(4 * .pi * p))
        return [
            [0, 0], [0.5 + drift, 0], [1, 0],
            [0, 0.5 - wobble], [0.5 + wobble, 0.5 + drift], [1, 0.5 + wobble],
            [0, 1], [0.5 - drift, 1], [1, 1],
        ]
    }

    private func colors(_ p: Double) -> [Color] {
        // Blend each set towards the next by (sin(2πp) + 1) / 2, as Android did.
        let f = (sin(2 * .pi * p) + 1) / 2
        let sets = Palette.bendSets
        func mix(_ set: Int, _ stop: Int) -> Color {
            let a = sets[set % sets.count][stop]
            let b = sets[(set + 1) % sets.count][stop]
            return a.mix(with: b, by: f)
        }
        return [
            mix(0, 0), mix(0, 1), mix(0, 2),
            mix(1, 0), mix(2, 1), mix(1, 2),
            mix(3, 0), mix(2, 2), mix(3, 2),
        ]
    }
}

/// A rounded card surface used across the app. On grouped backgrounds (the
/// light gray page colour) cards use the grouped secondary colour, which is white
/// in light mode, so they stand out.
public struct FocusCardModifier: ViewModifier {
    var padding: CGFloat

    public func body(content: Content) -> some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Palette.card, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }
}

extension View {
    public func focusCard(padding: CGFloat = 16) -> some View {
        modifier(FocusCardModifier(padding: padding))
    }
}

/// A small statistic: value, label and an SF Symbol.
public struct StatTile: View {
    let value: String
    let label: String
    let symbol: String
    let tint: Color

    public init(value: String, label: String, symbol: String, tint: Color) {
        self.value = value
        self.label = label
        self.symbol = symbol
        self.tint = tint
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: symbol)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(tint)
            Text(value)
                .font(.title2.weight(.bold))
                .fontDesign(.rounded)
                .contentTransition(.numericText())
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)
        }
        .focusCard(padding: 14)
        .accessibilityElement(children: .combine)
    }
}

/// A section heading with an optional trailing accessory.
public struct SectionTitle<Accessory: View>: View {
    let title: String
    let accessory: Accessory

    public init(_ title: String, @ViewBuilder accessory: () -> Accessory) {
        self.title = title
        self.accessory = accessory()
    }

    public var body: some View {
        HStack {
            Text(title)
                .font(.title3.weight(.bold))
            Spacer()
            accessory
        }
        .accessibilityAddTraits(.isHeader)
    }
}

extension SectionTitle where Accessory == EmptyView {
    public init(_ title: String) {
        self.init(title) { EmptyView() }
    }
}

/// A progress ring, used for the daily goal and the timer.
public struct ProgressRing: View {
    let progress: Double
    let lineWidth: CGFloat
    let tint: AnyShapeStyle

    public init(progress: Double, lineWidth: CGFloat = 10, tint: some ShapeStyle = Palette.brandGradient) {
        self.progress = progress
        self.lineWidth = lineWidth
        self.tint = AnyShapeStyle(tint)
    }

    public var body: some View {
        ZStack {
            Circle().stroke(.quaternary, lineWidth: lineWidth)
            Circle()
                .trim(from: 0, to: min(1, max(0, progress)))
                .stroke(tint, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .animation(.smooth, value: progress)
    }
}

/// The Focus bullseye drawn with shapes, for places where the bitmap logo is not
/// available (widgets in previews, the report extension).
public struct BullseyeMark: View {
    var color: Color

    public init(color: Color = Palette.logo) {
        self.color = color
    }

    public var body: some View {
        GeometryReader { proxy in
            let size = min(proxy.size.width, proxy.size.height)
            ZStack {
                Circle().stroke(color, lineWidth: size * 0.13).padding(size * 0.065)
                Circle().stroke(color, lineWidth: size * 0.1).padding(size * 0.29)
                Circle().fill(color).frame(width: size * 0.16, height: size * 0.16)
            }
            .frame(width: size, height: size)
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityHidden(true)
    }
}
