import AppKit
import Observation
import SwiftUI

/// What the transform HUD is showing.
nonisolated enum HUDPhase: Equatable, Sendable {
    case working(title: String, symbol: String)
    case success(title: String, canUndo: Bool)
    case info(message: String, symbol: String)
    case failure(message: String, actionTitle: String?)

    var announcement: String {
        switch self {
        case .working(let title, _): "\(title)…"
        case .success(let title, _): title
        case .info(let message, _): message
        case .failure(let message, _): message
        }
    }
}

@Observable
final class HUDModel {
    var phase: HUDPhase?
    @ObservationIgnored var onUndo: (() -> Void)?
    @ObservationIgnored var onAction: (() -> Void)?
    @ObservationIgnored var onCancel: (() -> Void)?
}

/// A non-activating floating panel near the text caret. It never steals focus from the app the
/// user is typing in, joins all Spaces and floats over full-screen apps.
final class HUDController {
    let model = HUDModel()
    private var panel: NSPanel?
    private var hosting: NSHostingView<HUDView>?
    private var hideTask: Task<Void, Never>?
    private var anchor: CGRect?

    func show(_ phase: HUDPhase, anchor: CGRect? = nil, autoHideAfter seconds: Double? = nil) {
        hideTask?.cancel()
        if let anchor { self.anchor = anchor }
        let panel = ensurePanel()
        withMotion(Tokens.Motion.lively) { model.phase = phase }
        layout(panel)
        if !panel.isVisible { panel.orderFrontRegardless() }
        NSAccessibility.post(element: NSApp as Any, notification: .announcementRequested,
                             userInfo: [.announcement: phase.announcement, .priority: NSAccessibilityPriorityLevel.high.rawValue])
        if let seconds { hide(after: seconds) }
    }

    func hide(after seconds: Double = 0) {
        hideTask?.cancel()
        hideTask = Task { [weak self] in
            if seconds > 0 { try? await Task.sleep(for: .seconds(seconds)) }
            guard !Task.isCancelled, let self else { return }
            withMotion(Tokens.Motion.smooth) { self.model.phase = nil }
            try? await Task.sleep(for: .milliseconds(320))
            guard !Task.isCancelled else { return }
            self.panel?.orderOut(nil)
            self.anchor = nil
        }
    }

    private func ensurePanel() -> NSPanel {
        if let panel { return panel }
        let panel = NSPanel(
            contentRect: NSRect(x: 0, y: 0, width: 360, height: 72),
            styleMask: [.nonactivatingPanel, .borderless],
            backing: .buffered,
            defer: true
        )
        panel.isFloatingPanel = true
        panel.level = .statusBar
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .transient, .ignoresCycle]
        panel.isOpaque = false
        panel.backgroundColor = .clear
        panel.hasShadow = false          // the glass draws its own depth
        panel.hidesOnDeactivate = false
        panel.becomesKeyOnlyIfNeeded = true
        panel.isMovableByWindowBackground = false
        let hosting = NSHostingView(rootView: HUDView(model: model))
        hosting.sizingOptions = [.intrinsicContentSize]
        panel.contentView = hosting
        self.panel = panel
        self.hosting = hosting
        return panel
    }

    /// Positions the panel just below the caret (AX coords → Cocoa coords), clamped on-screen.
    private func layout(_ panel: NSPanel) {
        guard let hosting else { return }
        hosting.layoutSubtreeIfNeeded()
        let size = hosting.fittingSize
        let primaryHeight = NSScreen.screens.first?.frame.height ?? 0

        var origin: CGPoint
        if let anchor {
            let below = CGPoint(x: anchor.minX - 18, y: primaryHeight - anchor.maxY - size.height - 2)
            origin = below
            if let screen = screen(containing: CGPoint(x: anchor.midX, y: primaryHeight - anchor.midY)), below.y < screen.visibleFrame.minY {
                origin.y = primaryHeight - anchor.minY + 2   // no room below: go above the caret
            }
        } else {
            let mouse = NSEvent.mouseLocation
            let frame = (screen(containing: mouse) ?? NSScreen.main)?.visibleFrame ?? .zero
            origin = CGPoint(x: frame.midX - size.width / 2, y: frame.maxY - size.height - 24)
        }

        if let screen = screen(containing: CGPoint(x: origin.x + size.width / 2, y: origin.y + size.height / 2)) ?? NSScreen.main {
            let v = screen.visibleFrame
            origin.x = min(max(origin.x, v.minX + 8), v.maxX - size.width - 8)
            origin.y = min(max(origin.y, v.minY + 8), v.maxY - size.height - 8)
        }
        panel.setFrame(NSRect(origin: origin, size: size), display: true)
    }

    private func screen(containing point: CGPoint) -> NSScreen? {
        NSScreen.screens.first { $0.frame.contains(point) }
    }
}
