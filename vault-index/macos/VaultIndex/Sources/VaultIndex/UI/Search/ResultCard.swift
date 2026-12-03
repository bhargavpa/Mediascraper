import SwiftUI

struct ResultCard: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: ArchiveItem
    @State private var hovering = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // Poster
            ZStack(alignment: .topTrailing) {
                AsyncImage(url: item.thumbnailURL) { phase in
                    switch phase {
                    case .success(let img):
                        img.resizable().aspectRatio(contentMode: .fill)
                    default:
                        ZStack {
                            Theme.accentSoft
                            Image(systemName: scopeIcon)
                                .font(.system(size: 32, weight: .light))
                                .foregroundStyle(Theme.accent.opacity(0.6))
                        }
                    }
                }
                .frame(height: 150)
                .frame(maxWidth: .infinity)
                .clipped()

                // Favorite toggle
                Button {
                    vm.toggleFavorite(item)
                } label: {
                    Image(systemName: vm.isFavorite(item) ? "heart.fill" : "heart")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(vm.isFavorite(item) ? Theme.accent : .white)
                        .padding(7)
                        .background(.ultraThinMaterial, in: Circle())
                }
                .buttonStyle(.plain)
                .padding(8)
                .opacity(hovering || vm.isFavorite(item) ? 1 : 0)
            }
            .overlay(alignment: .bottomLeading) {
                if item.score.total > 0 {
                    HStack(spacing: 3) {
                        Image(systemName: "sparkle").font(.system(size: 8, weight: .bold))
                        Text(String(format: "%.0f", item.score.total))
                            .font(.system(size: 10, weight: .bold).monospacedDigit())
                    }
                    .foregroundStyle(.white)
                    .padding(.horizontal, 7).padding(.vertical, 3)
                    .background(Theme.accentGradient, in: Capsule())
                    .padding(8)
                }
            }

            // Meta
            VStack(alignment: .leading, spacing: 5) {
                Text(item.title)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Theme.textPrimary)
                    .lineLimit(2)
                    .frame(maxWidth: .infinity, alignment: .leading)
                HStack(spacing: 8) {
                    if item.year > 0 {
                        Text(verbatim: "\(item.year)").font(.system(size: 10.5, weight: .medium))
                    }
                    Label(formatCount(item.downloads), systemImage: "arrow.down.circle")
                        .font(.system(size: 10.5, weight: .medium))
                    if item.avgRating > 0 {
                        Label(String(format: "%.1f", item.avgRating), systemImage: "star.fill")
                            .font(.system(size: 10.5, weight: .medium))
                    }
                }
                .foregroundStyle(Theme.textTertiary)
                .lineLimit(1)
            }
            .padding(12)
        }
        .glassPanel(cornerRadius: 16, strong: hovering)
        .scaleEffect(hovering ? 1.025 : 1)
        .shadow(color: hovering ? Theme.accent.opacity(0.25) : .clear, radius: 16, y: 6)
        .animation(.spring(response: 0.3, dampingFraction: 0.75), value: hovering)
        .onHover { hovering = $0 }
    }

    private var scopeIcon: String {
        switch item.mediatype {
        case "movies": return "film"
        case "audio", "etree": return "music.note"
        case "texts": return "book"
        case "software": return "opticaldiscdrive"
        default: return "doc"
        }
    }
}

/// Simple wrapping flow layout (macOS 13+ Layout protocol).
struct FlowRow: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? 480
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0
        for sub in subviews {
            let size = sub.sizeThatFits(.unspecified)
            if x + size.width > maxWidth {
                x = 0; y += rowHeight + spacing; rowHeight = 0
            }
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: maxWidth, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for sub in subviews {
            let size = sub.sizeThatFits(.unspecified)
            if x + size.width > bounds.maxX {
                x = bounds.minX; y += rowHeight + spacing; rowHeight = 0
            }
            sub.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}
