import SwiftUI
import AVFoundation

enum NavSection: String, CaseIterable, Identifiable {
    case search, collections, folders, downloads, favorites, settings
    var id: String { rawValue }
    var label: String {
        switch self {
        case .search: return "Search & Rank"
        case .collections: return "Collections"
        case .folders: return "Folders"
        case .downloads: return "Downloads"
        case .favorites: return "Favorites"
        case .settings: return "Settings"
        }
    }
    var symbol: String {
        switch self {
        case .search: return "magnifyingglass"
        case .collections: return "square.stack.3d.up"
        case .folders: return "folder"
        case .downloads: return "arrow.down.circle"
        case .favorites: return "heart"
        case .settings: return "gearshape"
        }
    }
}

@MainActor
final class VaultViewModel: ObservableObject {
    let repo = ArchiveRepository.shared
    let storage = VaultStorage.shared

    @Published var nav: NavSection = .search
    @Published var query: String = ""
    @Published var scope: MediaScope = .all
    @Published var sortMode: SortMode = .composite
    @Published var searchSourceFilter: FileSourceFilter = .all

    @Published var searching = false
    @Published var hasSearched = false
    @Published var numFound = 0
    @Published var latencyMs = 0
    @Published var searchError: String?
    @Published var results: [ArchiveItem] = []

    @Published var selectedItem: ArchiveItem?
    @Published var loadingFiles = false
    @Published var filesError: String?
    @Published var itemFiles: [ArchiveFile] = []
    @Published var fileCategoryFilter: FileCategory?

    // Folders & Hierarchies
    @Published var currentFolderID: String? = nil
    @Published var folderQuery: String = ""
    @Published var folderTypeFilter: FolderTypeFilter = .all
    @Published var folderSourceFilter: FileSourceFilter = .all
    @Published var folderAudioFilter: FolderAudioCodecFilter = .all
    @Published var folderPickerItem: ArchiveItem?
    @Published var folderPickerFile: (item: ArchiveItem, file: ArchiveFile)?
    @Published var folderPickerTracks: (title: String, tracks: [BucketTrack])?
    @Published var showBatchFolderPicker: Bool = false
    @Published var showCommandPalette: Bool = false

    @Published var state: PersistedState
    let toastManager = ToastStackManager()
    @Published var nowPlayingPlayer: AVPlayer?
    @Published var nowPlayingURL: URL?
    @Published var nowPlayingPlayableURL: URL?
    @Published var nowPlayingBoosted: Bool = false
    @Published var nowPlayingTitle: String = ""
    @Published var nowPlayingUseVLC: Bool = true
    @Published var nowPlayingMediaInfo: MediaInfoSnapshot?
    @Published var inspectedMediaInfo: MediaInfoSnapshot?

    @Published var downloads: [DownloadTaskItem] = []
    var downloadTasks: [UUID: Task<Void, Never>] = [:]
    let streamProxy = FastStreamProxy()
    var playbackSetupTask: Task<Void, Never>?

    // View mode + theme (mirror persisted settings, published for instant UI updates)
    @Published var viewMode: ViewMode = .grid
    @Published var appTheme: AppTheme = .dark

    // Autocomplete
    @Published var suggestions: [String] = []
    @Published var showSuggestions = false
    private var suggestTask: Task<Void, Never>?

    private var searchTask: Task<Void, Never>?

    init() {
        let loaded = storage.loadAndSeed()
        self.state = loaded
        self.viewMode = loaded.settings.viewMode
        self.appTheme = loaded.settings.theme
        ThemeKit.current = loaded.settings.theme
    }

    var filteredResults: [ArchiveItem] {
        ArchiveRepository.filterSearchResults(results, sourceFilter: searchSourceFilter)
    }

    var activeBucket: StreamBucket {
        state.buckets.first(where: { $0.id == state.activeBucketID }) ?? state.buckets[0]
    }

    var totalFolderTracksCount: Int {
        state.folders.reduce(0) { $0 + $1.tracks.count }
    }

    var rootFolders: [MediaFolder] {
        state.folders.filter { $0.parentId == nil }
    }

    var currentFolder: MediaFolder? {
        guard let id = currentFolderID else { return nil }
        return state.folders.first { $0.id == id }
    }

    func subfolders(of parentID: String?) -> [MediaFolder] {
        state.folders.filter { $0.parentId == parentID }
    }

