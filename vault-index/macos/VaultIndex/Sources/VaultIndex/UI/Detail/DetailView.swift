import SwiftUI

private enum FileSortMode: String, CaseIterable, Identifiable {
    case defaultOrder, bestQuality, sizeDesc, sizeAsc, resolutionDesc, nameAsc, nameDesc, formatAsc
    var id: String { rawValue }
    var label: String {
        switch self {
        case .defaultOrder: return "Default Order"
        case .bestQuality: return "Best Quality"
        case .sizeDesc: return "Largest Size"
        case .sizeAsc: return "Smallest Size"
        case .resolutionDesc: return "Highest Resolution"
        case .nameAsc: return "Name (A–Z)"
        case .nameDesc: return "Name (Z–A)"
        case .formatAsc: return "Format (A–Z)"
        }
    }
}

private enum FileResolutionFilter: String, CaseIterable, Identifiable {
    case all, uhd4k, fhd1080, hd720, sd
    var id: String { rawValue }
    var label: String {
        switch self {
        case .all: return "All Quality"
        case .uhd4k: return "4K (2160p+)"
        case .fhd1080: return "1080p+"
        case .hd720: return "720p+"
        case .sd: return "SD (<720p)"
        }
    }
    func matches(_ file: ArchiveFile) -> Bool {
        let h = max(file.height, file.width * 9 / 16)
        switch self {
        case .all: return true
        case .uhd4k: return file.width >= 3800 || file.height >= 2000 || file.name.localizedCaseInsensitiveContains("2160") || file.name.localizedCaseInsensitiveContains("4k")
        case .fhd1080: return h >= 1000 || file.width >= 1900 || file.name.localizedCaseInsensitiveContains("1080")
        case .hd720: return h >= 680 || file.width >= 1200 || file.name.localizedCaseInsensitiveContains("720")
        case .sd: return (file.width > 0 || file.height > 0) && h < 680 && file.width < 1200
        }
    }
}

