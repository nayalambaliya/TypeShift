import AppKit
import Observation
import SwiftUI

/// Lightweight, non-blocking feedback ("Copied ?fix", "Saved"). One at a time; newest wins.
@Observable
final class ToastCenter {
    struct Toast: Identifiable, Equatable {
        enum Kind { case info, success, error }
        let id = UUID()
        let message: String
        let symbol: String
        let kind: Kind
    }

    private(set) var current: Toast?
    private var dismissTask: Task<Void, Never>?

    func show(_ message: String, symbol: String = "checkmark.circle.fill", kind: Toast.Kind = .success) {
        let toast = Toast(message: message, symbol: symbol, kind: kind)
        withMotion(Tokens.Motion.lively) { current = toast }
        NSAccessibility.post(element: NSApp as Any, notification: .announcementRequested,
                             userInfo: [.announcement: message, .priority: NSAccessibilityPriorityLevel.medium.rawValue])
        dismissTask?.cancel()
        dismissTask = Task { [weak self] in
            try? await Task.sleep(for: .seconds(2.2))
            guard !Task.isCancelled else { return }
            withMotion(Tokens.Motion.smooth) { self?.current = nil }
        }
    }
}

struct ToastOverlay: View {
    let center: ToastCenter

    var body: some View {
        VStack {
            Spacer()
            if let toast = center.current {
                HStack(spacing: Tokens.Space.s) {
                    Image(systemName: toast.symbol)
                        .foregroundStyle(color(for: toast.kind))
                        .symbolRenderingMode(.hierarchical)
                    Text(toast.message)
                        .textStyle(Tokens.Typography.label)
                        .foregroundStyle(Tokens.Palette.textPrimary)
                }
                .padding(.horizontal, Tokens.Space.l)
                .padding(.vertical, Tokens.Space.s + 2)
                .glassSurface(.floating, in: Capsule(style: .continuous))
                .padding(.bottom, Tokens.Space.xl)
                .transition(.materialize)
                .id(toast.id)
            }
        }
        .frame(maxWidth: .infinity)
        .allowsHitTesting(false)
    }

    private func color(for kind: ToastCenter.Toast.Kind) -> Color {
        switch kind {
        case .info: Tokens.Palette.accent
        case .success: Tokens.Palette.success
        case .error: Tokens.Palette.error
        }
    }
}
