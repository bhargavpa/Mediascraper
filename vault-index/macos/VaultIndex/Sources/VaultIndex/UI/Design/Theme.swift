import SwiftUI

/// D3 Motion Pro design tokens with two neutral, zero-tint themes:
/// Dark Studio (#09090B / #141417 / #1C1C20) paired with Royal Signal Blue (#2563EB / #3B82F6),
/// and Daylight Bento (#F7F7F5 / #EEEEEA / #FFFFFF) with editorial ink contrast.
enum ThemeKit {
    nonisolated(unsafe) static var current: AppTheme = .dark

    // Neutral surfaces (zero blue cast on cards/windows)
    static var canvasTop: Color    { current == .dark ? Color(hex: 0x09090B) : Color(hex: 0xF7F7F5) }
    static var canvasBottom: Color { current == .dark ? Color(hex: 0x09090B) : Color(hex: 0xEEEEEA) }
    static var windowBg: Color     { current == .dark ? Color(hex: 0x0F0F12) : Color(hex: 0xEEEEEA) }
    static var cardBg: Color       { current == .dark ? Color(hex: 0x141417) : Color(hex: 0xFFFFFF) }
    static var elevatedBg: Color   { current == .dark ? Color(hex: 0x1C1C20) : Color(hex: 0xFFFFFF) }
    static var inputBg: Color      { current == .dark ? Color(hex: 0x101014) : Color(hex: 0xFFFFFF) }

    // Hero accent: Royal Signal Blue
    static var accent: Color       { current == .dark ? Color(hex: 0x2563EB) : Color(hex: 0x2F5BFF) }
    static var accentSoft: Color   { current == .dark ? Color(hex: 0x2563EB).opacity(0.16) : Color(hex: 0xEEF2FF) }
    static var accentGlow: Color   { current == .dark ? Color(hex: 0x3B82F6) : Color(hex: 0x2563EB) }

    // Text hierarchy
    static var textPrimary: Color   { current == .dark ? Color(hex: 0xF4F4F5) : Color(hex: 0x141416) }
    static var textSecondary: Color { current == .dark ? Color(hex: 0x9095A2) : Color(hex: 0x5C5C58) }
    static var textTertiary: Color  { current == .dark ? Color(hex: 0x5A6070) : Color(hex: 0x8B8B87) }

    // Domain semantic accents (reserved cleanly)
    static var emerald: Color { current == .dark ? Color(hex: 0x22C55E) : Color(hex: 0x059669) }
    static var amber: Color   { Color(hex: 0xF59E0B) }
    static var sky: Color     { current == .dark ? Color(hex: 0x3B82F6) : Color(hex: 0x2563EB) }
    static var rose: Color    { Color(hex: 0xE11D48) }
    static var teal: Color    { current == .dark ? Color(hex: 0x14B8A6) : Color(hex: 0x0D9488) }
    static var indigo: Color  { Color(hex: 0x6366F1) }

