import SwiftUI

// MARK: - Glass surfaces
//
// One entry point — `.glassSurface(role, …)` — for every material in the app.
// • Lensing roles (primary, elevated, navigation, floating, modal) render with the system
//   Liquid Glass material (`glassEffect`), which provides real refraction, specular highlights,
//   adaptive tint and automatic Reduce Transparency / Increase Contrast handling.
// • Content-layer roles (subtle, secondary) never lens (HIG: no glass on content). They get a
//   quiet surface with a top-leading rim light and token elevation instead.

extension View {
    /// Applies a material role in a custom shape.
    func glassSurface(
        _ role: GlassRole,
        in shape: some Shape,
        tint: Color? = nil,
        interactive: Bool = false,
        selected: Bool = false
    ) -> some View {
        modifier(GlassSurfaceModifier(role: role, shape: shape, tint: tint, interactive: interactive, selected: selected))
    }

    /// Applies a material role in its token corner radius (continuous corners; `pill` → capsule).
    func glassSurface(
        _ role: GlassRole,
        cornerRadius: CGFloat? = nil,
        tint: Color? = nil,
        interactive: Bool = false,
        selected: Bool = false
    ) -> some View {
        let radius = cornerRadius ?? role.spec.radius
        return glassSurface(
            role,
            in: RoundedRectangle(cornerRadius: min(radius, 400), style: .continuous),
            tint: tint,
            interactive: interactive,
            selected: selected
        )
    }
}

private struct GlassSurfaceModifier<S: Shape>: ViewModifier {
    let role: GlassRole
    let shape: S
    let tint: Color?
    let interactive: Bool
    let selected: Bool

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency

    func body(content: Content) -> some View {
        let spec = role.spec
        if spec.lensing {
            content.glassEffect(glass(spec), in: shape)
        } else {
            content.background {
                ContentSurface(spec: spec, shape: shape, selected: selected, solid: reduceTransparency, dark: colorScheme == .dark)
            }
        }
    }

    private func glass(_ spec: GlassSpec) -> Glass {
        var g: Glass = spec.clear ? .clear : .regular
        if selected {
            g = g.tint(Tokens.Palette.accent.opacity(Tokens.Interaction.selectedAccentTint * 2))
        } else if let tint {
            g = g.tint(tint)
        }
        if interactive { g = g.interactive() }
        return g
    }
}

/// Non-lensing surface for the content layer.
private struct ContentSurface<S: Shape>: View {
    let spec: GlassSpec
    let shape: S
    let selected: Bool
    let solid: Bool
    let dark: Bool

    var body: some View {
        let shadowOpacity = dark ? spec.elevation.opacityDark : spec.elevation.opacityLight
        ZStack {
            if solid {
                shape.fill(Tokens.Palette.backgroundElevated)
            } else if spec.blur > 0 {
                shape.fill(.ultraThinMaterial)
                shape.fill(Tokens.Palette.surfaceContent.opacity(0.5))
            } else {
                shape.fill(Tokens.Palette.surfaceContent)
            }
            if selected {
                shape.fill(Tokens.Palette.accentSoft)
            }
            // Rim light: one light source, top-leading. Hairline, fades out toward bottom-trailing.
            shape.stroke(
                LinearGradient(
                    colors: [
                        Tokens.Palette.glassRim.opacity(spec.highlight + (solid ? 0.4 : 0)),
                        Tokens.Palette.glassRim.opacity(0.0),
                    ],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                ),
                lineWidth: 1
            )
            if selected {
                shape.stroke(Tokens.Palette.accent.opacity(0.55), lineWidth: 1)
            }
        }
        .compositingGroup()
        .shadow(color: Tokens.Palette.glassShadow.opacity(shadowOpacity), radius: spec.elevation.blur / 2, y: spec.elevation.y)
    }
}

// MARK: - Atmosphere

/// The environment glass sits in: base color + three very soft, static radial light pools.
/// Static on purpose — continuous background animation costs CPU/GPU for no UX value.
struct AtmosphereBackground: View {
    var intensity: Double = 1

    var body: some View {
        ZStack {
            Tokens.Palette.backgroundBase
            RadialGradient(colors: [Tokens.Palette.atmosphereA, .clear], center: UnitPoint(x: 0.08, y: 0.0), startRadius: 0, endRadius: 620)
                .opacity(0.85 * intensity)
            RadialGradient(colors: [Tokens.Palette.atmosphereB, .clear], center: UnitPoint(x: 1.0, y: 0.95), startRadius: 0, endRadius: 680)
                .opacity(0.75 * intensity)
            RadialGradient(colors: [Tokens.Palette.atmosphereC, .clear], center: UnitPoint(x: 0.85, y: 0.08), startRadius: 0, endRadius: 420)
                .opacity(0.55 * intensity)
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}
