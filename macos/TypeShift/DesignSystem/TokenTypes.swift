import AppKit
import SwiftUI

// Value types the generated `Tokens` file is built from. Keep these tiny and dumb:
// behavior lives in Glass.swift / Motion.swift / Typography.swift.

nonisolated struct ElevationSpec: Sendable {
    let y: CGFloat
    let blur: CGFloat
    let opacityLight: Double
    let opacityDark: Double
}

nonisolated struct TypeSpec: Sendable {
    let size: CGFloat
    let lineHeight: CGFloat
    let weight: Int
    let tracking: CGFloat
}

nonisolated struct SpringSpec: Sendable {
    let response: Double
    let damping: Double
}

nonisolated struct GlassSpec: Sendable {
    let lensing: Bool
    let clear: Bool
    let blur: CGFloat
    let refraction: Double
    let edge: CGFloat
    let tintLight: Double
    let tintDark: Double
    let saturation: Double
    let highlight: Double
    let elevation: ElevationSpec
    let radius: CGFloat
}

extension Color {
    /// A color that resolves per appearance (light / dark), from 8-bit RGBA tuples.
    nonisolated static func dynamic(
        light: (Int, Int, Int, Int),
        dark: (Int, Int, Int, Int)
    ) -> Color {
        Color(nsColor: NSColor(name: nil) { appearance in
            let isDark = appearance.bestMatch(from: [.darkAqua, .vibrantDark, .accessibilityHighContrastDarkAqua]) != nil
            let c = isDark ? dark : light
            return NSColor(srgbRed: CGFloat(c.0) / 255, green: CGFloat(c.1) / 255, blue: CGFloat(c.2) / 255, alpha: CGFloat(c.3) / 255)
        })
    }
}
