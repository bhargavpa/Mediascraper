import SwiftUI

struct SidebarView: View {
    @EnvironmentObject var vm: VaultViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // Brand
            HStack(spacing: 11) {
                ZStack {
                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                        .fill(Theme.accentGradient)
                        .frame(width: 38, height: 38)
                        .shadow(color: Theme.accent.opacity(0.5), radius: 10, y: 3)
                    Image(systemName: "square.stack.3d.down.right.fill")
                        .font(.system(size: 17, weight: .bold))
                        .foregroundStyle(.white)
                }
                VStack(alignment: .leading, spacing: 1) {
                    Text("VaultIndex")
                        .font(.system(size: 16, weight: .bold, design: .rounded))
                        .foregroundStyle(Theme.textPrimary)
                    Text("Archive.org")
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundStyle(Theme.textTertiary)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 26)
            .padding(.bottom, 26)

            // Nav items
            VStack(spacing: 4) {
                ForEach(NavSection.allCases) { section in
                    NavButton(
                        section: section,
                        isActive: vm.nav == section,
                        badge: badgeCount(for: section)
                    ) {
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                            vm.nav = section
                            vm.selectedItem = nil
                        }
                    }
                }
            }
            .padding(.horizontal, 12)

            Spacer()

            // Footer — active collection chip
            VStack(alignment: .leading, spacing: 8) {
                Text("ACTIVE COLLECTION")
                    .font(.system(size: 9.5, weight: .semibold))
                    .tracking(0.8)
                    .foregroundStyle(Theme.textTertiary)
                HStack(spacing: 8) {
                    Image(systemName: "square.stack.3d.up.fill")
                        .font(.system(size: 11))
                        .foregroundStyle(Theme.accent)
                    Text(vm.activeBucket.name)
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                        .lineLimit(1)
                    Spacer()
                    Text("\(vm.activeBucket.tracks.count)")
                        .font(.system(size: 11, weight: .bold).monospacedDigit())
                        .foregroundStyle(Theme.textSecondary)
                }
                .padding(.horizontal, 12).padding(.vertical, 10)
                .glassPanel(cornerRadius: 12)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 12)

            // Theme toggle (Dark / Paper)
            Button {
                withAnimation(.spring(response: 0.35, dampingFraction: 0.8)) { vm.toggleTheme() }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: vm.appTheme.symbol)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(Theme.accent)
                    Text(vm.appTheme == .dark ? "Dark Theme" : "Paper Theme")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                    Spacer()
                    Image(systemName: "arrow.left.arrow.right")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(Theme.textTertiary)
                }
                .padding(.horizontal, 12).padding(.vertical, 9)
                .glassPanel(cornerRadius: 12)
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 16)
            .padding(.bottom, 14)

            Text("No account · No tracking · Local only")
                .font(.system(size: 9.5, weight: .medium))
                .foregroundStyle(Theme.textTertiary)
                .padding(.horizontal, 20)
                .padding(.bottom, 16)
        }
        .frame(maxHeight: .infinity, alignment: .top)
        .background(ThemeKit.glassMaterial.opacity(0.4))
        .overlay(alignment: .trailing) {
            Rectangle().fill(Theme.hairline).frame(width: 1)
        }
    }
    private func badgeCount(for section: NavSection) -> Int {
        switch section {
        case .downloads: return vm.activeDownloadCount
        case .folders: return vm.state.folders.count
        case .collections: return vm.activeBucket.tracks.count
        default: return 0
        }
    }
}

private struct NavButton: View {
    let section: NavSection
    let isActive: Bool
    var badge: Int = 0
    let action: () -> Void
    @State private var hovering = false

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: section.symbol)
                    .font(.system(size: 14, weight: .semibold))
                    .frame(width: 20)
                    .foregroundStyle(isActive ? Theme.accent : Theme.textSecondary)
                Text(section.label)
                    .font(.system(size: 13.5, weight: isActive ? .semibold : .medium))
                    .foregroundStyle(isActive ? Theme.textPrimary : Theme.textSecondary)
                Spacer()
                if badge > 0 {
                    Text("\(badge)")
                        .font(.system(size: 10.5, weight: .bold).monospacedDigit())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Theme.accentGradient, in: Capsule())
                }
            }
            .padding(.horizontal, 12).padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 11, style: .continuous)
                    .fill(isActive ? Theme.accentSoft : (hovering ? Color.white.opacity(0.05) : .clear))
            )
            .overlay(alignment: .leading) {
                if isActive {
                    Capsule().fill(Theme.accentGradient)
                        .frame(width: 3, height: 18)
                        .offset(x: -4)
                }
            }
        }
        .buttonStyle(.plain)
        .onHover { hovering = $0 }
    }
}
