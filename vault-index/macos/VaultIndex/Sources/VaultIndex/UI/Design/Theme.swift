import SwiftUI

/// Liquid-glass design tokens with two themes: Dark (cinematic indigo-black) and
/// Paper (warm parchment light). Current theme is a global so views re-render on switch.
enum ThemeKit {
    nonisolated(unsafe) static var current: AppTheme = .dark

    static var canvasTop: Color   { current == .dark ? Color(red: 0.047, green: 0.043, blue: 0.078) : Color(red: 0.965, green: 0.949, blue: 0.918) }
    static var canvasBottom: Color { current == .dark ? Color(red: 0.03, green: 0.03, blue: 0.035) : Color(red: 0.925, green: 0.906, blue: 0.863) }

    static var accent: Color      { current == .dark ? Color(red: 0.94, green: 0.38, blue: 0.19) : Color(red: 0.72, green: 0.20, blue: 0.06) }
    static var accentSoft: Color  { accent.opacity(current == .dark ? 0.16 : 0.12) }
    static var accentGlow: Color  { current == .dark ? Color(red: 1.0, green: 0.45, blue: 0.25) : Color(red: 0.88, green: 0.30, blue: 0.10) }

    static var textPrimary: Color   { current == .dark ? Color(red: 0.96, green: 0.95, blue: 0.93) : Color(red: 0.086, green: 0.082, blue: 0.075) }
    static var textSecondary: Color { current == .dark ? Color.white.opacity(0.58) : Color(red: 0.34, green: 0.33, blue: 0.30) }
    static var textTertiary: Color  { current == .dark ? Color.white.opacity(0.36) : Color(red: 0.54, green: 0.52, blue: 0.47) }

    static var emerald: Color { current == .dark ? Color(red: 0.29, green: 0.87, blue: 0.60) : Color(red: 0.07, green: 0.41, blue: 0.29) }
    static var amber: Color   { Color(red: 0.94, green: 0.71, blue: 0.30) }
    static var sky: Color     { current == .dark ? Color(red: 0.42, green: 0.72, blue: 1.0) : Color(red: 0.07, green: 0.35, blue: 0.59) }

    static var hairline: Color       { current == .dark ? Color.white.opacity(0.09) : Color.black.opacity(0.08) }
    static var hairlineStrong: Color { current == .dark ? Color.white.opacity(0.16) : Color.black.opacity(0.14) }
    static var panelTint: Color      { current == .dark ? Color.white : Color(red: 0.99, green: 0.98, blue: 0.96) }
    static var glassMaterial: Material { current == .dark ? .ultraThinMaterial : .regularMaterial }

    static var canvasGradient: LinearGradient {
        LinearGradient(colors: [canvasTop, canvasBottom], startPoint: .topLeading, endPoint: .bottomTrailing)
    }
    static var accentGradient: LinearGradient {
        LinearGradient(colors: [accentGlow, accent], startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

/// Back-compat shim so existing `Theme.xxx` references keep working.
enum Theme {
    static var canvasTop: Color { ThemeKit.canvasTop }
    static var canvasBottom: Color { ThemeKit.canvasBottom }
    static var accent: Color { ThemeKit.accent }
    static var accentSoft: Color { ThemeKit.accentSoft }
    static var accentGlow: Color { ThemeKit.accentGlow }
    static var textPrimary: Color { ThemeKit.textPrimary }
    static var textSecondary: Color { ThemeKit.textSecondary }
    static var textTertiary: Color { ThemeKit.textTertiary }
    static var emerald: Color { ThemeKit.emerald }
    static var amber: Color { ThemeKit.amber }
    static var sky: Color { ThemeKit.sky }
    static var hairline: Color { ThemeKit.hairline }
    static var hairlineStrong: Color { ThemeKit.hairlineStrong }
    static var canvasGradient: LinearGradient { ThemeKit.canvasGradient }
    static var accentGradient: LinearGradient { ThemeKit.accentGradient }
}

// MARK: - Glass surface modifier

struct GlassPanel: ViewModifier {
    var cornerRadius: CGFloat = 18
    var strong: Bool = false

    func body(content: Content) -> some View {
        content
            .background(ThemeKit.glassMaterial, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(ThemeKit.panelTint.opacity(strong ? 0.07 : 0.035))
                    .allowsHitTesting(false)
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(
                        LinearGradient(colors: [ThemeKit.hairlineStrong, ThemeKit.hairline], startPoint: .top, endPoint: .bottom),
                        lineWidth: 1
                    )
                    .allowsHitTesting(false)
            )
            .shadow(color: .black.opacity(ThemeKit.current == .dark ? 0.35 : 0.12), radius: 22, x: 0, y: 14)
    }
}

extension View {
    func glassPanel(cornerRadius: CGFloat = 18, tint: Color = .white, strong: Bool = false) -> some View {
        modifier(GlassPanel(cornerRadius: cornerRadius, strong: strong))
    }
}

// MARK: - Accent pill button style

struct AccentButtonStyle: ButtonStyle {
    var filled: Bool = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 13, weight: .semibold))
            .padding(.horizontal, 16).padding(.vertical, 9)
            .foregroundStyle(filled ? Color.white : ThemeKit.accent)
            .background(
                filled ? AnyShapeStyle(ThemeKit.accentGradient) : AnyShapeStyle(ThemeKit.accentSoft),
                in: Capsule()
            )
            .overlay(Capsule().strokeBorder(ThemeKit.accent.opacity(filled ? 0 : 0.4), lineWidth: 1))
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