    func recursiveTrackCount(for folderID: String) -> Int {
        var visited = Set<String>()
        var queue = [folderID]
        var total = 0
        while !queue.isEmpty {
            let cur = queue.removeFirst()
            guard visited.insert(cur).inserted else { continue }
            if let f = state.folders.first(where: { $0.id == cur }) {
                total += f.tracks.count
            }
            for child in state.folders where child.parentId == cur {
                queue.append(child.id)
            }
        }
        return total
    }

    func breadcrumbFolders() -> [MediaFolder] {
        var chain: [MediaFolder] = []
        var curID = currentFolderID
        var guardSet = Set<String>()
        while let id = curID, guardSet.insert(id).inserted,
              let f = state.folders.first(where: { $0.id == id }) {
            chain.append(f)
            curID = f.parentId
        }
        return chain.reversed()
    }

    func folderFullPath(_ folderID: String) -> String {
        var parts: [String] = []
        var curID: String? = folderID
        var guardSet = Set<String>()
        while let id = curID, guardSet.insert(id).inserted,
              let f = state.folders.first(where: { $0.id == id }) {
            parts.append(f.name)
            curID = f.parentId
        }
        return parts.reversed().joined(separator: " / ")
    }

    var isFolderFiltering: Bool {
        !folderQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            || folderTypeFilter != .all
            || folderSourceFilter != .all
            || folderAudioFilter != .all
    }

    var folderSearchMatches: [FolderSearchMatch] {
        let all = state.folders
        let scoped: [MediaFolder]
        if let rootID = currentFolderID {
            var ids = Set<String>()
            var queue = [rootID]
            while !queue.isEmpty {
                let cur = queue.removeFirst()
                if ids.insert(cur).inserted {
                    for child in all where child.parentId == cur {
                        queue.append(child.id)
                    }
                }
            }
            scoped = all.filter { ids.contains($0.id) }
        } else {
            scoped = all
        }

        let tokens = folderQuery
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .split(whereSeparator: { $0.isWhitespace })
            .map(String.init)

        var out: [FolderSearchMatch] = []
        for folder in scoped where !folder.tracks.isEmpty {
            let path = folderFullPath(folder.id)
            for track in folder.tracks {
                switch folderTypeFilter {
                case .all: break
                case .video: if track.category != .video { continue }
                case .audio: if track.category != .audio { continue }
                case .other: if track.category == .video || track.category == .audio { continue }
                }
                switch folderSourceFilter {
                case .all: break
                case .original: if track.source.lowercased() != "original" { continue }
                case .derivative: if track.source.lowercased() == "original" { continue }
                }
                if folderAudioFilter != .all {
                    let hayAudio = "\(track.format) \(track.title)".lowercased()
                    switch folderAudioFilter {
                    case .all: break
                    case .surround51Plus:
                        let cues = ["5.1", "7.1", "6ch", "8ch", "5ch", "surround", "atmos", "dts", "truehd", "dd+", "eac3", "ac3", "dolby"]
                        if !cues.contains(where: { hayAudio.contains($0) }) { continue }
                    case .atmosTrueHD:
                        if !(hayAudio.contains("atmos") || hayAudio.contains("truehd")) { continue }
                    case .dts:
                        if !hayAudio.contains("dts") { continue }
                    case .dolby:
                        let cues = ["dolby", "dd+", "ac3", "eac3"]
                        if !cues.contains(where: { hayAudio.contains($0) }) { continue }
                    case .flacPcm:
                        let cues = ["flac", "pcm", "lpcm", "wav"]
                        if !cues.contains(where: { hayAudio.contains($0) }) { continue }
                    }
                }
                if !tokens.isEmpty {
                    let hay = "\(track.title) \(track.format) \(track.identifier) \(track.source) \(path)".lowercased()
                    if !tokens.allSatisfy({ hay.contains($0) }) { continue }
                }
                out.append(FolderSearchMatch(folder: folder, folderPath: path, track: track))
            }
        }
        return out
    }

    func isFavorite(_ item: ArchiveItem) -> Bool {
        state.favorites.contains(where: { $0.identifier == item.identifier })
    }

    var activeDownloadCount: Int {
        downloads.filter { $0.status == .preparing || $0.status == .downloading }.count
    }

