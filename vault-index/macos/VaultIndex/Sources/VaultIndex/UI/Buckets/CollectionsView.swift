import SwiftUI

struct CollectionsView: View {
    @EnvironmentObject var vm: VaultViewModel
    @State private var newName = ""
    @State private var importURL = ""

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.hairline)
            tracks
        }
    }

    private var header: some View {
        VStack(spacing: 16) {
            HStack {
                Text("Collections").font(.system(size: 22, weight: .bold, design: .rounded)).foregroundStyle(Theme.textPrimary)
                Spacer()
                if !vm.activeBucket.tracks.isEmpty {
                    Button {
                        vm.folderPickerTracks = (title: vm.activeBucket.name, tracks: vm.activeBucket.tracks)
                    } label: { Label("All → Folder…", systemImage: "folder.badge.plus") }
                        .buttonStyle(AccentButtonStyle(filled: false))
                }
                Button { vm.exportActiveBucket() } label: { Label("Export M3U8", systemImage: "square.and.arrow.up") }
                    .buttonStyle(AccentButtonStyle(filled: false))
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(vm.state.buckets) { b in
                        PillToggle(label: "\(b.name) · \(b.tracks.count)", symbol: "square.stack.3d.up", active: b.id == vm.state.activeBucketID) {
                            vm.selectBucket(b.id)
                        }
                    }
                }
            }

            HStack(spacing: 10) {
                TextField("New collection name…", text: $newName)
                    .textFieldStyle(.plain).font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                    .padding(.horizontal, 12).padding(.vertical, 8).glassPanel(cornerRadius: 10)
                    .onSubmit { vm.createBucket(newName); newName = "" }
                Button { vm.createBucket(newName); newName = "" } label: { Label("Create", systemImage: "plus") }
                    .buttonStyle(AccentButtonStyle())
            }

            HStack(spacing: 10) {
                TextField("Import M3U/M3U8 URL…", text: $importURL)
                    .textFieldStyle(.plain).font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                    .padding(.horizontal, 12).padding(.vertical, 8).glassPanel(cornerRadius: 10)
                    .onSubmit { vm.importM3u(importURL); importURL = "" }
                Button { vm.importM3u(importURL); importURL = "" } label: { Label("Import", systemImage: "arrow.down.doc") }
                    .buttonStyle(AccentButtonStyle(filled: false))
            }
        }
        .padding(24)
    }

    @ViewBuilder private var tracks: some View {
        if vm.activeBucket.tracks.isEmpty {
            VStack(spacing: 12) {
                Image(systemName: "tray").font(.system(size: 34, weight: .light)).foregroundStyle(Theme.textTertiary)
                Text("No streams yet").font(.system(size: 15, weight: .semibold)).foregroundStyle(Theme.textPrimary)
                Text("Add streams from Search, or import an M3U8 playlist.").font(.system(size: 12)).foregroundStyle(Theme.textSecondary)
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVStack(spacing: 8) {
                    ForEach(Array(vm.activeBucket.tracks.enumerated()), id: \.element.id) { idx, track in
                        TrackRow(index: idx, track: track).environmentObject(vm)
                    }
                }
                .padding(20)
            }
        }
    }
}

