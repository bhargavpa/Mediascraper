import SwiftUI

struct ResultCard: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: ArchiveItem
    var large: Bool = false
    @State private var hovering = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // Poster
            ZStack(alignment: .topTrailing) {
                Color.clear
                    .frame(height: large ? 200 : 150)
                    .overlay {
                        AsyncImage(url: item.thumbnailURL) { phase in
                            switch phase {
                            case .success(let img):
                                img.resizable().aspectRatio(contentMode: .fill)
                            default:
                                ZStack {
                                    Theme.accentSoft
                                    Image(systemName: scopeIcon)
                                        .font(.system(size: large ? 44 : 32, weight: .light))
                                        .foregroundStyle(Theme.accent.opacity(0.6))
                                }
                            }
                        }
                    }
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

            VStack(alignment: .leading, spacing: 5) {
                Text(item.title)
                    .font(.system(size: large ? 15 : 13, weight: .semibold))
                    .foregroundStyle(Theme.textPrimary)
                    .lineLimit(2)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if large && !item.creator.isEmpty {
                    Text(item.creator).font(.system(size: 11)).foregroundStyle(Theme.textSecondary).lineLimit(1)
                }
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
            .padding(large ? 14 : 12)
        }
        .glassPanel(cornerRadius: 16, strong: hovering)
        .scaleEffect(hovering ? 1.025 : 1)
        .shadow(color: hovering ? Theme.accent.opacity(0.25) : .clear, radius: 16, y: 6)
        .animation(.spring(response: 0.3, dampingFraction: 0.75), value: hovering)
        .onHover { hovering = $0 }
        .contextMenu { ArchiveItemContextMenu(item: item) }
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

/// List + Detailed-list row renderer.
struct ResultListRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: ArchiveItem
    var detailed: Bool = false
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 14) {
            Button { vm.openDetail(item) } label: {
                HStack(spacing: 14) {
                    AsyncImage(url: item.thumbnailURL) { phase in
                        if case .success(let img) = phase {
                            img.resizable().aspectRatio(contentMode: .fill)
                        } else {
                            ZStack { Theme.accentSoft; Image(systemName: scopeIcon).foregroundStyle(Theme.accent.opacity(0.6)) }
                        }
                    }
                    .frame(width: detailed ? 80 : 54, height: detailed ? 80 : 54)
                    .clipShape(RoundedRectangle(cornerRadius: detailed ? 12 : 9, style: .continuous))

                    VStack(alignment: .leading, spacing: detailed ? 5 : 3) {
                        Text(item.title)
                            .font(.system(size: detailed ? 15 : 13.5, weight: .semibold))
                            .foregroundStyle(Theme.textPrimary).lineLimit(detailed ? 2 : 1)
                        if detailed && !item.creator.isEmpty {
                            Text(item.creator).font(.system(size: 12)).foregroundStyle(Theme.textSecondary).lineLimit(1)
                        }
                        HStack(spacing: 10) {
                            if item.year > 0 { metaChip("\(item.year)", "calendar") }
                            metaChip(formatCount(item.downloads), "arrow.down.circle")
                            if item.avgRating > 0 { metaChip(String(format: "%.1f", item.avgRating), "star.fill") }
                            if item.itemSize > 0 { metaChip(formatBytes(item.itemSize), "externaldrive") }
                            if detailed, let fmt = item.formats.first { metaChip(fmt, "doc.badge.gearshape") }
                            if let disc = item.discBadge { DiscBadgePill(text: disc) }
                        }
                        .foregroundStyle(Theme.textTertiary).lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if item.score.total > 0 {
                HStack(spacing: 3) {
                    Image(systemName: "sparkle").font(.system(size: 8, weight: .bold))
                    Text(String(format: "%.0f", item.score.total)).font(.system(size: 10.5, weight: .bold).monospacedDigit())
                }
                .foregroundStyle(.white).padding(.horizontal, 7).padding(.vertical, 3)
                .background(Theme.accentGradient, in: Capsule())
            }

            HStack(spacing: 4) {
                VaultLogoButton(tooltip: "Play Best Stream", tint: Theme.accent) {
                    vm.playBest(item)
                } label: {
                    VaultPlayLogo()
                }
                VaultLogoButton(tooltip: "Play Best in VLC", tint: .orange) {
                    vm.playBest(item, using: .vlc)
                } label: {
                    VaultVlcConeLogo()
                }
                VaultLogoButton(tooltip: "Play Best in mpv", tint: .purple) {
                    vm.playBest(item, using: .mpv)
                } label: {
                    VaultMpvLogo()
                }
                VaultLogoButton(tooltip: "Add to Folder…", tint: .cyan) {
                    vm.folderPickerItem = item
                } label: {
                    Image(systemName: "folder.badge.plus")
                        .font(.system(size: 11.5))
                        .foregroundStyle(Color.cyan)
                }
                VaultLogoButton(tooltip: vm.isFavorite(item) ? "Remove Favorite" : "Save Favorite", tint: Theme.accent) {
                    vm.toggleFavorite(item)
                } label: {
                    Image(systemName: vm.isFavorite(item) ? "heart.fill" : "heart")
                        .font(.system(size: 11.5))
                        .foregroundStyle(vm.isFavorite(item) ? Theme.accent : Theme.textSecondary)
                }

                Menu {
                    ArchiveItemContextMenu(item: item)
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .font(.system(size: 15))
                        .foregroundStyle(Theme.textSecondary)
                        .frame(width: 24, height: 24)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .help("More options")
            }
        }
        .padding(.horizontal, 12).padding(.vertical, detailed ? 9 : 7)
        .glassPanel(cornerRadius: 12, strong: hovering)
        .onHover { hovering = $0 }
        .contextMenu { ArchiveItemContextMenu(item: item) }
    }

    private func metaChip(_ text: String, _ symbol: String) -> some View {
        Label(text, systemImage: symbol).font(.system(size: 10.5, weight: .medium))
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

struct ArchiveItemContextMenu: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: ArchiveItem

    var body: some View {
        Button { vm.openDetail(item) } label: {
            Label("Open Details & Files", systemImage: "doc.text.magnifyingglass")
        }
        Button { vm.playBest(item, using: .builtInVLC) } label: {
            Label("Play Best in Built-in VLC", systemImage: "cone.fill")
        }
        Button { vm.playBest(item, using: .builtInAVKit) } label: {
            Label("Play Best in Built-in AVKit", systemImage: "play.fill")
        }

        Menu {
            ForEach(PlayerEngine.externalPlayers) { engine in
                Button {
                    vm.playBest(item, using: engine)
                } label: {
                    Label(
                        engine.isInstalled ? engine.label : "\(engine.label) (Copy URL)",
                        systemImage: engine.symbol
                    )
                }
            }
        } label: {
            Label("Play Best in External Player", systemImage: "arrow.up.forward.app")
        }

        Divider()

        Button { vm.downloadBest(item) } label: {
            Label("Download Best File (8-Thread Fast)", systemImage: "arrow.down.circle")
        }
        Button { vm.copyBestStreamURL(item) } label: {
            Label("Copy Best Stream Link", systemImage: "link")
        }
        Button {
            vm.copyToClipboard("https://archive.org/details/\(item.identifier)", label: "Archive.org link")
        } label: {
            Label("Copy Archive.org Page Link", systemImage: "doc.on.doc")
        }
        Button { vm.inspectItem(item) } label: {
            Label("Media Info…", systemImage: "info.circle")
        }

        Divider()

        Button { vm.addBestToCollection(item) } label: {
            Label("Add Best to Collection", systemImage: "plus.circle")
        }
        Button { vm.folderPickerItem = item } label: {
            Label("Add Best to Folder…", systemImage: "folder.badge.plus")
        }
        Button { vm.toggleFavorite(item) } label: {
            Label(vm.isFavorite(item) ? "Remove from Favorites" : "Save to Favorites",
                  systemImage: vm.isFavorite(item) ? "heart.slash" : "heart")
        }
    }
}
