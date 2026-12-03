import SwiftUI
import AVKit

struct PlayerOverlay: View {
    @EnvironmentObject var vm: VaultViewModel
    let url: URL
    let title: String
    @State private var player: AVPlayer?

    var body: some View {
        ZStack {
            Color.black.opacity(0.75).ignoresSafeArea()
                .onTapGesture { } // swallow

            VStack(spacing: 0) {
                HStack {
                    Text(title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                        .lineLimit(1)
                    Spacer()
                    Button {
                        player?.pause()
                        vm.stopPlayback()
                    } label: {
                        Image(systemName: "xmark").font(.system(size: 13, weight: .bold))
                            .foregroundStyle(Theme.textPrimary).padding(9)
                            .background(.ultraThinMaterial, in: Circle())
                    }.buttonStyle(.plain)
                }
                .padding(16)

                if let player {
                    VideoPlayer(player: player)
                        .aspectRatio(16/9, contentMode: .fit)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                } else {
                    ProgressView().frame(maxWidth: .infinity, minHeight: 360)
                }
            }
            .padding(14)
            .frame(maxWidth: 960)
            .glassPanel(cornerRadius: 22, strong: true)
            .padding(40)
        }
        .onAppear {
            let p = AVPlayer(url: url)
            p.play()
            player = p
        }
        .onDisappear { player?.pause() }
    }
}
