import SwiftUI

struct SidebarView: View {
    @EnvironmentObject var vm: VaultViewModel
    @Namespace private var activeNavSpace

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // Studio Brand Header
            HStack(spacing: 11) {
                ZStack {
                    RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                        .fill(Theme.accentGradient)
                        .frame(width: 36, height: 36)
                        .shadow(color: Theme.accent.opacity(0.45), radius: 10, y: 3)
                    Image(systemName: "square.stack.3d.down.right.fill")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.white)
                }
                VStack(alignment: .leading, spacing: 1) {
                    Text("VaultIndex")
                        .font(.system(size: 15.5, weight: .bold, design: .rounded))
                        .tracking(-0.3)
                        .foregroundStyle(Theme.textPrimary)
                    HStack(spacing: 5) {
                        Circle().fill(Theme.emerald).frame(width: 5.5, height: 5.5)
                        Text("Archive.org Studio")
                            .font(.system(size: 10.5, weight: .medium))
                            .foregroundStyle(Theme.textSecondary)
                    }
                }
            }
            .padding(.horizontal, 18)
            .padding(.top, 22)
            .padding(.bottom, 16)

            // Quick Command Palette Trigger (⌘K)
            Button {
                withAnimation(D3Spring.soft) { vm.showCommandPalette = true }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(Theme.textTertiary)
                    Text("Quick Jump…")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(Theme.textSecondary)
                    Spacer()
                    Text("⌘K")
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .foregroundStyle(Theme.textTertiary)
                        .padding(.horizontal, 5.5)
                        .padding(.vertical, 2)
                        .background(Theme.hairline, in: RoundedRectangle(cornerRadius: 5, style: .continuous))
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(Theme.cardBg, in: RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                        .strokeBorder(Theme.hairline, lineWidth: 1)
                )
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 14)
            .padding(.bottom, 16)
            .help("Open Command Palette (⌘K)")

            // Gliding Spring Navigation Rail
            VStack(spacing: 4) {
                ForEach(NavSection.allCases) { section in
                    NavButton(
                        section: section,
                        isActive: vm.nav == section,
                        badge: badgeCount(for: section),
                        namespace: activeNavSpace
                    ) {
                        withAnimation(D3Spring.lead) {
                            vm.nav = section
                            vm.selectedItem = nil
                        }
                    }
                }
            }
            .padding(.horizontal, 12)

            Spacer()

            // Active Collection & Folders Telemetry Card
            VStack(alignment: .leading, spacing: 8) {
                Text("ACTIVE WORKSPACE")
                    .font(.system(size: 9.5, weight: .bold))
                    .tracking(0.9)
                    .foregroundStyle(Theme.textTertiary)

                VStack(spacing: 6) {
                    Button {
                        withAnimation(D3Spring.soft) { vm.nav = .collections }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "square.stack.3d.up.fill")
                                .font(.system(size: 11))
                                .foregroundStyle(Theme.accentGlow)
                            Text(vm.activeBucket.name)
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Theme.textPrimary)
                                .lineLimit(1)
                            Spacer()
                            Text("\(vm.activeBucket.tracks.count)")
                                .font(.system(size: 11, weight: .bold).monospacedDigit())
                                .foregroundStyle(Theme.textPrimary)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 1.5)
                                .background(Theme.accentSoft, in: Capsule())
                        }
                    }
                    .buttonStyle(.plain)

                    Divider().overlay(Theme.hairline)

                    Button {
                        withAnimation(D3Spring.soft) { vm.nav = .folders }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "folder.fill")
                                .font(.system(size: 11))
                                .foregroundStyle(Theme.teal)
                            Text("Curated Songs")
                                .font(.system(size: 11.5, weight: .medium))
                                .foregroundStyle(Theme.textSecondary)
                            Spacer()
                            Text("\(vm.totalFolderTracksCount)")
                                .font(.system(size: 10.5, weight: .semibold).monospacedDigit())
                                .foregroundStyle(Theme.teal)
                        }
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 11)
                .padding(.vertical, 9)
                .glassPanel(cornerRadius: D3Radius.tile)
            }
            .padding(.horizontal, 14)
            .padding(.bottom, 10)

            // Studio Theme Switcher
            Button {
                withAnimation(D3Spring.soft) { vm.toggleTheme() }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: vm.appTheme.symbol)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(vm.appTheme == .dark ? Theme.accentGlow : Theme.amber)
                    Text(vm.appTheme == .dark ? "Studio Dark" : "Daylight Paper")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                    Spacer()
                    Image(systemName: "arrow.left.arrow.right")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(Theme.textTertiary)
                }
                .padding(.horizontal, 12).padding(.vertical, 8.5)
                .glassPanel(cornerRadius: D3Radius.row)
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 14)
            .padding(.bottom, 12)

            Text("Local-first · Zero tracking · D3 Motion")
                .font(.system(size: 9.5, weight: .medium))
                .foregroundStyle(Theme.textTertiary)
                .padding(.horizontal, 18)
                .padding(.bottom, 14)
        }
        .frame(maxHeight: .infinity, alignment: .top)
        .background(Theme.windowBg)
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
    let namespace: Namespace.ID
    let action: () -> Void
    @State private var hovering = false

    var body: some View {
        Button(action: action) {
            HStack(spacing: 11) {
                Image(systemName: section.symbol)
                    .font(.system(size: 13.5, weight: .semibold))
                    .frame(width: 20)
                    .foregroundStyle(isActive ? Theme.accentGlow : (hovering ? Theme.textPrimary : Theme.textSecondary))
                Text(section.label)
                    .font(.system(size: 13, weight: isActive ? .semibold : .medium))
                    .foregroundStyle(isActive ? Theme.textPrimary : (hovering ? Theme.textPrimary : Theme.textSecondary))
                Spacer()
                if badge > 0 {
                    Text("\(badge)")
                        .font(.system(size: 10.5, weight: .bold).monospacedDigit())
                        .foregroundStyle(isActive ? .white : Theme.textSecondary)
                        .padding(.horizontal, 6.5)
                        .padding(.vertical, 2)
                        .background(
                            isActive ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Theme.hairline),
                            in: Capsule()
                        )
                }
            }
            .padding(.horizontal, 12).padding(.vertical, 9)
            .background {
                if isActive {
                    RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                        .fill(Theme.elevatedBg)
                        .overlay(
                            RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                                .strokeBorder(Theme.accent.opacity(0.42), lineWidth: 1)
                        )
                        .matchedGeometryEffect(id: "ACTIVE_NAV_PILL", in: namespace)
                } else if hovering {
                    RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                        .fill(Theme.hairline.opacity(0.6))
                }
            }
            .overlay(alignment: .leading) {
                if isActive {
                    Capsule().fill(Theme.accentGradient)
                        .frame(width: 3, height: 18)
                        .offset(x: -3)
                        .matchedGeometryEffect(id: "ACTIVE_NAV_BAR", in: namespace)
                }
            }
            .contentShape(RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous))
        }
        .buttonStyle(.plain)
        .onHover { hovering = $0 }
        .animation(D3Spring.settle, value: hovering)
    }
}
