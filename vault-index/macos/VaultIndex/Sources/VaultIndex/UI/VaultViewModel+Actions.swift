import SwiftUI

extension VaultViewModel {

    // MARK: - Item detail

    func openDetail(_ item: ArchiveItem) {
        selectedItem = item
        fileCategoryFilter = nil
        Task {
            if let cached = await repo.cachedItemFiles(item.identifier) {
                self.itemFiles = cached; self.loadingFiles = false; return
            }
            self.loadingFiles = true; self.filesError = nil; self.itemFiles = []
            do {
                let files = try await repo.fetchItemFiles(item.identifier)
                self.itemFiles = files; self.loadingFiles = false
            } catch {
                self.loadingFiles = false
                self.filesError = error.localizedDescription
            }
        }
    }

    func closeDetail() { selectedItem = nil }

    // MARK: - Playback

    func playBest(_ item: ArchiveItem) {
        Task {
            var files = await repo.cachedItemFiles(item.identifier) ?? []
            if files.isEmpty {
                files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
            }
            guard let best = ArchiveRepository.pickBestPlayableFile(files), let url = URL(string: best.downloadURL) else {
                self.statusBanner = "No playable stream found in \(item.title)"; return
            }
            self.nowPlayingURL = url
            self.nowPlayingTitle = item.title
        }
    }

    func playFile(_ file: ArchiveFile, itemTitle: String) {
        guard let url = URL(string: file.downloadURL) else { return }
        nowPlayingURL = url
        nowPlayingTitle = file.title.isEmpty ? "\(itemTitle) — \(file.name)" : "\(itemTitle) — \(file.title)"
    }

    func playTrack(_ track: BucketTrack) {
        guard let url = URL(string: track.url) else { return }
        nowPlayingURL = url
        nowPlayingTitle = track.title
    }

    func stopPlayback() { nowPlayingURL = nil }

    // MARK: - Favorites

    func toggleFavorite(_ item: ArchiveItem) {
        if isFavorite(item) {
            state.favorites.removeAll { $0.identifier == item.identifier }
            persist("Removed from Favorites")
        } else {
            state.favorites.insert(item, at: 0)
            persist("Saved to Favorites")
        }
    }

    // MARK: - Collections / buckets

    func addBestToCollection(_ item: ArchiveItem) {
        Task {
            var files = await repo.cachedItemFiles(item.identifier) ?? []
            if files.isEmpty {
                files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
            }
            guard let best = ArchiveRepository.pickBestPlayableFile(files) else {
                self.statusBanner = "No playable stream in \(item.title)"; return
            }
            let track = BucketTrack(
                id: "t_\(UUID().uuidString)",
                title: item.title,
                url: best.downloadURL,
                durationSec: best.durationSec,
                format: best.format,
                category: best.category,
                identifier: item.identifier,
                logoURL: item.thumbnailURL?.absoluteString ?? "",
                subtitleURLs: ArchiveRepository.pickSubtitleURLs(files)
            )
            self.addTracks([track])
        }
    }

    func addFileToCollection(_ file: ArchiveFile, item: ArchiveItem) {
        let track = BucketTrack(
            id: "t_\(UUID().uuidString)",
            title: file.title.isEmpty ? "\(item.title) — \(file.name)" : "\(item.title) — \(file.title)",
            url: file.downloadURL,
            durationSec: file.durationSec,
            format: file.format,
            category: file.category,
            identifier: item.identifier,
            logoURL: item.thumbnailURL?.absoluteString ?? "",
            subtitleURLs: ArchiveRepository.pickSubtitleURLs(itemFiles)
        )
        addTracks([track])
    }

    func addTracks(_ tracks: [BucketTrack]) {
        guard !tracks.isEmpty else { return }
        let active = activeBucket
        let existing = Set(active.tracks.map { $0.url })
        let fresh = tracks.filter { !existing.contains($0.url) }
        guard !fresh.isEmpty else { statusBanner = "Already in \"\(active.name)\""; return }
        state.buckets = state.buckets.map { b in
            b.id == active.id ? { var c = b; c.tracks += fresh; return c }() : b
        }
        persist("Added \(fresh.count) stream(s) to \"\(active.name)\"")
    }

    func createBucket(_ name: String) {
        let clean = name.trimmingCharacters(in: .whitespaces)
        guard !clean.isEmpty else { return }
        let b = StreamBucket(id: "b_\(Int(Date().timeIntervalSince1970 * 1000))", name: clean, slug: VaultStorage.slugify(clean))
        state.buckets.append(b)
        state.activeBucketID = b.id
        persist("Created collection \"\(clean)\"")
    }

    func selectBucket(_ id: String) { state.activeBucketID = id; persist(nil) }

    func removeTrack(_ trackID: String) {
        let active = activeBucket
        state.buckets = state.buckets.map { b in
            b.id == active.id ? { var c = b; c.tracks.removeAll { $0.id == trackID }; return c }() : b
        }
        persist(nil)
    }

    func exportActiveBucket() {
        if let url = storage.exportBucketM3u8(activeBucket) {
            statusBanner = "Saved M3U8 to \(url.path)"
        }
    }

    func importM3u(_ urlStr: String) {
        let clean = urlStr.trimmingCharacters(in: .whitespaces)
        guard !clean.isEmpty else { return }
        statusBanner = "Importing playlist…"
        Task {
            do {
                let tracks = try await repo.importM3uFromURL(clean)
                if tracks.isEmpty { self.statusBanner = "No stream links found"; return }
                self.state.settings.preferredM3u8URL = clean
                self.addTracks(tracks)
            } catch { self.statusBanner = "Import failed: \(error.localizedDescription)" }
        }
    }
}
