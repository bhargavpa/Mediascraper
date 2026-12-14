import SwiftUI

/// D3 Motion Morph Island: smoothly morphs between live now-playing HUD pill, active 8-thread download progress pill,
/// and expanded quick-control card using `D3Spring.soft` & concentric radii.
struct D3MorphIsland: View {
    @EnvironmentObject var vm: VaultViewModel
    @State private var expanded = false
    @State private var eqTick = false

    private var activeDownload: DownloadTaskItem? {
        vm.downloads.first { $0.status == .downloading || $0.status == .preparing }
    }

    private var isVisible: Bool {
        vm.nowPlayingURL != nil || activeDownload != nil
    }

    var body: some View {
        if isVisible {
            islandContent
                .padding(.horizontal, expanded ? 16 : 12)
                .padding(.vertical, expanded ? 12 : 7)
                .frame(width: expanded ? 330 : nil, alignment: .leading)
                .background(
                    Color(hex: ThemeKit.current == .dark ? 0x111114 : 0xFFFFFF),
                    in: RoundedRectangle(cornerRadius: expanded ? D3Radius.panel : 999, style: .continuous)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: expanded ? D3Radius.panel : 999, style: .continuous)
                        .strokeBorder(Theme.hairlineStrong, lineWidth: 1)
                )
                .shadow(color: .black.opacity(ThemeKit.current == .dark ? 0.45 : 0.14), radius: 22, y: 10)
                .animation(D3Spring.soft, value: expanded)
                .transition(.scale(scale: 0.9, anchor: .topTrailing).combined(with: .opacity))
                .onHover { over in
                    withAnimation(D3Spring.soft) { expanded = over }
                }
                .onAppear {
                    withAnimation(.easeInOut(duration: 0.55).repeatForever(autoreverses: true)) {
                        eqTick = true
                    }
                }
        }
    }

    @ViewBuilder
    private var islandContent: some View {
        if let dl = activeDownload, vm.nowPlayingURL == nil {
            VStack(alignment: .leading, spacing: expanded ? 8 : 0) {
                HStack(spacing: 9) {
                    ZStack {
                        Circle()
                            .stroke(Theme.hairlineStrong, lineWidth: 2.2)
                        Circle()
                            .trim(from: 0, to: max(0.06, dl.progress))
                            .stroke(Theme.accent, style: StrokeStyle(lineWidth: 2.2, lineCap: .round))
                            .rotationEffect(.degrees(-90))
                    }
                    .frame(width: 16, height: 16)

                    Text(dl.fileName)
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                        .lineLimit(1)

                    Spacer(minLength: 6)

                    Text("\(Int(dl.progress * 100))%")
                        .font(.system(size: 11, weight: .bold).monospacedDigit())
                        .foregroundStyle(Theme.accentGlow)
                }

                if expanded {
                    HStack(spacing: 8) {
                        let speed = dl.speedBytesPerSec > 0 ? String(format: "%.1f MB/s", dl.speedBytesPerSec / 1_048_576) : "Probing…"
                        Text("\(speed) · \(dl.threadCount)× threads")
                            .font(.system(size: 10.5).monospacedDigit())
                            .foregroundStyle(Theme.textSecondary)
                        Spacer()
                        Button("Downloads →") {
                            withAnimation(D3Spring.soft) { vm.nav = .downloads }
                        }
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundStyle(Theme.accentGlow)
                        .buttonStyle(.plain)
                    }
                }
            }
        } else if vm.nowPlayingURL != nil {
            VStack(alignment: .leading, spacing: expanded ? 8 : 0) {
                HStack(spacing: 9) {
                    HStack(spacing: 2) {
                        Capsule().fill(Theme.accent).frame(width: 2.5, height: eqTick ? 11 : 5)
                        Capsule().fill(Theme.accentGlow).frame(width: 2.5, height: eqTick ? 6 : 12)
                        Capsule().fill(Theme.emerald).frame(width: 2.5, height: eqTick ? 10 : 4)
                    }
                    .frame(width: 14, height: 14)

                    Text(vm.nowPlayingTitle)
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                        .lineLimit(1)

                    if vm.nowPlayingBoosted {
                        Text("6×")
                            .font(.system(size: 9.5, weight: .bold).monospacedDigit())
                            .foregroundStyle(Theme.emerald)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1.5)
                            .background(Theme.emerald.opacity(0.16), in: Capsule())
                    }
                }

                if expanded {
                    HStack(spacing: 8) {
                        Text(vm.nowPlayingUseVLC ? "Built-in VLC" : "Built-in AVKit")
                            .font(.system(size: 10.5, weight: .medium))
                            .foregroundStyle(Theme.textSecondary)
                        Spacer()
                        Button {
                            vm.stopPlayback()
                        } label: {
                            Label("Stop", systemImage: "stop.fill")
                                .font(.system(size: 10.5, weight: .semibold))
                                .foregroundStyle(Theme.rose)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}