struct TrackRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let index: Int
    let track: BucketTrack
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 10) {
            Text("#\(index + 1)").font(.system(size: 10.5, weight: .bold).monospacedDigit())
                .foregroundStyle(Theme.textTertiary).frame(width: 28, alignment: .leading)
            VStack(alignment: .leading, spacing: 2) {
                Text(track.title).font(.system(size: 12.5, weight: .medium)).foregroundStyle(Theme.textPrimary).lineLimit(1)
                HStack(spacing: 6) {
                    if !track.source.isEmpty {
                        Text(track.source.uppercased())
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundStyle(track.source.lowercased() == "original" ? Theme.emerald : Theme.textTertiary)
                    }
                    if let disc = track.discBadge {
                        DiscBadgePill(text: disc)
                    }
                    Text(track.format)
                }
                .font(.system(size: 10.5))
                .foregroundStyle(Theme.textTertiary)
                .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            HStack(spacing: 4) {
                VaultLogoButton(tooltip: "Play in Built-in Player", tint: Theme.accent) {
                    vm.playTrack(track)
                } label: {
                    VaultPlayLogo()
                }
                VaultLogoButton(tooltip: "Open in VLC", tint: .orange) {
                    if let url = URL(string: track.url) { vm.openExternalPlayer(.vlc, url: url, title: track.title) }
                } label: {
                    VaultVlcConeLogo()
                }
                VaultLogoButton(tooltip: "Open in mpv", tint: .purple) {
                    if let url = URL(string: track.url) { vm.openExternalPlayer(.mpv, url: url, title: track.title) }
                } label: {
                    VaultMpvLogo()
                }
                if track.discBadge != nil {
                    VaultLogoButton(tooltip: "Open Disc in Kodi", tint: .cyan) {
                        if let url = URL(string: track.url) { vm.openExternalPlayer(.kodi, url: url, title: track.title) }
                    } label: {
                        VaultKodiLogo()
                    }
                }
                VaultLogoButton(tooltip: "Save to Folder…", tint: .cyan) {
                    vm.folderPickerTracks = (title: track.title, tracks: [track])
                } label: {
                    Image(systemName: "folder.badge.plus")
                        .font(.system(size: 11.5))
                        .foregroundStyle(Color.cyan)
                }
                VaultLogoButton(tooltip: "Move Up") {
                    vm.moveTrackInBucket(trackID: track.id, delta: -1)
                } label: {
                    Image(systemName: "arrow.up")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundStyle(Theme.textSecondary)
                }
                VaultLogoButton(tooltip: "Move Down") {
                    vm.moveTrackInBucket(trackID: track.id, delta: 1)
                } label: {
                    Image(systemName: "arrow.down")
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundStyle(Theme.textSecondary)
                }
                VaultLogoButton(tooltip: "Remove from Collection", tint: .red) {
                    vm.removeTrack(track.id)
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 11))
                        .foregroundStyle(.red.opacity(0.85))
                }
                Menu {
                    trackContextMenu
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
        .padding(.horizontal, 12).padding(.vertical, 7)
        .glassPanel(cornerRadius: 10, strong: hovering)
        .onHover { hovering = $0 }
        .contextMenu { trackContextMenu }
    }

    @ViewBuilder
    private var trackContextMenu: some View {
        Button {
            vm.playTrack(track, using: .builtInVLC)
        } label: {
            Label("Play in Built-in VLC", systemImage: "cone.fill")
        }
        Button {
            vm.playTrack(track, using: .builtInAVKit)
        } label: {
            Label("Play in Built-in AVKit", systemImage: "play.fill")
        }

        if let url = URL(string: track.url) {
            Menu {
                ForEach(PlayerEngine.externalPlayers) { engine in
                    Button {
                        vm.openExternalPlayer(engine, url: url, title: track.title)
                    } label: {
                        Label(
                            engine.isInstalled ? engine.label : "\(engine.label) (Copy URL)",
                            systemImage: engine.symbol
                        )
                    }
                }
                Divider()
                Button {
                    vm.openInBrowser(url)
                } label: {
                    Label("Default Browser", systemImage: "safari")
                }
            } label: {
                Label("Open in External Player", systemImage: "arrow.up.forward.app")
            }
        }

        Divider()

        Button {
            vm.downloadTrack(track)
        } label: {
            Label("Download Stream (8-Thread Fast)", systemImage: "arrow.down.circle")
        }

        Button {
            vm.copyToClipboard(track.url, label: "stream link")
        } label: {
            Label("Copy Stream Link", systemImage: "link")
        }

        Button {
            vm.inspectTrack(track)
        } label: {
            Label("Media Info…", systemImage: "info.circle")
        }

        Divider()

        Button(role: .destructive) {
            vm.removeTrack(track.id)
        } label: {
            Label("Remove from Collection", systemImage: "trash")
        }
    }
}

