import AppKit
import SwiftUI

// Motion primitives. Every animation in the app goes through these so Reduce Motion is
// honoured everywhere: springs collapse into a short crossfade.

extension SpringSpec {
    var animation: Animation { .spring(response: response, dampingFraction: damping) }
}

enum Motion {
    static var reduceMotion: Bool { NSWorkspace.shared.accessibilityDisplayShouldReduceMotion }

    static func animation(_ spec: SpringSpec, reduceMotion: Bool = Motion.reduceMotion) -> Animation {
        reduceMotion ? .easeInOut(duration: Tokens.Motion.reducedMotion) : spec.animation
    }

    static var fade: Animation { .easeInOut(duration: Tokens.Motion.fast) }
}

/// `withAnimation` that respects Reduce Motion.
func withMotion<Result>(_ spec: SpringSpec = Tokens.Motion.smooth, _ body: () throws -> Result) rethrows -> Result {
    try withAnimation(Motion.animation(spec), body)
}

private struct MotionAnimationModifier<V: Equatable>: ViewModifier {
    let spec: SpringSpec
    let value: V
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content.animation(Motion.animation(spec, reduceMotion: reduceMotion), value: value)
    }
}

extension View {
    /// `.animation(_:value:)` with a token spring that respects Reduce Motion.
    func motion<V: Equatable>(_ spec: SpringSpec = Tokens.Motion.smooth, value: V) -> some View {
        modifier(MotionAnimationModifier(spec: spec, value: value))
    }
}

// MARK: - Materialize transition
//
// Liquid Glass elements "materialize" rather than fade: they resolve out of a slight blur and
// scale, as if the lens is coming into focus. Reduce Motion → plain opacity.

private struct MaterializeModifier: ViewModifier {
    let progress: Double  // 0 = gone, 1 = present

    func body(content: Content) -> some View {
        content
            .scaleEffect(0.94 + 0.06 * progress)
            .blur(radius: (1 - progress) * 8)
            .opacity(progress)
    }
}

extension AnyTransition {
    static var materialize: AnyTransition {
        if Motion.reduceMotion { return .opacity }
        return .modifier(active: MaterializeModifier(progress: 0), identity: MaterializeModifier(progress: 1))
    }
}