    // MARK: - Search

    func runSearch() {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return }
        searchTask?.cancel()
        suggestTask?.cancel()
        showSuggestions = false
        recordRecent(q)
        searching = true; hasSearched = true; searchError = nil; selectedItem = nil; nav = .search
        searchTask = Task {
            do {
                let resp = try await repo.search(query: q, scope: scope, sortMode: sortMode)
                if Task.isCancelled { return }
                self.results = resp.items
                self.numFound = resp.numFound
                self.latencyMs = resp.latencyMs
                self.searching = false
            } catch {
                if Task.isCancelled { return }
                self.searching = false
                self.searchError = error.localizedDescription
            }
        }
    }

    func applySort(_ mode: SortMode) {
        sortMode = mode
        results = ArchiveRepository.sortItems(results, mode: mode)
    }

    // MARK: - View mode & theme

    func setViewMode(_ mode: ViewMode) {
        viewMode = mode
        state.settings.viewMode = mode
        persist(nil)
    }

    func setPreferredPlayer(_ engine: PlayerEngine) {
        state.settings.preferredPlayer = engine
        persist("Default player: \(engine.label)")
    }

    func setStreamBooster(_ enabled: Bool) {
        state.settings.enableStreamBooster = enabled
        persist(enabled ? "Stream booster enabled (6× parallel chunks)" : "Stream booster disabled")
    }

    func toggleTheme() {
        let next: AppTheme = appTheme == .dark ? .paper : .dark
        setTheme(next)
    }

    func setTheme(_ theme: AppTheme) {
        appTheme = theme
        ThemeKit.current = theme
        state.settings.theme = theme
        persist(nil)
    }

    // MARK: - Autocomplete

    func onQueryChanged(_ text: String) {
        if text == query && text.isEmpty && !showSuggestions {
            return
        }
        query = text
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        suggestTask?.cancel()

        // Instant local matches from recent searches (prefix, case-insensitive)
        let local = state.recentSearches.filter {
            $0.lowercased().hasPrefix(trimmed.lowercased()) && $0.lowercased() != trimmed.lowercased()
        }

        guard trimmed.count >= 2 else {
            suggestions = Array(local.prefix(6))
            showSuggestions = !suggestions.isEmpty
            return
        }
        suggestions = Array(local.prefix(3))
        showSuggestions = !suggestions.isEmpty

        // Debounced live title suggestions from Archive.org
        suggestTask = Task {
            try? await Task.sleep(nanoseconds: 260_000_000)
            if Task.isCancelled { return }
            let remote = await repo.suggestTitles(trimmed, scope: scope)
            if Task.isCancelled { return }
            var merged = local
            for r in remote where !merged.contains(where: { $0.caseInsensitiveCompare(r) == .orderedSame }) {
                merged.append(r)
            }
            self.suggestions = Array(merged.prefix(8))
            self.showSuggestions = !self.suggestions.isEmpty
        }
    }

    func openSearchSuggestions() {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let local = state.recentSearches.filter {
            trimmed.isEmpty || ($0.lowercased().hasPrefix(trimmed.lowercased()) && $0.lowercased() != trimmed.lowercased())
        }
        if trimmed.count < 2 {
            suggestions = Array(local.prefix(6))
            showSuggestions = !suggestions.isEmpty
        } else {
            onQueryChanged(query)
        }
    }

    func chooseSuggestion(_ s: String) {
        query = s
        suggestions = []
        showSuggestions = false
        runSearch()
    }

    func dismissSuggestions() {
        showSuggestions = false
    }

    func setScope(_ s: MediaScope) {
        scope = s
        if !query.trimmingCharacters(in: .whitespaces).isEmpty { runSearch() }
    }

    private func recordRecent(_ q: String) {
        var list = state.recentSearches.filter { $0.caseInsensitiveCompare(q) != .orderedSame }
        list.insert(q, at: 0)
        state.recentSearches = Array(list.prefix(12))
        persist(nil)
    }

    func clearRecent() { state.recentSearches = []; persist("Cleared recent searches") }

    func persist(_ banner: String?) {
        if let banner { toastManager.show(banner, type: .success) }
        storage.save(state)
    }

    func showToast(_ message: String, type: ToastNotification.ToastType = .info) {
        toastManager.show(message, type: type)
    }
}
