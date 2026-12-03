import SwiftUI

enum NavSection: String, CaseIterable, Identifiable {
    case search, collections, favorites, settings
    var id: String { rawValue }
    var label: String {
        switch self {
        case .search: return "Search & Rank"
        case .collections: return "Collections"
        case .favorites: return "Favorites"
        case .settings: return "Settings"
        }
    }
    var symbol: String {
        switch self {
        case .search: return "magnifyingglass"
        case .collections: return "square.stack.3d.up"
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

    @Published var state: PersistedState
    @Published var statusBanner: String?
    @Published var nowPlayingURL: URL?
    @Published var nowPlayingTitle: String = ""

    // View mode + theme (mirror persisted settings, published for instant UI updates)
    @Published var viewMode: ViewMode = .grid
    @Published var appTheme: AppTheme = .dark

    // Autocomplete
    @Published var suggestions: [String] = []
    @Published var showSuggestions = false
    private var suggestTask: Task<Void, Never>?

    private var searchTask: Task<Void, Never>?

    init() {
        let loaded = storage.load()
        self.state = loaded
        self.viewMode = loaded.settings.viewMode
        self.appTheme = loaded.settings.theme
        ThemeKit.current = loaded.settings.theme
    }

    var activeBucket: StreamBucket {
        state.buckets.first(where: { $0.id == state.activeBucketID }) ?? state.buckets[0]
    }

    func isFavorite(_ item: ArchiveItem) -> Bool {
        state.favorites.contains(where: { $0.identifier == item.identifier })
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
        if let banner { statusBanner = banner }
        storage.save(state)
    }
}