struct DownloadsView: View {
    @EnvironmentObject var vm: VaultViewModel

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Downloads")
                        .font(.system(size: 22, weight: .bold, design: .rounded))
                        .foregroundStyle(Theme.textPrimary)
                    Text("Multi-threaded (up to 8 parallel connections) · Saved to ~/Downloads")
                        .font(.system(size: 11.5))
                        .foregroundStyle(Theme.textSecondary)
                }
                Spacer()
                if !vm.downloads.isEmpty {
                    Button {
                        for d in vm.downloads where d.status != .downloading && d.status != .preparing {
                            vm.removeDownload(d.id)
                        }
                    } label: {
                        Label("Clear Finished", systemImage: "trash")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))
                }
            }
            .padding(24)

            Divider().overlay(Theme.hairline)

            if vm.downloads.isEmpty {
                VStack(spacing: 12) {
                    Image(systemName: "arrow.down.circle")
                        .font(.system(size: 36, weight: .light))
                        .foregroundStyle(Theme.textTertiary)
                    Text("No downloads yet")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                    Text("Click the download button on any file, or right-click a result and choose Download.")
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 10) {
                        ForEach(vm.downloads) { item in
                            DownloadRow(item: item).environmentObject(vm)
                        }
                    }
                    .padding(20)
                }
            }
        }
    }
}

private struct DownloadRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: DownloadTaskItem

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 12) {
                Image(systemName: statusSymbol)
                    .font(.system(size: 18))
                    .foregroundStyle(statusColor)

                VStack(alignment: .leading, spacing: 2) {
                    Text(item.fileName)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                        .lineLimit(1)
                    Text(subtitleText)
                        .font(.system(size: 11).monospacedDigit())
                        .foregroundStyle(Theme.textSecondary)
                        .lineLimit(1)
                }

                Spacer()

                if item.status == .downloading || item.status == .preparing {
                    Button {
                        vm.cancelDownload(item.id)
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 16))
                            .foregroundStyle(Theme.textSecondary)
                    }
                    .buttonStyle(.plain)
                    .help("Cancel download")
                } else if item.status == .completed, let dest = item.destinationURL {
                    Button {
                        vm.playLocalFile(dest, title: item.title)
                    } label: {
                        Label("Play", systemImage: "play.fill")
                    }
                    .buttonStyle(AccentButtonStyle())

                    Button {
                        vm.revealInFinder(dest)
                    } label: {
                        Label("Finder", systemImage: "folder")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))
                } else {
                    Button {
                        vm.removeDownload(item.id)
                    } label: {
                        Image(systemName: "trash")
                            .font(.system(size: 13))
                            .foregroundStyle(Theme.textSecondary)
                    }
                    .buttonStyle(.plain)
                }
            }

            if item.status == .downloading || item.status == .preparing {
                ProgressView(value: item.progress)
                    .tint(Theme.accent)
                    .overlay(D3ShimmerSweep())
            }
        }
        .padding(14)
        .glassPanel(cornerRadius: D3Radius.panel)
    }

    private var statusSymbol: String {
        switch item.status {
        case .preparing, .downloading: return "arrow.down.circle.fill"
        case .completed: return "checkmark.circle.fill"
        case .failed: return "exclamationmark.triangle.fill"
        case .cancelled: return "slash.circle"
        }
    }

    private var statusColor: Color {
        switch item.status {
        case .preparing, .downloading: return Theme.accent
        case .completed: return Theme.emerald
        case .failed: return Theme.amber
        case .cancelled: return Theme.textTertiary
        }
    }

    private var subtitleText: String {
        switch item.status {
        case .preparing:
            return "Probing CDN & starting parallel connections…"
        case .downloading:
            let pct = Int(item.progress * 100)
            let speedStr = item.speedBytesPerSec > 0 ? String(format: "%.1f MB/s", item.speedBytesPerSec / 1_048_576) : "…"
            let doneStr = formatBytes(Int(item.downloadedBytes))
            let totStr = item.totalBytes > 0 ? formatBytes(Int(item.totalBytes)) : "?"
            return "\(pct)% · \(doneStr) / \(totStr) · \(speedStr) · \(item.threadCount) threads"
        case .completed:
            let sizeStr = item.totalBytes > 0 ? formatBytes(Int(item.totalBytes)) : formatBytes(Int(item.downloadedBytes))
            return "Completed · \(sizeStr) · Saved to Downloads"
        case .failed(let msg):
            return "Failed: \(msg)"
        case .cancelled:
            return "Cancelled"
        }
    }
}
