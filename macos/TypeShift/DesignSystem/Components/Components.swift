import SwiftUI

// Small, composable building blocks. Screens assemble these; they never restyle them.

// MARK: - Trigger chip

/// A `?trigger` rendered as a monospaced token. The trigger string is a user-facing identifier.
struct TriggerChip: View {
    let trigger: String
    var prominent = false

    var body: some View {
        Text(trigger)
            .textStyle(Tokens.Typography.mono, mono: true)
            .foregroundStyle(prominent ? Tokens.Palette.onAccent : Tokens.Palette.accent)
            .lineLimit(1)
            .fixedSize()
            .padding(.horizontal, Tokens.Space.s)
            .padding(.vertical, Tokens.Space.xxs + 1)
            .background(
                Capsule(style: .continuous)
                    .fill(prominent ? AnyShapeStyle(Tokens.Palette.accent) : AnyShapeStyle(Tokens.Palette.accentSoft))
            )
            .accessibilityLabel("Command \(trigger)")
    }
}

// MARK: - Command glyph

struct CommandGlyph: View {
    enum Size { case small, regular, large }
    let symbol: String
    var size: Size = .regular

    private var side: CGFloat {
        switch size {
        case .small: 24
        case .regular: 32
        case .large: 52
        }
    }

    private var radius: CGFloat {
        switch size {
        case .small: Tokens.Radius.xs
        case .regular: Tokens.Radius.s
        case .large: Tokens.Radius.m
        }
    }

    var body: some View {
        Image(systemName: symbol)
            .symbolRenderingMode(.hierarchical)
            .font(.system(size: side * 0.46, weight: .medium))
            .foregroundStyle(Tokens.Palette.accent)
            .frame(width: side, height: side)
            .background(RoundedRectangle(cornerRadius: radius, style: .continuous).fill(Tokens.Palette.accentSoft))
            .accessibilityHidden(true)
    }
}

// MARK: - Content card

/// Grouped content on the content layer (non-lensing `subtle` role).
struct ContentCard<Content: View>: View {
    var padding: CGFloat = Tokens.Space.l
    @ViewBuilder var content: Content

    var body: some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassSurface(.subtle)
    }
}

// MARK: - Section header

struct SectionHeader<Accessory: View>: View {
    let title: String
    var detail: String? = nil
    @ViewBuilder var accessory: Accessory

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: Tokens.Space.s) {
            VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
                Text(title)
                    .textStyle(Tokens.Typography.heading)
                    .foregroundStyle(Tokens.Palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                if let detail {
                    Text(detail)
                        .textStyle(Tokens.Typography.callout)
                        .foregroundStyle(Tokens.Palette.textSecondary)
                }
            }
            Spacer(minLength: Tokens.Space.m)
            accessory
        }
    }
}

extension SectionHeader where Accessory == EmptyView {
    init(title: String, detail: String? = nil) {
        self.init(title: title, detail: detail) { EmptyView() }
    }
}

// MARK: - Status dot

struct StatusDot: View {
    let color: Color
    var pulsing = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phase = false

    var body: some View {
        Circle()
            .fill(color)
            .frame(width: 8, height: 8)
            .background {
                if pulsing && !reduceMotion {
                    Circle()
                        .fill(color.opacity(0.35))
                        .scaleEffect(phase ? 2.4 : 1)
                        .opacity(phase ? 0 : 1)
                        .animation(.easeOut(duration: 1.4).repeatForever(autoreverses: false), value: phase)
                        .onAppear { phase = true }
                }
            }
            .accessibilityHidden(true)
    }
}

// MARK: - Tile button style

/// Hover lifts the rim light, press "lights up" and compresses (token deltas), selection tints.
struct TileButtonStyle: ButtonStyle {
    var selected = false

    func makeBody(configuration: Configuration) -> some View {
        TileBody(configuration: configuration, selected: selected)
    }

    private struct TileBody: View {
        let configuration: Configuration
        let selected: Bool
        @State private var hovering = false
        @Environment(\.isEnabled) private var isEnabled
        @Environment(\.accessibilityReduceMotion) private var reduceMotion

        var body: some View {
            configuration.label
                .contentShape(RoundedRectangle(cornerRadius: Tokens.Radius.m, style: .continuous))
                .glassSurface(.subtle, selected: selected)
                .overlay {
                    RoundedRectangle(cornerRadius: Tokens.Radius.m, style: .continuous)
                        .fill(Tokens.Palette.glassHighlight.opacity(
                            configuration.isPressed ? Tokens.Interaction.pressedHighlight * 0.35
                                : hovering ? Tokens.Interaction.hoverHighlight * 0.35 : 0))
                        .allowsHitTesting(false)
                }
                .scaleEffect(configuration.isPressed && !reduceMotion ? Tokens.Interaction.pressedScale : 1)
                .opacity(isEnabled ? 1 : Tokens.Interaction.disabledOpacity)
                .onHover { hovering = $0 }
                .animation(Motion.animation(Tokens.Motion.snappy, reduceMotion: reduceMotion), value: configuration.isPressed)
                .animation(Motion.animation(Tokens.Motion.snappy, reduceMotion: reduceMotion), value: hovering)
                .animation(Motion.animation(Tokens.Motion.snappy, reduceMotion: reduceMotion), value: selected)
        }
    }
}

// MARK: - Labeled value

struct LabeledValue: View {
    let label: String
    let value: String

    var body: some View {
        VStack(alignment: .leading, spacing: Tokens.Space.xxs) {
            Text(value)
                .textStyle(Tokens.Typography.title)
                .foregroundStyle(Tokens.Palette.textPrimary)
                .contentTransition(.numericText())
            Text(label)
                .textStyle(Tokens.Typography.caption)
                .foregroundStyle(Tokens.Palette.textSecondary)
        }
        .accessibilityElement(children: .combine)
    }
}
