import SwiftUI

/// Liquid-glass design tokens. Dark, cinematic, vermilion-accented — inspired by
/// Apple's macOS "Liquid Glass" language with Zaply/Stremio-style depth.
enum Theme {
    // Canvas
    static let canvasTop = Color(red: 0.047, green: 0.043, blue: 0.078)   // #0C0B14 deep indigo-black
    static let canvasBottom = Color(red: 0.03, green: 0.03, blue: 0.035)  // near black

    // Accent (VaultIndex vermilion)
    static let accent = Color(red: 0.94, green: 0.38, blue: 0.19)         // #F06030
    static let accentSoft = Color(red: 0.94, green: 0.38, blue: 0.19).opacity(0.16)
    static let accentGlow = Color(red: 1.0, green: 0.45, blue: 0.25)

    // Text
    static let textPrimary = Color(red: 0.96, green: 0.95, blue: 0.93)
    static let textSecondary = Color.white.opacity(0.58)
    static let textTertiary = Color.white.opacity(0.36)

    // Semantic
    static let emerald = Color(red: 0.29, green: 0.87, blue: 0.60)
    static let amber = Color(red: 0.94, green: 0.71, blue: 0.30)
    static let sky = Color(red: 0.42, green: 0.72, blue: 1.0)

    // Glass
    static let hairline = Color.white.opacity(0.09)
    static let hairlineStrong = Color.white.opacity(0.16)

    static var canvasGradient: LinearGradient {
        LinearGradient(
            colors: [canvasTop, canvasBottom],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    }

    static var accentGradient: LinearGradient {
        LinearGradient(
            colors: [accentGlow, accent],
            startPoint: .topLeading, endPoint: .bottomTrailing
        )
    }
}

// MARK: - Glass surface modifier

struct GlassPanel: ViewModifier {
    var cornerRadius: CGFloat = 18
    var tint: Color = .white
    var strong: Bool = false

    func body(content: Content) -> some View {
        content
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(tint.opacity(strong ? 0.07 : 0.035))
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(
                        LinearGradient(
                            colors: [Theme.hairlineStrong, Theme.hairline],
                            startPoint: .top, endPoint: .bottom
                        ),
                        lineWidth: 1
                    )
            )
            .shadow(color: .black.opacity(0.35), radius: 22, x: 0, y: 14)
    }
}

extension View {
    func glassPanel(cornerRadius: CGFloat = 18, tint: Color = .white, strong: Bool = false) -> some View {
        modifier(GlassPanel(cornerRadius: cornerRadius, tint: tint, strong: strong))
    }
}

// MARK: - Accent pill button style

struct AccentButtonStyle: ButtonStyle {
    var filled: Bool = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 13, weight: .semibold))
            .padding(.horizontal, 16).padding(.vertical, 9)
            .foregroundStyle(filled ? Color.white : Theme.accent)
            .background(
                filled ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Theme.accentSoft),
                in: Capsule()
            )
            .overlay(Capsule().strokeBorder(Theme.accent.opacity(filled ? 0 : 0.4), lineWidth: 1))
            .scaleEffect(configuration.isPressed ? 0.96 : 1)
            .opacity(configuration.isPressed ? 0.85 : 1)
            .animation(.spring(response: 0.3, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

// MARK: - Helpers

func formatBytes(_ bytes: Int) -> String {
    guard bytes > 0 else { return "—" }
    let units = ["B", "KB", "MB", "GB", "TB"]
    var v = Double(bytes); var i = 0
    while v >= 1024 && i < units.count - 1 { v /= 1024; i += 1 }
    return i >= 2 ? String(format: "%.2f %@", v, units[i]) : String(format: "%.0f %@", v, units[i])
}

func formatCount(_ n: Int) -> String {
    if n >= 1_000_000 { return String(format: "%.1fM", Double(n) / 1_000_000) }
    if n >= 1_000 { return String(format: "%.1fK", Double(n) / 1_000) }
    return "\(n)"
}
