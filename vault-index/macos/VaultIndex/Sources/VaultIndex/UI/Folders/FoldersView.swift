import SwiftUI

struct FoldersView: View {
    @EnvironmentObject var vm: VaultViewModel
    @State private var newFolderName = ""
    @State private var renamingFolder: MediaFolder? = nil
    @State private var renameDraft = ""

    private var subfolders: [MediaFolder] {
        vm.subfolders(of: vm.currentFolderID)
    }

    private var currentTracks: [BucketTrack] {
        vm.currentFolder?.tracks ?? []
    }

    private var breadcrumbs: [MediaFolder] {
        vm.breadcrumbFolders()
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.hairline)
            content
        }
        .sheet(item: $renamingFolder) { folder in
            ZStack {
                Theme.canvasGradient.ignoresSafeArea()
                VStack(alignment: .leading, spacing: 14) {
                    Text("Rename Folder")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(Theme.textPrimary)
                    TextField("Folder name", text: $renameDraft)
                        .textFieldStyle(.plain)
                        .font(.system(size: 13))
                        .foregroundStyle(Theme.textPrimary)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .glassPanel(cornerRadius: 10)
                        .onSubmit {
                            vm.renameFolder(id: folder.id, newName: renameDraft)
                            renamingFolder = nil
                        }
                    HStack {
                        Spacer()
                        Button("Cancel") { renamingFolder = nil }
                            .buttonStyle(AccentButtonStyle(filled: false))
                        Button("Save") {
                            vm.renameFolder(id: folder.id, newName: renameDraft)
                            renamingFolder = nil
                        }
                        .buttonStyle(AccentButtonStyle())
                    }
                }
                .padding(20)
            }
            .frame(width: 360, height: 170)
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                if vm.currentFolderID != nil {
                    Button {
                        vm.openFolder(vm.currentFolder?.parentId)
                    } label: {
                        Label("Up", systemImage: "arrow.up")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(vm.currentFolder?.name ?? "Folders & Hierarchies")
                        .font(.system(size: 22, weight: .bold, design: .rounded))
                        .foregroundStyle(Theme.textPrimary)
                    Text("\(vm.state.folders.count) folders · \(vm.totalFolderTracksCount) songs indexed across Video & Audio hierarchies")
                        .font(.system(size: 11.5))
                        .foregroundStyle(Theme.textSecondary)
                }

                Spacer()

                if let cur = vm.currentFolder, !cur.tracks.isEmpty {
                    Button {
                        vm.addTracks(cur.tracks)
                    } label: {
                        Label("All → Collection", systemImage: "square.stack.3d.up")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))

                    Button {
                        vm.exportFolderM3u8(cur)
                    } label: {
                        Label("Export M3U8", systemImage: "square.and.arrow.up")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))

                    Button {
                        if let first = cur.tracks.first { vm.playTrack(first) }
                    } label: {
                        Label("Play (\(cur.tracks.count))", systemImage: "play.fill")
                    }
                    .buttonStyle(AccentButtonStyle())
                }
            }

            // Breadcrumbs
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    PillToggle(
                        label: "Root (\(vm.rootFolders.count))",
                        symbol: "folder",
                        active: vm.currentFolderID == nil
                    ) {
                        vm.openFolder(nil)
                    }
                    ForEach(breadcrumbs) { crumb in
                        Image(systemName: "chevron.right")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundStyle(Theme.textTertiary)
                        PillToggle(
                            label: "\(crumb.name) (\(vm.recursiveTrackCount(for: crumb.id)))",
                            symbol: "folder.fill",
                            active: crumb.id == vm.currentFolderID
                        ) {
                            vm.openFolder(crumb.id)
                        }
                    }
                }
            }

            // Folder search + filters (Type, Original/Derivative, Audio Codec) + Quick New Subfolder
            HStack(spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(Theme.textTertiary)
                    TextField(
                        vm.currentFolder == nil
                            ? "Search all folders (title, Atmos, DTS, FLAC, language…)"
                            : "Search inside \(vm.currentFolder!.name) & subfolders…",
                        text: $vm.folderQuery
                    )
                    .textFieldStyle(.plain)
                    .font(.system(size: 12.5))
                    .foregroundStyle(Theme.textPrimary)
                    if !vm.folderQuery.isEmpty {
                        Button { vm.folderQuery = "" } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 12))
                                .foregroundStyle(Theme.textTertiary)
                        }.buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 11)
                .padding(.vertical, 7)
                .glassPanel(cornerRadius: 10)

                Menu {
                    ForEach(FolderTypeFilter.allCases) { f in
                        Button { vm.folderTypeFilter = f } label: {
                            HStack {
                                Text(f.label)
                                if vm.folderTypeFilter == f { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    filterChip(symbol: "film.stack", text: vm.folderTypeFilter.label, active: vm.folderTypeFilter != .all)
                }
                .menuStyle(.borderlessButton).fixedSize()

                Menu {
                    ForEach(FileSourceFilter.allCases) { s in
                        Button { vm.folderSourceFilter = s } label: {
                            HStack {
                                Text(s.label)
                                if vm.folderSourceFilter == s { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    filterChip(symbol: "line.3.horizontal.decrease.circle", text: vm.folderSourceFilter == .all ? "Source" : vm.folderSourceFilter.label, active: vm.folderSourceFilter != .all)
                }
                .menuStyle(.borderlessButton).fixedSize()

                Menu {
                    ForEach(FolderAudioCodecFilter.allCases) { a in
                        Button { vm.folderAudioFilter = a } label: {
                            HStack {
                                Text(a.label)
                                if vm.folderAudioFilter == a { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    filterChip(symbol: "hifispeaker", text: vm.folderAudioFilter.label, active: vm.folderAudioFilter != .all)
                }
                .menuStyle(.borderlessButton).fixedSize()

                if vm.isFolderFiltering {
                    Button { vm.resetFolderFilters() } label: {
                        Image(systemName: "arrow.counterclockwise")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(Theme.accent)
                            .padding(7)
                            .glassPanel(cornerRadius: 9)
                    }
                    .buttonStyle(.plain)
                    .help("Reset folder search & filters")
                }
            }

            HStack(spacing: 8) {
                TextField(
                    vm.currentFolder == nil ? "New root folder name…" : "New subfolder in \(vm.currentFolder!.name)…",
                    text: $newFolderName
                )
                .textFieldStyle(.plain)
                .font(.system(size: 12.5))
                .foregroundStyle(Theme.textPrimary)
                .padding(.horizontal, 11)
                .padding(.vertical, 7)
                .glassPanel(cornerRadius: 10)
                .onSubmit {
                    vm.createFolder(name: newFolderName, parentID: vm.currentFolderID)
                    newFolderName = ""
                }
                Button {
                    vm.createFolder(name: newFolderName, parentID: vm.currentFolderID)
                    newFolderName = ""
                } label: {
                    Label("Create Folder", systemImage: "folder.badge.plus")
                }
                .buttonStyle(AccentButtonStyle())
            }
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 16)
    }

    private func filterChip(symbol: String, text: String, active: Bool) -> some View {
        HStack(spacing: 5) {
            Image(systemName: symbol).font(.system(size: 10.5, weight: .semibold))
            Text(text).font(.system(size: 11.5, weight: .semibold)).lineLimit(1)
        }
        .foregroundStyle(active ? Color.white : Theme.textSecondary)
        .padding(.horizontal, 10)
        .padding(.vertical, 6.5)
        .background(active ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Color.clear), in: Capsule())
        .glassPanel(cornerRadius: 999)
    }

    @ViewBuilder
    private var content: some View {
        if vm.isFolderFiltering {
            let matches = vm.folderSearchMatches
            if matches.isEmpty {
                VStack(spacing: 10) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 32, weight: .light))
                        .foregroundStyle(Theme.textTertiary)
                    Text("No matching items in folders")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                    Button("Reset Filters") { vm.resetFolderFilters() }
                        .buttonStyle(AccentButtonStyle(filled: false))
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 6) {
                        HStack {
                            Text("\(matches.count) matching streams")
                                .font(.system(size: 11.5, weight: .semibold))
                                .foregroundStyle(Theme.textSecondary)
                            Spacer()
                            Button {
                                vm.addTracks(matches.map(\.track))
                            } label: {
                                Label("Add Filtered (\(matches.count)) → Collection", systemImage: "plus.circle")
                            }
                            .buttonStyle(AccentButtonStyle(filled: false))
                        }
                        .padding(.bottom, 4)

                        ForEach(Array(matches.enumerated()), id: \.element.id) { idx, match in
                            FolderTrackRow(
                                index: idx,
                                folderID: match.folder.id,
                                subtitlePrefix: match.folderPath,
                                track: match.track,
                                canReorder: false
                            ).environmentObject(vm)
                        }
                    }
                    .padding(20)
                }
            }
        } else if subfolders.isEmpty && currentTracks.isEmpty {
            VStack(spacing: 12) {
                Image(systemName: "folder")
                    .font(.system(size: 34, weight: .light))
                    .foregroundStyle(Theme.textTertiary)
                Text(vm.currentFolder == nil ? "No folders yet" : "Folder is empty")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(Theme.textPrimary)
                Text("Create a subfolder above or add streams from Search & Detail views.")
                    .font(.system(size: 12))
                    .foregroundStyle(Theme.textSecondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVStack(spacing: 6) {
                    ForEach(subfolders) { folder in
                        FolderDirectoryRow(folder: folder) {
                            vm.openFolder(folder.id)
                        } onPlayFirst: {
                            if let first = folder.tracks.first { vm.playTrack(first) }
                        } onRename: {
                            renameDraft = folder.name
                            renamingFolder = folder
                        } onDelete: {
                            vm.deleteFolder(id: folder.id)
                        }
                    }

                    if !subfolders.isEmpty && !currentTracks.isEmpty {
                        Divider().overlay(Theme.hairline).padding(.vertical, 6)
                    }

                    ForEach(Array(currentTracks.enumerated()), id: \.element.id) { idx, track in
                        FolderTrackRow(
                            index: idx,
                            folderID: vm.currentFolderID ?? "",
                            subtitlePrefix: nil,
                            track: track,
                            canReorder: true
                        ).environmentObject(vm)
                    }
                }
                .padding(20)
            }
        }
    }
}

private struct FolderDirectoryRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let folder: MediaFolder
    let onOpen: () -> Void
    let onPlayFirst: () -> Void
    let onRename: () -> Void
    let onDelete: () -> Void
    @State private var hovering = false

    var body: some View {
        let total = vm.recursiveTrackCount(for: folder.id)
        let subCount = vm.subfolders(of: folder.id).count
        HStack(spacing: 12) {
            Button(action: onOpen) {
                HStack(spacing: 12) {
                    Image(systemName: "folder.fill")
                        .font(.system(size: 16))
                        .foregroundStyle(Theme.accent)
                        .frame(width: 24)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(folder.name)
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundStyle(Theme.textPrimary)
                        HStack(spacing: 8) {
                            if subCount > 0 { Text("\(subCount) subfolders") }
                            Text("\(total) songs")
                        }
                        .font(.system(size: 11))
                        .foregroundStyle(Theme.textSecondary)
                    }
                    Spacer()
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            HStack(spacing: 5) {
                VaultLogoButton(tooltip: "Open Folder", tint: Theme.accent, action: onOpen) {
                    Image(systemName: "arrow.right.square")
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(Theme.textPrimary)
                }
                if !folder.tracks.isEmpty {
                    VaultLogoButton(tooltip: "Play First Stream", tint: Theme.accent, action: onPlayFirst) {
                        VaultPlayLogo()
                    }
                }
                VaultLogoButton(tooltip: "Rename Folder", tint: .white, action: onRename) {
                    Image(systemName: "pencil")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundStyle(Theme.textSecondary)
                }
                VaultLogoButton(tooltip: "Delete Folder", tint: .red, action: onDelete) {
                    Image(systemName: "trash")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundStyle(.red.opacity(0.85))
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 9)
        .glassPanel(cornerRadius: 11, strong: hovering)
        .onHover { hovering = $0 }
    }
}

private struct FolderTrackRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let index: Int
    let folderID: String
    let subtitlePrefix: String?
    let track: BucketTrack
    let canReorder: Bool
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 10) {
            Text("#\(index + 1)")
                .font(.system(size: 10.5, weight: .bold).monospacedDigit())
                .foregroundStyle(Theme.textTertiary)
                .frame(width: 30, alignment: .leading)

            VStack(alignment: .leading, spacing: 2) {
                Text(track.title)
                    .font(.system(size: 12.5, weight: .medium))
                    .foregroundStyle(Theme.textPrimary)
                    .lineLimit(1)
                HStack(spacing: 6) {
                    if let subtitlePrefix, !subtitlePrefix.isEmpty {
                        Text(subtitlePrefix)
                            .foregroundStyle(Theme.accent)
                            .fontWeight(.semibold)
                    }
                    if !track.source.isEmpty {
                        Text(track.source.lowercased() == "original" ? "ORIGINAL" : track.source.uppercased())
                            .foregroundStyle(track.source.lowercased() == "original" ? Theme.emerald : Theme.textTertiary)
                            .fontWeight(.semibold)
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

            // Single-row compact logo action bar
            HStack(spacing: 4) {
                VaultLogoButton(tooltip: "Play in Built-in Player", tint: Theme.accent) {
                    vm.playTrack(track)
                } label: {
                    VaultPlayLogo()
                }
                VaultLogoButton(tooltip: "Open in VLC", tint: .orange) {
                    if let url = URL(string: track.url) {
                        vm.openExternalPlayer(.vlc, url: url, title: track.title)
                    }
                } label: {
                    VaultVlcConeLogo()
                }
                VaultLogoButton(tooltip: "Open in mpv", tint: .purple) {
                    if let url = URL(string: track.url) {
                        vm.openExternalPlayer(.mpv, url: url, title: track.title)
                    }
                } label: {
                    VaultMpvLogo()
                }
                if track.discBadge != nil {
                    VaultLogoButton(tooltip: "Open Disc in Kodi", tint: .cyan) {
                        if let url = URL(string: track.url) {
                            vm.openExternalPlayer(.kodi, url: url, title: track.title)
                        }
                    } label: {
                        VaultKodiLogo()
                    }
                }
                VaultLogoButton(tooltip: "Add to Active Collection / Bucket", tint: .cyan) {
                    vm.addTracks([track])
                } label: {
                    Image(systemName: "square.stack.3d.up.fill")
                        .font(.system(size: 11.5))
                        .foregroundStyle(Color.cyan)
                }
                if canReorder {
                    VaultLogoButton(tooltip: "Move Up") {
                        vm.moveTrackInFolder(folderID: folderID, trackID: track.id, delta: -1)
                    } label: {
                        Image(systemName: "arrow.up")
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundStyle(Theme.textSecondary)
                    }
                    VaultLogoButton(tooltip: "Move Down") {
                        vm.moveTrackInFolder(folderID: folderID, trackID: track.id, delta: 1)
                    } label: {
                        Image(systemName: "arrow.down")
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundStyle(Theme.textSecondary)
                    }
                }
                VaultLogoButton(tooltip: "Remove from Folder", tint: .red) {
                    vm.removeTrackFromFolder(folderID: folderID, trackID: track.id)
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 11))
                        .foregroundStyle(.red.opacity(0.85))
                }
                Menu {
                    folderTrackContextMenu
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .font(.system(size: 14.5))
                        .foregroundStyle(Theme.textSecondary)
                        .frame(width: 24, height: 24)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .help("More options")
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 7)
        .glassPanel(cornerRadius: 10, strong: hovering)
        .onHover { hovering = $0 }
        .contextMenu { folderTrackContextMenu }
    }

    @ViewBuilder
    private var folderTrackContextMenu: some View {
        Button { vm.playTrack(track, using: .builtInVLC) } label: {
            Label("Play in Built-in VLC", systemImage: "cone.fill")
        }
        Button { vm.playTrack(track, using: .builtInAVKit) } label: {
            Label("Play in Built-in AVKit", systemImage: "play.fill")
        }
        if let url = URL(string: track.url) {
            Menu("Open in External Player") {
                ForEach(PlayerEngine.externalPlayers) { engine in
                    Button { vm.openExternalPlayer(engine, url: url, title: track.title) } label: {
                        Label(engine.isInstalled ? engine.label : "\(engine.label) (Copy URL)", systemImage: engine.symbol)
                    }
                }
            }
        }
        Divider()
        Button { vm.downloadTrack(track) } label: {
            Label("Download File (8-Thread Fast)", systemImage: "arrow.down.circle")
        }
        Button { vm.copyToClipboard(track.url, label: "stream link") } label: {
            Label("Copy Direct Stream Link", systemImage: "link")
        }
        Button { vm.inspectTrack(track) } label: {
            Label("Media Info…", systemImage: "info.circle")
        }
        Button { vm.addTracks([track]) } label: {
            Label("Add to Active Collection", systemImage: "square.stack.3d.up")
        }
        Divider()
        Button(role: .destructive) {
            vm.removeTrackFromFolder(folderID: folderID, trackID: track.id)
        } label: {
            Label("Remove from Folder", systemImage: "trash")
        }
    }
}