    // Hairline borders & depth
    static var hairline: Color       { current == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.07) }
    static var hairlineStrong: Color { current == .dark ? Color.white.opacity(0.14) : Color.black.opacity(0.13) }
    static var panelTint: Color      { current == .dark ? Color.white : Color.black }
    static var glassMaterial: Material { current == .dark ? .ultraThinMaterial : .regularMaterial }

    static var canvasGradient: LinearGradient {
        LinearGradient(colors: [canvasTop, canvasBottom], startPoint: .top, endPoint: .bottom)
    }
    static var accentGradient: LinearGradient {
        LinearGradient(colors: [accentGlow, accent], startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

/// D3 Motion physical spring presets (semi-implicit stiffness & damping matched cleanly in SwiftUI).
enum D3Spring {
    static let follow = Animation.interpolatingSpring(stiffness: 900, damping: 50)
    static let settle = Animation.interpolatingSpring(stiffness: 280, damping: 22)
    static let soft   = Animation.interpolatingSpring(stiffness: 260, damping: 24)
    static let lead   = Animation.interpolatingSpring(stiffness: 620, damping: 36)
    static let trail  = Animation.interpolatingSpring(stiffness: 190, damping: 19)
    static let pop    = Animation.interpolatingSpring(stiffness: 520, damping: 16)
    static let fade   = Animation.interpolatingSpring(stiffness: 420, damping: 32)
}

/// Concentric radius scale: innerRadius = max(4, outerRadius - padding).
enum D3Radius {
    static let card: CGFloat = 22
    static let sheet: CGFloat = 20
    static let panel: CGFloat = 16
    static let tile: CGFloat = 12
    static let row: CGFloat = 10
    static let sm: CGFloat = 8
    static let pill: CGFloat = 999

    static func concentric(outer: CGFloat, padding: CGFloat) -> CGFloat {
        max(4, outer - padding)
    }
}

/// Back-compat shim so all `Theme.xxx` tokens resolve to D3 Motion Studio tokens.
enum Theme {
    static var canvasTop: Color { ThemeKit.canvasTop }
    static var canvasBottom: Color { ThemeKit.canvasBottom }
    static var windowBg: Color { ThemeKit.windowBg }
    static var cardBg: Color { ThemeKit.cardBg }
    static var elevatedBg: Color { ThemeKit.elevatedBg }
    static var inputBg: Color { ThemeKit.inputBg }
    static var accent: Color { ThemeKit.accent }
    static var accentSoft: Color { ThemeKit.accentSoft }
    static var accentGlow: Color { ThemeKit.accentGlow }
    static var textPrimary: Color { ThemeKit.textPrimary }
    static var textSecondary: Color { ThemeKit.textSecondary }
    static var textTertiary: Color { ThemeKit.textTertiary }
    static var emerald: Color { ThemeKit.emerald }
    static var amber: Color { ThemeKit.amber }
    static var sky: Color { ThemeKit.sky }
    static var rose: Color { ThemeKit.rose }
    static var teal: Color { ThemeKit.teal }
    static var indigo: Color { ThemeKit.indigo }
    static var hairline: Color { ThemeKit.hairline }
    static var hairlineStrong: Color { ThemeKit.hairlineStrong }
    static var canvasGradient: LinearGradient { ThemeKit.canvasGradient }
    static var accentGradient: LinearGradient { ThemeKit.accentGradient }
}

extension Color {
    init(hex: UInt32, opacity: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b, opacity: opacity)
    }
}

// MARK: - D3 Studio Card Surface Modifier

struct GlassPanel: ViewModifier {
    var cornerRadius: CGFloat = D3Radius.panel
    var strong: Bool = false

    func body(content: Content) -> some View {
        let bgColor = strong ? ThemeKit.elevatedBg : ThemeKit.cardBg
        content
            .background(bgColor, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(
                        LinearGradient(
                            colors: [
                                strong ? ThemeKit.hairlineStrong : ThemeKit.hairline,
                                ThemeKit.hairline.opacity(0.6)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        ),
                        lineWidth: 1
                    )
                    .allowsHitTesting(false)
            )
            .shadow(
                color: .black.opacity(ThemeKit.current == .dark ? (strong ? 0.36 : 0.22) : (strong ? 0.08 : 0.04)),
                radius: strong ? 18 : 10,
                x: 0,
                y: strong ? 8 : 3
            )
    }
}

extension View {
    func glassPanel(cornerRadius: CGFloat = D3Radius.panel, tint: Color = .white, strong: Bool = false) -> some View {
        modifier(GlassPanel(cornerRadius: cornerRadius, strong: strong))
    }
}

// MARK: - Tactile Accent & Ink Button Styles

struct AccentButtonStyle: ButtonStyle {
    var filled: Bool = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 12.5, weight: .semibold))
            .padding(.horizontal, 14).padding(.vertical, 8)
            .foregroundStyle(filled ? Color.white : ThemeKit.textPrimary)
            .background(
                filled ? AnyShapeStyle(ThemeKit.accentGradient) : AnyShapeStyle(ThemeKit.elevatedBg),
                in: Capsule()
            )
            .overlay(
                Capsule().strokeBorder(
                    filled ? ThemeKit.accentGlow.opacity(0.35) : ThemeKit.hairlineStrong,
                    lineWidth: 1
                )
            )
            .scaleEffect(configuration.isPressed ? 0.96 : 1)
            .opacity(configuration.isPressed ? 0.88 : 1)
            .animation(D3Spring.pop, value: configuration.isPressed)
    }
}

// MARK: - Formatting Helpers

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
