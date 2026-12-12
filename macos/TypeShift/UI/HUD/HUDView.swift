import SwiftUI

/// The floating transform pill: working → success (with Undo) / failure (with an action).
struct HUDView: View {
    let model: HUDModel

    var body: some View {
        ZStack {
            if let phase = model.phase {
                pill(phase)
                    .transition(.materialize)
                    .id(phaseKey(phase))
            }
        }
        .padding(18)   // room for the glass shadow inside the transparent panel
        .fixedSize()
    }

    @ViewBuilder
    private func pill(_ phase: HUDPhase) -> some View {
        HStack(spacing: Tokens.Space.s + 2) {
            leading(phase)
            Text(title(phase))
                .textStyle(Tokens.Typography.label)
                .foregroundStyle(Tokens.Palette.textPrimary)
                .lineLimit(2)
                .frame(maxWidth: 280, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
            trailing(phase)
        }
        .padding(.leading, Tokens.Space.m + 2)
        .padding(.trailing, Tokens.Space.s + 2)
        .padding(.vertical, Tokens.Space.s + 1)
        .frame(minHeight: 40)
        .glassSurface(.floating, in: Capsule(style: .continuous))
        .accessibilityElement(children: .contain)
    }

    @ViewBuilder
    private func leading(_ phase: HUDPhase) -> some View {
        switch phase {
        case .working(_, let symbol):
            Image(systemName: symbol)
                .symbolRenderingMode(.hierarchical)
                .foregroundStyle(Tokens.Palette.accent)
                .symbolEffect(.pulse, options: .repeating)
                .font(.system(size: 14, weight: .semibold))
                .accessibilityHidden(true)
        case .success:
            Image(systemName: "checkmark.circle.fill")
                .foregroundStyle(Tokens.Palette.success)
                .font(.system(size: 15, weight: .semibold))
                .symbolEffect(.bounce, value: true)
                .accessibilityHidden(true)
        case .info(_, let symbol):
            Image(systemName: symbol)
                .foregroundStyle(Tokens.Palette.accent)
                .font(.system(size: 14, weight: .semibold))
                .accessibilityHidden(true)
        case .failure:
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(Tokens.Palette.warning)
                .font(.system(size: 14, weight: .semibold))
                .accessibilityHidden(true)
        }
    }

    @ViewBuilder
    private func trailing(_ phase: HUDPhase) -> some View {
        switch phase {
        case .working:
            Button {
                model.onCancel?()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 10, weight: .bold))
                    .frame(width: 22, height: 22)
            }
            .buttonStyle(.plain)
            .foregroundStyle(Tokens.Palette.textSecondary)
            .help("Cancel (Esc)")
            .accessibilityLabel("Cancel")
        case .success(_, let canUndo) where canUndo:
            Button("Undo") { model.onUndo?() }
                .buttonStyle(.glass)
                .controlSize(.small)
        case .failure(_, let actionTitle?):
            Button(actionTitle) { model.onAction?() }
                .buttonStyle(.glassProminent)
                .controlSize(.small)
        default:
            EmptyView()
        }
    }

    private func title(_ phase: HUDPhase) -> String {
        switch phase {
        case .working(let title, _): "\(title)…"
        case .success(let title, _): title
        case .info(let message, _): message
        case .failure(let message, _): message
        }
    }

    /// Changing identity between phase kinds lets the pill re-materialize; text updates within a
    /// kind animate in place.
    private func phaseKey(_ phase: HUDPhase) -> String {
        switch phase {
        case .working: "working"
        case .success: "success"
        case .info: "info"
        case .failure: "failure"
        }
    }
}
