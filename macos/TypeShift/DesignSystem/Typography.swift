import SwiftUI

extension TypeSpec {
    var fontWeight: Font.Weight {
        switch weight {
        case ..<350: .light
        case ..<450: .regular
        case ..<550: .medium
        case ..<650: .semibold
        default: .bold
        }
    }

    var font: Font { .system(size: size, weight: fontWeight) }
    var monoFont: Font { .system(size: size, weight: fontWeight, design: .monospaced) }

    /// Extra spacing between lines so the rendered line height matches the token.
    /// SF's natural line height is ≈1.2× the point size.
    var lineSpacing: CGFloat { max(0, lineHeight - size * 1.2) }
}

private struct TextStyleModifier: ViewModifier {
    let spec: TypeSpec
    let mono: Bool

    func body(content: Content) -> some View {
        content
            .font(mono ? spec.monoFont : spec.font)
            .tracking(spec.tracking)
            .lineSpacing(spec.lineSpacing)
    }
}

extension View {
    /// Applies a typography token (font, tracking, line height).
    func textStyle(_ spec: TypeSpec, mono: Bool = false) -> some View {
        modifier(TextStyleModifier(spec: spec, mono: mono))
    }
}