struct DetailView: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: ArchiveItem

    @State private var fileQuery = ""
    @State private var fileSort: FileSortMode = .defaultOrder
    @State private var formatFilter: String? = nil
    @State private var sourceFilter: FileSourceFilter = .all
    @State private var resolutionFilter: FileResolutionFilter = .all

    private var categoryScopedFiles: [ArchiveFile] {
        guard let cat = vm.fileCategoryFilter else { return vm.itemFiles }
        return vm.itemFiles.filter { $0.category == cat }
    }

    private var availableFormats: [String] {
        Array(Set(categoryScopedFiles.map(\.format).filter { !$0.isEmpty })).sorted()
    }

    private var hasResolutionData: Bool {
        categoryScopedFiles.contains { $0.width > 0 || $0.height > 0 }
    }

    private var hasActiveFilters: Bool {
        !fileQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || formatFilter != nil
            || sourceFilter != .all
            || resolutionFilter != .all
            || fileSort != .defaultOrder
    }

    private var filteredFiles: [ArchiveFile] {
        let q = fileQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filtered = categoryScopedFiles.filter { file in
            if let formatFilter, file.format != formatFilter { return false }
            switch sourceFilter {
            case .all: break
            case .original: if file.source != "original" { return false }
            case .derivative: if file.source == "original" { return false }
            }
            if resolutionFilter != .all && !resolutionFilter.matches(file) { return false }
            if !q.isEmpty {
                let haystack = "\(file.name) \(file.title) \(file.format) \(file.source)".lowercased()
                let terms = q.split(separator: " ").map(String.init)
                if !terms.allSatisfy({ haystack.contains($0) }) { return false }
            }
            return true
        }

        switch fileSort {
        case .defaultOrder:
            return filtered
        case .bestQuality:
            return filtered.sorted { a, b in
                let aOrig = a.source == "original" ? 1 : 0
                let bOrig = b.source == "original" ? 1 : 0
                if aOrig != bOrig { return aOrig > bOrig }
                let aPix = a.width * a.height
                let bPix = b.width * b.height
                if aPix != bPix { return aPix > bPix }
                return a.sizeBytes > b.sizeBytes
            }
        case .sizeDesc:
            return filtered.sorted { $0.sizeBytes > $1.sizeBytes }
        case .sizeAsc:
            return filtered.sorted { $0.sizeBytes < $1.sizeBytes }
        case .resolutionDesc:
            return filtered.sorted { ($0.width * $0.height, $0.sizeBytes) > ($1.width * $1.height, $1.sizeBytes) }
        case .nameAsc:
            return filtered.sorted { displayName($0).localizedStandardCompare(displayName($1)) == .orderedAscending }
        case .nameDesc:
            return filtered.sorted { displayName($0).localizedStandardCompare(displayName($1)) == .orderedDescending }
        case .formatAsc:
            return filtered.sorted { ($0.format, displayName($0)) < ($1.format, displayName($1)) }
        }
    }

    private func displayName(_ file: ArchiveFile) -> String {
        file.name.components(separatedBy: "/").last ?? file.name
    }

    private func resetFilters() {
        fileQuery = ""
        fileSort = .defaultOrder
        formatFilter = nil
        sourceFilter = .all
        resolutionFilter = .all
    }

    private var categories: [FileCategory] {
        Array(Set(vm.itemFiles.map { $0.category })).sorted { $0.rawValue < $1.rawValue }
    }

    var body: some View {
        ZStack {
            Theme.canvasGradient.ignoresSafeArea()
            VStack(spacing: 0) {
                headerBar
                Divider().overlay(Theme.hairline)
                body(for: item)
            }
            .sheet(item: $vm.inspectedMediaInfo) { info in
                MediaInfoSheet(info: info) {
                    vm.inspectedMediaInfo = nil
                }
                .environmentObject(vm)
            }
        }
        .frame(width: 780, height: 660)
    }

    private var headerBar: some View {
        HStack(spacing: 14) {
            AsyncImage(url: item.thumbnailURL) { phase in
                if case .success(let img) = phase {
                    img.resizable().aspectRatio(contentMode: .fill)
                } else {
                    Theme.accentSoft
                }
            }
            .frame(width: 64, height: 64)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

            VStack(alignment: .leading, spacing: 3) {
                Text(item.title).font(.system(size: 17, weight: .bold)).foregroundStyle(Theme.textPrimary).lineLimit(2)
                if !item.creator.isEmpty {
                    Text(item.creator).font(.system(size: 12)).foregroundStyle(Theme.textSecondary).lineLimit(1)
                }
            }
            Spacer()
            Button { vm.closeDetail() } label: {
                Image(systemName: "xmark").font(.system(size: 13, weight: .bold))
                    .foregroundStyle(Theme.textSecondary).padding(9)
                    .background(.ultraThinMaterial, in: Circle())
            }.buttonStyle(.plain)
        }
        .padding(20)
    }

    @ViewBuilder private func body(for item: ArchiveItem) -> some View {
        if vm.loadingFiles {
            VStack(spacing: 14) { ProgressView(); Text("Loading files…").font(.system(size: 12)).foregroundStyle(Theme.textSecondary) }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let err = vm.filesError {
            Text(err).foregroundStyle(Theme.textSecondary).frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            VStack(spacing: 0) {
                actionBar
                categoryFilter
                filterAndSortBar
                fileList
            }
        }
    }

    private var actionBar: some View {
        HStack(spacing: 10) {
            Button {
                vm.playBest(item)
            } label: { Label("Play Best Stream", systemImage: "play.fill") }
                .buttonStyle(AccentButtonStyle())
            Button {
                vm.addBestToCollection(item)
            } label: { Label("Add Best to Collection", systemImage: "plus") }
                .buttonStyle(AccentButtonStyle(filled: false))
            Button {
                let subs = ArchiveRepository.pickSubtitleURLs(vm.itemFiles)
                let bundle = filteredFiles
                    .filter { ($0.category == .video || $0.category == .audio) && !$0.name.lowercased().hasSuffix(".gif") }
                    .map { f in
                        BucketTrack(
                            id: "t_\(UUID().uuidString)",
                            title: f.title.isEmpty ? "\(item.title) — \(f.name)" : "\(item.title) — \(f.title)",
                            url: f.downloadURL,
                            durationSec: f.durationSec,
                            format: f.format,
                            category: f.category,
                            source: f.source,
                            identifier: item.identifier,
                            logoURL: item.thumbnailURL?.absoluteString ?? "",
                            subtitleURLs: subs
                        )
                    }
                if bundle.isEmpty {
                    vm.showToast("No playable streams match current filters", type: .warning)
                } else {
                    vm.folderPickerTracks = (title: item.title, tracks: bundle)
                    vm.closeDetail()
                }
            } label: { Label("All → Folder…", systemImage: "folder.badge.plus") }
                .buttonStyle(AccentButtonStyle(filled: false))
            Spacer()
            Text(filteredFiles.count == vm.itemFiles.count
                 ? "\(vm.itemFiles.count) files"
                 : "\(filteredFiles.count) of \(vm.itemFiles.count) files")
                .font(.system(size: 11, weight: .medium)).foregroundStyle(Theme.textTertiary)
        }
        .padding(.horizontal, 20).padding(.vertical, 14)
    }

    private var categoryFilter: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                PillToggle(label: "All", active: vm.fileCategoryFilter == nil) { vm.fileCategoryFilter = nil }
                ForEach(categories) { cat in
                    PillToggle(label: cat.label, symbol: cat.symbol, active: vm.fileCategoryFilter == cat) {
                        vm.fileCategoryFilter = cat
                        if let formatFilter, !availableFormats.contains(formatFilter) {
                            self.formatFilter = nil
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
        }
        .padding(.bottom, 10)
    }

    private var filterAndSortBar: some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundStyle(Theme.textTertiary)
                    TextField("Filter files (e.g. Telugu, 1080p, HEVC, FLAC)…", text: $fileQuery)
                        .textFieldStyle(.plain)
                        .font(.system(size: 12.5))
                        .foregroundStyle(Theme.textPrimary)
                    if !fileQuery.isEmpty {
                        Button { fileQuery = "" } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 12))
                                .foregroundStyle(Theme.textTertiary)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 11)
                .padding(.vertical, 7)
                .glassPanel(cornerRadius: 10)

                if hasResolutionData {
                    Menu {
                        ForEach(FileResolutionFilter.allCases) { q in
                            Button {
                                resolutionFilter = q
                            } label: {
                                HStack {
                                    Text(q.label)
                                    if resolutionFilter == q { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    } label: {
                        filterChipLabel(
                            symbol: "sparkles.tv",
                            text: resolutionFilter.label,
                            active: resolutionFilter != .all
                        )
                    }
                    .menuStyle(.borderlessButton)
                    .fixedSize()
                }

                if availableFormats.count > 1 {
                    Menu {
                        Button {
                            formatFilter = nil
                        } label: {
                            HStack {
                                Text("All Formats")
                                if formatFilter == nil { Image(systemName: "checkmark") }
                            }
                        }
                        Divider()
                        ForEach(availableFormats, id: \.self) { fmt in
                            Button {
                                formatFilter = fmt
                            } label: {
                                HStack {
                                    Text(fmt)
                                    if formatFilter == fmt { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    } label: {
                        filterChipLabel(
                            symbol: "doc.badge.gearshape",
                            text: formatFilter ?? "Format",
                            active: formatFilter != nil
                        )
                    }
                    .menuStyle(.borderlessButton)
                    .fixedSize()
                }

                Menu {
                    ForEach(FileSourceFilter.allCases) { src in
                        Button {
                            sourceFilter = src
                        } label: {
                            HStack {
                                Text(src.label)
                                if sourceFilter == src { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    filterChipLabel(
                        symbol: "line.3.horizontal.decrease.circle",
                        text: sourceFilter == .all ? "Source" : sourceFilter.label,
                        active: sourceFilter != .all
                    )
                }
                .menuStyle(.borderlessButton)
                .fixedSize()

                Menu {
                    ForEach(FileSortMode.allCases) { mode in
                        Button {
                            fileSort = mode
                        } label: {
                            HStack {
                                Text(mode.label)
                                if fileSort == mode { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    filterChipLabel(
                        symbol: "arrow.up.arrow.down",
                        text: fileSort.label,
                        active: fileSort != .defaultOrder
                    )
                }
                .menuStyle(.borderlessButton)
                .fixedSize()

                if hasActiveFilters {
                    Button {
                        resetFilters()
                    } label: {
                        Image(systemName: "arrow.counterclockwise")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(Theme.accent)
                            .padding(7)
                            .glassPanel(cornerRadius: 9)
                    }
                    .buttonStyle(.plain)
                    .help("Reset file filters & sort")
                }
            }
            .padding(.horizontal, 20)
        }
        .padding(.bottom, 10)
    }

    private func filterChipLabel(symbol: String, text: String, active: Bool) -> some View {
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
    private var fileList: some View {
        if filteredFiles.isEmpty {
            VStack(spacing: 10) {
                Image(systemName: "line.3.horizontal.decrease.circle")
                    .font(.system(size: 28, weight: .light))
                    .foregroundStyle(Theme.textTertiary)
                Text("No matching files")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(Theme.textPrimary)
                if hasActiveFilters {
                    Button("Reset Filters") { resetFilters() }
                        .buttonStyle(AccentButtonStyle(filled: false))
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVStack(spacing: 8) {
                    ForEach(filteredFiles) { file in
                        FileRow(file: file, item: item).environmentObject(vm)
                    }
                }
                .padding(.horizontal, 20).padding(.bottom, 20)
            }
        }
    }
}

struct FileRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let file: ArchiveFile
    let item: ArchiveItem
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: file.category.symbol)
                .font(.system(size: 14)).foregroundStyle(Theme.accent).frame(width: 24)
            VStack(alignment: .leading, spacing: 2) {
                Text(file.name.components(separatedBy: "/").last ?? file.name)
                    .font(.system(size: 12.5, weight: .medium)).foregroundStyle(Theme.textPrimary).lineLimit(1)
                HStack(spacing: 8) {
                    Text(file.format).font(.system(size: 10.5))
                    if !file.source.isEmpty {
                        Text(file.source.uppercased())
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundStyle(file.source == "original" ? Theme.emerald : Theme.textTertiary)
                    }
                    if let disc = file.discBadge {
                        DiscBadgePill(text: disc)
                    }
                    if file.sizeBytes > 0 { Text(formatBytes(file.sizeBytes)).font(.system(size: 10.5).monospacedDigit()) }
                    if file.width > 0 { Text("\(file.width)×\(file.height)").font(.system(size: 10.5).monospacedDigit()) }
                }.foregroundStyle(Theme.textTertiary)
            }
            Spacer()
            HStack(spacing: 4) {
                if file.category == .video || file.category == .audio {
                    VaultLogoButton(tooltip: "Play in Built-in Player", tint: Theme.accent) {
                        vm.playFile(file, itemTitle: item.title, item: item)
                    } label: {
                        VaultPlayLogo()
                    }
                    VaultLogoButton(tooltip: "Open in VLC", tint: .orange) {
                        vm.playFile(file, itemTitle: item.title, item: item, using: .vlc)
                    } label: {
                        VaultVlcConeLogo()
                    }
                    VaultLogoButton(tooltip: "Open in mpv", tint: .purple) {
                        vm.playFile(file, itemTitle: item.title, item: item, using: .mpv)
                    } label: {
                        VaultMpvLogo()
                    }
                    if file.discBadge != nil {
                        VaultLogoButton(tooltip: "Open Disc in Kodi", tint: .cyan) {
                            vm.playFile(file, itemTitle: item.title, item: item, using: .kodi)
                        } label: {
                            VaultKodiLogo()
                        }
                    }
                    VaultLogoButton(tooltip: "Add to Folder…", tint: .cyan) {
                        vm.folderPickerFile = (item: item, file: file)
                        vm.closeDetail()
                    } label: {
                        Image(systemName: "folder.badge.plus")
                            .font(.system(size: 11.5))
                            .foregroundStyle(Color.cyan)
                    }
                    VaultLogoButton(tooltip: "Add to Active Collection", tint: Theme.accent) {
                        vm.addFileToCollection(file, item: item)
                    } label: {
                        Image(systemName: "square.stack.3d.up.fill")
                            .font(.system(size: 11))
                            .foregroundStyle(Theme.textSecondary)
                    }
                }
                VaultLogoButton(tooltip: "Download file (8-thread fast)") {
                    vm.downloadFile(file, itemTitle: item.title)
                } label: {
                    Image(systemName: "arrow.down.circle")
                        .font(.system(size: 12))
                        .foregroundStyle(Theme.textSecondary)
                }
                Menu {
                    fileContextMenu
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
        .contextMenu { fileContextMenu }
    }

    @ViewBuilder
    private var fileContextMenu: some View {
        if file.category == .video || file.category == .audio {
            Button {
                vm.playFile(file, itemTitle: item.title, item: item, using: .builtInVLC)
            } label: {
                Label("Play in Built-in VLC", systemImage: "cone.fill")
            }
            Button {
                vm.playFile(file, itemTitle: item.title, item: item, using: .builtInAVKit)
            } label: {
                Label("Play in Built-in AVKit", systemImage: "play.fill")
            }

            if let url = URL(string: file.downloadURL) {
                let title = file.title.isEmpty ? "\(item.title) — \(file.name)" : "\(item.title) — \(file.title)"
                Menu {
                    ForEach(PlayerEngine.externalPlayers) { engine in
                        Button {
                            vm.openExternalPlayer(engine, url: url, title: title)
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
        }

        Button {
            vm.downloadFile(file, itemTitle: item.title)
        } label: {
            Label("Download File (8-Thread Fast)", systemImage: "arrow.down.circle")
        }

        Button {
            vm.copyToClipboard(file.downloadURL, label: "direct link")
        } label: {
            Label("Copy Direct Stream Link", systemImage: "link")
        }

        Button {
            vm.inspectFile(file, item: item)
        } label: {
            Label("Media Info…", systemImage: "info.circle")
        }

        if file.category == .video || file.category == .audio {
            Divider()
            Button {
                vm.addFileToCollection(file, item: item)
            } label: {
                Label("Add to Collection", systemImage: "plus.circle")
            }
        }
    }
}
