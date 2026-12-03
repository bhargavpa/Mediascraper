import SwiftUI

@main
struct VaultIndexApp: App {
    @StateObject private var vm = VaultViewModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(vm)
                .frame(minWidth: 1040, minHeight: 680)
                .preferredColorScheme(vm.appTheme == .dark ? .dark : .light)
        }
        .windowStyle(.hiddenTitleBar)
        .windowToolbarStyle(.unifiedCompact)
        .defaultSize(width: 1280, height: 820)
    }
}

struct RootView: View {
    @EnvironmentObject var vm: VaultViewModel

    var body: some View {
        ZStack {
            Theme.canvasGradient.ignoresSafeArea()
            // Ambient accent glow blobs for depth (decorative — must not block clicks)
            RadialGradient(colors: [Theme.accent.opacity(0.18), .clear], center: .topLeading, startRadius: 2, endRadius: 520)
                .ignoresSafeArea()
                .blendMode(.screen)
                .allowsHitTesting(false)
            RadialGradient(colors: [Theme.sky.opacity(0.10), .clear], center: .bottomTrailing, startRadius: 2, endRadius: 600)
                .ignoresSafeArea()
                .blendMode(.screen)
                .allowsHitTesting(false)

            HStack(spacing: 0) {
                SidebarView()
                    .frame(width: 236)
                ContentHost()
            }

            if let url = vm.nowPlayingURL {
                PlayerOverlay(url: url, title: vm.nowPlayingTitle)
                    .transition(.opacity.combined(with: .scale(scale: 0.98)))
            }
        }
        .animation(.spring(response: 0.4, dampingFraction: 0.85), value: vm.nowPlayingURL)
        .animation(.easeInOut(duration: 0.35), value: vm.appTheme)
        .overlay(alignment: .bottom) {
            if let banner = vm.statusBanner {
                StatusToast(text: banner)
                    .padding(.bottom, 20)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .task {
                        try? await Task.sleep(nanoseconds: 3_200_000_000)
                        withAnimation { vm.statusBanner = nil }
                    }
            }
        }
        .animation(.spring(response: 0.4, dampingFraction: 0.85), value: vm.statusBanner)
    }
}

struct ContentHost: View {
    @EnvironmentObject var vm: VaultViewModel
    var body: some View {
        ZStack {
            switch vm.nav {
            case .search: SearchView()
            case .collections: CollectionsView()
            case .favorites: FavoritesView()
            case .settings: SettingsView()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

struct StatusToast: View {
    let text: String
    var body: some View {
        HStack(spacing: 10) {
            Circle().fill(Theme.accentGradient).frame(width: 7, height: 7)
            Text(text)
                .font(.system(size: 12.5, weight: .medium))
                .foregroundStyle(Theme.textPrimary)
                .lineLimit(2)
        }
        .padding(.horizontal, 18).padding(.vertical, 12)
        .glassPanel(cornerRadius: 14, strong: true)
        .frame(maxWidth: 520)
    }
}
