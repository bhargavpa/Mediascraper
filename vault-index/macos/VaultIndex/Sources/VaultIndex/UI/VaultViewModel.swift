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

    private var searchTask: Task<Void, Never>?

    init() {
        self.state = storage.load()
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
