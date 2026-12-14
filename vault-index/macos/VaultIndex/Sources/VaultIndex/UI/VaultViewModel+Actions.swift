import SwiftUI
import AVFoundation
import AppKit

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

    func playBest(_ item: ArchiveItem, using engine: PlayerEngine? = nil) {
        let chosen = engine ?? state.settings.preferredPlayer
        Task {
            var files = await repo.cachedItemFiles(item.identifier) ?? []
            if files.isEmpty {
                files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
            }
            guard let best = ArchiveRepository.pickBestPlayableFile(files, preferAVKitCompatible: chosen == .builtInAVKit),
                  let url = URL(string: best.downloadURL) else {
                self.showToast("No playable stream found in \(item.title)", type: .warning); return
            }
            let info = self.buildMediaInfo(item: item, file: best, subtitleURLs: ArchiveRepository.pickSubtitleURLs(files))
            self.launchPlayback(url: url, title: item.title, info: info, engine: chosen)
        }
    }

    func playFile(_ file: ArchiveFile, itemTitle: String, item: ArchiveItem? = nil, using engine: PlayerEngine? = nil) {
        guard let url = URL(string: file.downloadURL) else { return }
        let chosen = engine ?? state.settings.preferredPlayer
        let title = file.title.isEmpty ? "\(itemTitle) — \(file.name)" : "\(itemTitle) — \(file.title)"
        let info = buildMediaInfo(item: item, file: file, fallbackTitle: itemTitle)
        launchPlayback(url: url, title: title, info: info, engine: chosen)
    }

    func playTrack(_ track: BucketTrack, using engine: PlayerEngine? = nil) {
        guard let url = URL(string: track.url) else { return }
        let chosen = engine ?? state.settings.preferredPlayer
        let info = buildMediaInfo(track: track)
        launchPlayback(url: url, title: track.title, info: info, engine: chosen)
    }

    private func launchPlayback(url: URL, title: String, info: MediaInfoSnapshot, engine: PlayerEngine) {
        if engine.isBuiltIn {
            startPlayback(url: url, title: title, info: info, engine: engine)
        } else {
            openExternalPlayer(engine, url: url, title: title)
        }
    }

    private func startPlayback(url: URL, title: String, info: MediaInfoSnapshot, engine: PlayerEngine = .builtIn) {
        playbackSetupTask?.cancel()
        streamProxy.stop()
        nowPlayingPlayer?.pause()
        nowPlayingPlayer = nil

        let useVLC = shouldUseVLC(for: url, engine: engine)
        nowPlayingUseVLC = useVLC
        nowPlayingMediaInfo = info
        nowPlayingBoosted = false
        nowPlayingPlayableURL = nil
        nowPlayingURL = url
        nowPlayingTitle = title

        let boosterEnabled = state.settings.enableStreamBooster && !url.isFileURL
        playbackSetupTask = Task {
            let resolved: (url: URL, boosted: Bool)
            if boosterEnabled {
                resolved = await streamProxy.start(for: url)
            } else {
                resolved = (url, false)
            }
            if Task.isCancelled || self.nowPlayingURL != url { return }
            self.nowPlayingBoosted = resolved.boosted
            self.nowPlayingPlayableURL = resolved.url
            if !self.nowPlayingUseVLC {
                let player = AVPlayer(url: resolved.url)
                player.play()
                self.nowPlayingPlayer = player
            }
        }
    }

    func switchBuiltInEngine(useVLC: Bool) {
        guard let playable = nowPlayingPlayableURL ?? nowPlayingURL else { return }
        nowPlayingPlayer?.pause()
        nowPlayingPlayer = nil
        nowPlayingUseVLC = useVLC
        if !useVLC {
            let player = AVPlayer(url: playable)
            player.play()
            nowPlayingPlayer = player
        }
    }

    private func shouldUseVLC(for url: URL, engine: PlayerEngine) -> Bool {
        switch engine {
        case .builtInVLC: return true
        case .builtInAVKit: return false
        case .builtIn:
            let ext = url.pathExtension.lowercased()
            let avkitNative: Set<String> = ["mp4", "m4v", "mov", "m3u8", "mp3", "m4a", "aac", "wav"]
            return !avkitNative.contains(ext)
        default:
            return true
        }
    }

    func stopPlayback() {
        playbackSetupTask?.cancel()
        playbackSetupTask = nil
        streamProxy.stop()
        nowPlayingPlayer?.pause()
        nowPlayingPlayer = nil
        nowPlayingPlayableURL = nil
        nowPlayingBoosted = false
        nowPlayingURL = nil
        nowPlayingMediaInfo = nil
    }

    // MARK: - Multi-Threaded File Downloads

    func downloadBest(_ item: ArchiveItem) {
        Task {
            var files = await repo.cachedItemFiles(item.identifier) ?? []
            if files.isEmpty {
                files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
            }
            guard let best = ArchiveRepository.pickBestPlayableFile(files),
                  let url = URL(string: best.downloadURL) else {
                self.showToast("No downloadable stream found in \(item.title)", type: .warning); return
            }
            let fileName = best.name.components(separatedBy: "/").last ?? best.name
            self.downloadURL(url, title: item.title, fileName: fileName)
        }
    }

    func downloadFile(_ file: ArchiveFile, itemTitle: String) {
        guard let url = URL(string: file.downloadURL) else { return }
        let fileName = file.name.components(separatedBy: "/").last ?? file.name
        downloadURL(url, title: itemTitle, fileName: fileName)
    }

    func downloadTrack(_ track: BucketTrack) {
        guard let url = URL(string: track.url) else { return }
        let fileName = url.lastPathComponent.isEmpty ? "\(track.title).mp4" : url.lastPathComponent
        downloadURL(url, title: track.title, fileName: fileName)
    }

    func downloadURL(_ url: URL, title: String, fileName: String) {
        let entry = DownloadTaskItem(title: title, fileName: fileName, sourceURL: url, status: .preparing)
        let id = entry.id
        downloads.insert(entry, at: 0)
        showToast("Starting fast multi-thread download: \(fileName)", type: .info)

        let task = Task { [weak self] in
            do {
                let destURL = try await MultiThreadDownloader.download(
                    url: url,
                    suggestedFileName: fileName,
                    threads: 8
                ) { downloaded, total, speed, actualThreads in
                    Task { @MainActor [weak self] in
                        guard let self, let idx = self.downloads.firstIndex(where: { $0.id == id }) else { return }
                        self.downloads[idx].downloadedBytes = downloaded
                        self.downloads[idx].totalBytes = total
                        self.downloads[idx].speedBytesPerSec = speed
                        self.downloads[idx].threadCount = actualThreads
                        if self.downloads[idx].status == .preparing {
                            self.downloads[idx].status = .downloading
                        }
                    }
                }
                guard let self else { return }
                if let idx = self.downloads.firstIndex(where: { $0.id == id }) {
                    self.downloads[idx].destinationURL = destURL
                    self.downloads[idx].status = .completed
                    self.downloads[idx].downloadedBytes = max(self.downloads[idx].downloadedBytes, self.downloads[idx].totalBytes)
                }
                self.downloadTasks.removeValue(forKey: id)
                self.showToast("Downloaded \(destURL.lastPathComponent) to Downloads", type: .success)
            } catch is CancellationError {
                guard let self else { return }
                if let idx = self.downloads.firstIndex(where: { $0.id == id }) {
                    self.downloads[idx].status = .cancelled
                }
                self.downloadTasks.removeValue(forKey: id)
            } catch {
                guard let self else { return }
                if let idx = self.downloads.firstIndex(where: { $0.id == id }) {
                    self.downloads[idx].status = .failed(error.localizedDescription)
                }
                self.downloadTasks.removeValue(forKey: id)
                self.showToast("Download failed: \(error.localizedDescription)", type: .error)
            }
        }
        downloadTasks[id] = task
    }

    func cancelDownload(_ id: UUID) {
        downloadTasks[id]?.cancel()
        downloadTasks.removeValue(forKey: id)
        if let idx = downloads.firstIndex(where: { $0.id == id }) {
            downloads[idx].status = .cancelled
        }
    }

    func removeDownload(_ id: UUID) {
        cancelDownload(id)
        downloads.removeAll { $0.id == id }
    }

    func revealInFinder(_ url: URL) {
        NSWorkspace.shared.activateFileViewerSelecting([url])
    }

    func playLocalFile(_ url: URL, title: String) {
        let info = MediaInfoSnapshot(title: title, kind: "Local File", format: url.pathExtension.uppercased(), streamURL: url.absoluteString)
        startPlayback(url: url, title: title, info: info, engine: state.settings.preferredPlayer.isBuiltIn ? state.settings.preferredPlayer : .builtIn)
    }

    // MARK: - Clipboard, External Players & Media Info

    func copyToClipboard(_ text: String, label: String) {
        let pb = NSPasteboard.general
        pb.clearContents()
        pb.setString(text, forType: .string)
        showToast("Copied \(label)", type: .success)
    }

    func copyBestStreamURL(_ item: ArchiveItem) {
        Task {
            var files = await repo.cachedItemFiles(item.identifier) ?? []
            if files.isEmpty {
                files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
            }
            guard let best = ArchiveRepository.pickBestPlayableFile(files) else {
                self.showToast("No playable stream found in \(item.title)", type: .warning); return
            }
            self.copyToClipboard(best.downloadURL, label: "stream URL")
        }
    }

    func openExternalPlayer(_ engine: PlayerEngine, url: URL, title: String) {
        if engine.isBuiltIn {
            let info = nowPlayingMediaInfo ?? MediaInfoSnapshot(title: title, kind: "Stream", streamURL: url.absoluteString)
            startPlayback(url: url, title: title, info: info, engine: engine)
            return
        }

        if let appURL = engine.installedAppURL {
            if nowPlayingURL != nil { stopPlayback() }
            if engine == .iina,
               let encoded = url.absoluteString.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
               let schemeURL = URL(string: "iina://open?url=\(encoded)") {
                NSWorkspace.shared.open(schemeURL)
                showToast("Opened in IINA", type: .success)
                return
            }
            let cfg = NSWorkspace.OpenConfiguration()
            cfg.activates = true
            NSWorkspace.shared.open([url], withApplicationAt: appURL, configuration: cfg) { _, error in
                Task { @MainActor in
                    if let error {
                        self.showToast("Failed to open \(engine.label): \(error.localizedDescription)", type: .error)
                    } else {
                        self.showToast("Opened in \(engine.label)", type: .success)
                    }
                }
            }
            return
        }

        if let cliPath = engine.installedCLIPath {
            if nowPlayingURL != nil { stopPlayback() }
            let proc = Process()
            proc.executableURL = URL(fileURLWithPath: cliPath)
            proc.arguments = ["--force-window=yes", "--title=\(title)", url.absoluteString]
            do {
                try proc.run()
                showToast("Launched \(engine.label)", type: .success)
            } catch {
                showToast("Failed to launch \(engine.label): \(error.localizedDescription)", type: .error)
            }
            return
        }

        copyToClipboard(url.absoluteString, label: "stream URL")
        showToast("\(engine.label) not installed — copied stream URL to clipboard", type: .warning)
    }

    func openInBrowser(_ url: URL) {
        NSWorkspace.shared.open(url)
    }

    func inspectItem(_ item: ArchiveItem) {
        Task {
            let cached = await repo.cachedItemFiles(item.identifier)
            let best = cached.flatMap { ArchiveRepository.pickBestPlayableFile($0) }
            let subs = cached.map { ArchiveRepository.pickSubtitleURLs($0) } ?? []
            self.inspectedMediaInfo = self.buildMediaInfo(item: item, file: best, subtitleURLs: subs)
        }
    }

    func inspectFile(_ file: ArchiveFile, item: ArchiveItem) {
        inspectedMediaInfo = buildMediaInfo(item: item, file: file, subtitleURLs: ArchiveRepository.pickSubtitleURLs(itemFiles))
    }

    func inspectTrack(_ track: BucketTrack) {
        inspectedMediaInfo = buildMediaInfo(track: track)
    }

    private func buildMediaInfo(item: ArchiveItem? = nil, file: ArchiveFile? = nil, fallbackTitle: String = "", subtitleURLs: [String] = []) -> MediaInfoSnapshot {
        let title = item?.title ?? (file?.title.isEmpty == false ? file!.title : fallbackTitle)
        let res = (file?.width ?? 0) > 0 && (file?.height ?? 0) > 0 ? "\(file!.width)×\(file!.height)" : ""
        let dur: String = {
            if let lbl = file?.durationLabel, !lbl.isEmpty { return formatDuration(lbl) }
            if let sec = file?.durationSec, sec > 0 { return formatSeconds(sec) }
            return ""
        }()
        let id = item?.identifier ?? ""
        return MediaInfoSnapshot(
            title: title.isEmpty ? (file?.name ?? "Stream") : title,
            subtitle: item?.creator ?? "",
            kind: file?.category.label ?? item?.mediatype.capitalized ?? "Media",
            format: file?.format ?? (item?.formats.first ?? ""),
            resolution: res,
            duration: dur,
            sizeBytes: file?.sizeBytes ?? item?.itemSize ?? 0,
            bitrate: file?.bitrate ?? "",
            source: file?.source ?? "",
            identifier: id,
            streamURL: file?.downloadURL ?? "",
            archiveURL: id.isEmpty ? "" : "https://archive.org/details/\(id)",
            year: item?.year ?? 0,
            downloads: item?.downloads ?? 0,
            rating: item?.avgRating ?? 0,
            numReviews: item?.numReviews ?? 0,
            formats: item?.formats ?? [],
            collections: item?.collections ?? [],
            description: item?.description ?? "",
            subtitleURLs: subtitleURLs
        )
    }

    private func buildMediaInfo(track: BucketTrack) -> MediaInfoSnapshot {
        MediaInfoSnapshot(
            title: track.title,
            kind: track.category.label,
            format: track.format,
            duration: track.durationSec > 0 ? formatSeconds(track.durationSec) : "",
            identifier: track.identifier,
            streamURL: track.url,
            archiveURL: track.identifier.isEmpty ? "" : "https://archive.org/details/\(track.identifier)",
            subtitleURLs: track.subtitleURLs
        )
    }

    private func formatDuration(_ raw: String) -> String {
        if raw.contains(":") { return raw }
        if let secs = Double(raw) { return formatSeconds(Int(secs)) }
        return raw
    }

    private func formatSeconds(_ total: Int) -> String {
        let h = total / 3600
        let m = (total % 3600) / 60
        let s = total % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%d:%02d", m, s)
    }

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
                self.showToast("No playable stream in \(item.title)", type: .warning); return
            }
            let track = self.addBestToCollectionTrackBuilder(item, files: files, best: best)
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
            source: file.source,
            identifier: item.identifier,
            logoURL: item.thumbnailURL?.absoluteString ?? "",
            subtitleURLs: ArchiveRepository.pickSubtitleURLs(itemFiles)
        )
        addTracks([track])
    }

    func addBestToCollectionTrackBuilder(_ item: ArchiveItem, files: [ArchiveFile], best: ArchiveFile) -> BucketTrack {
        BucketTrack(
            id: "t_\(UUID().uuidString)",
            title: item.title,
            url: best.downloadURL,
            durationSec: best.durationSec,
            format: best.format,
            category: best.category,
            source: best.source,
            identifier: item.identifier,
            logoURL: item.thumbnailURL?.absoluteString ?? "",
            subtitleURLs: ArchiveRepository.pickSubtitleURLs(files)
        )
    }

    func addTracks(_ tracks: [BucketTrack]) {
        guard !tracks.isEmpty else { return }
        let active = activeBucket
        let existing = Set(active.tracks.map { $0.url })
        let fresh = tracks.filter { !existing.contains($0.url) }
        guard !fresh.isEmpty else { showToast("Already in \"\(active.name)\"", type: .info); return }
        state.buckets = state.buckets.map { b in
            b.id == active.id ? { var c = b; c.tracks += fresh; return c }() : b
        }
        persist("Added \(fresh.count) stream(s) to \"\(active.name)\"")
    }

    func addAllFilteredResultsToBucket() {
        let items = filteredResults
        guard !items.isEmpty else { return }
        showToast("Resolving \(items.count) items for \"\(activeBucket.name)\"…", type: .info)
        Task {
            var tracks: [BucketTrack] = []
            for item in items.prefix(50) {
                var files = await repo.cachedItemFiles(item.identifier) ?? []
                if files.isEmpty {
                    files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
                }
                if let best = ArchiveRepository.pickBestPlayableFile(files) {
                    tracks.append(self.addBestToCollectionTrackBuilder(item, files: files, best: best))
                }
            }
            if tracks.isEmpty {
                self.showToast("No playable streams found in filtered results", type: .warning)
            } else {
                self.addTracks(tracks)
            }
        }
    }

    func moveTrackInBucket(trackID: String, delta: Int) {
        let active = activeBucket
        guard let idx = active.tracks.firstIndex(where: { $0.id == trackID }) else { return }
        let target = idx + delta
        guard active.tracks.indices.contains(target) else { return }
        var list = active.tracks
        list.swapAt(idx, target)
        state.buckets = state.buckets.map { b in
            b.id == active.id ? { var c = b; c.tracks = list; return c }() : b
        }
        persist(nil)
    }

    // MARK: - Folders & Hierarchies

    func openFolder(_ folderID: String?) {
        currentFolderID = folderID
        state.activeFolderID = folderID
        persist(nil)
    }

    func createFolder(name: String, parentID: String?) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        let folder = MediaFolder(
            id: "f_\(Int(Date().timeIntervalSince1970 * 1000))_\(Int.random(in: 100...999))",
            name: clean,
            parentId: parentID,
            tracks: []
        )
        state.folders.append(folder)
        persist("Created folder \"\(clean)\"")
    }

    func renameFolder(id: String, newName: String) {
        let clean = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        state.folders = state.folders.map { f in
            f.id == id ? MediaFolder(id: f.id, name: clean, parentId: f.parentId, tracks: f.tracks) : f
        }
        persist("Renamed folder to \"\(clean)\"")
    }

    func deleteFolder(id: String) {
        var toDelete = Set<String>()
        var queue = [id]
        while !queue.isEmpty {
            let cur = queue.removeFirst()
            if toDelete.insert(cur).inserted {
                for child in state.folders where child.parentId == cur {
                    queue.append(child.id)
                }
            }
        }
        state.folders.removeAll { toDelete.contains($0.id) }
        if let cur = currentFolderID, toDelete.contains(cur) {
            currentFolderID = nil
            state.activeFolderID = nil
        }
        persist("Deleted folder")
    }

    func addTracks(_ tracks: [BucketTrack], toFolder folderID: String) {
        guard !tracks.isEmpty,
              let target = state.folders.first(where: { $0.id == folderID }) else { return }
        let existing = Set(target.tracks.map(\.url))
        let fresh = tracks.filter { !existing.contains($0.url) }
        guard !fresh.isEmpty else {
            showToast("Already in \"\(target.name)\"", type: .info)
            return
        }
        state.folders = state.folders.map { f in
            f.id == folderID ? MediaFolder(id: f.id, name: f.name, parentId: f.parentId, tracks: f.tracks + fresh) : f
        }
        persist("Added \(fresh.count) item(s) to \"\(target.name)\"")
    }

    func addBestItemToFolder(_ item: ArchiveItem, folderID: String, allFiles: Bool = false) {
        Task {
            var files = await repo.cachedItemFiles(item.identifier) ?? []
            if files.isEmpty {
                files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
            }
            let subs = ArchiveRepository.pickSubtitleURLs(files)
            let tracks: [BucketTrack]
            if allFiles {
                let playable = files.filter { ($0.category == .video || $0.category == .audio) && !$0.name.lowercased().hasSuffix(".gif") }
                tracks = playable.map { f in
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
            } else if let best = ArchiveRepository.pickBestPlayableFile(files) {
                tracks = [self.addBestToCollectionTrackBuilder(item, files: files, best: best)]
            } else {
                tracks = []
            }
            if tracks.isEmpty {
                self.showToast("No playable stream in \(item.title)", type: .warning)
            } else {
                self.addTracks(tracks, toFolder: folderID)
            }
        }
    }

    func addAllFilteredResultsToFolder(folderID: String) {
        let items = filteredResults
        guard !items.isEmpty else { return }
        showToast("Resolving \(items.count) items for folder…", type: .info)
        Task {
            var tracks: [BucketTrack] = []
            for item in items.prefix(50) {
                var files = await repo.cachedItemFiles(item.identifier) ?? []
                if files.isEmpty {
                    files = (try? await repo.fetchItemFiles(item.identifier)) ?? []
                }
                if let best = ArchiveRepository.pickBestPlayableFile(files) {
                    tracks.append(self.addBestToCollectionTrackBuilder(item, files: files, best: best))
                }
            }
            if tracks.isEmpty {
                self.showToast("No playable streams found in filtered results", type: .warning)
            } else {
                self.addTracks(tracks, toFolder: folderID)
            }
        }
    }

    func removeTrackFromFolder(folderID: String, trackID: String) {
        state.folders = state.folders.map { f in
            f.id == folderID
                ? MediaFolder(id: f.id, name: f.name, parentId: f.parentId, tracks: f.tracks.filter { $0.id != trackID })
                : f
        }
        persist(nil)
    }

    func moveTrackInFolder(folderID: String, trackID: String, delta: Int) {
        guard let folder = state.folders.first(where: { $0.id == folderID }),
              let idx = folder.tracks.firstIndex(where: { $0.id == trackID }) else { return }
        let target = idx + delta
        guard folder.tracks.indices.contains(target) else { return }
        var list = folder.tracks
        list.swapAt(idx, target)
        state.folders = state.folders.map { f in
            f.id == folderID ? MediaFolder(id: f.id, name: f.name, parentId: f.parentId, tracks: list) : f
        }
        persist(nil)
    }

    func exportFolderM3u8(_ folder: MediaFolder) {
        if let url = storage.exportTracksM3u8(slugBase: VaultStorage.slugify(folder.name), name: folder.name, tracks: folder.tracks) {
            showToast("Saved \(folder.name).m3u8 to Downloads", type: .success)
            NSWorkspace.shared.activateFileViewerSelecting([url])
        }
    }

    func resetFolderFilters() {
        folderQuery = ""
        folderTypeFilter = .all
        folderSourceFilter = .all
        folderAudioFilter = .all
    }

    // MARK: - TV-Compatible Backup Export & Import (.json)

    func exportBackupViaPanel() {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "vaultindex_backup.json"
        panel.allowedContentTypes = [.json]
        panel.title = "Export VaultIndex Full Backup (TV & Mac Compatible)"
        if panel.runModal() == .OK, let url = panel.url {
            if let out = storage.exportAndroidBackup(state, to: url) {
                let bCount = state.buckets.reduce(0) { $0 + $1.tracks.count }
                showToast("Exported \(bCount) bucket items & \(state.folders.count) folders to \(out.lastPathComponent)", type: .success)
            } else {
                showToast("Failed exporting backup JSON", type: .error)
            }
        }
    }

    func importBackupViaPanel() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.json]
        panel.allowsMultipleSelection = false
        panel.title = "Import VaultIndex Backup (vaultindex_backup.json)"
        if panel.runModal() == .OK, let url = panel.url {
            if let imported = storage.importBackup(from: url, currentSettings: state.settings) {
                state = imported
                viewMode = imported.settings.viewMode
                appTheme = imported.settings.theme
                ThemeKit.current = imported.settings.theme
                currentFolderID = nil
                let bCount = imported.buckets.reduce(0) { $0 + $1.tracks.count }
                let fTracks = imported.folders.reduce(0) { $0 + $1.tracks.count }
                showToast("Synced \(bCount) bucket items, \(imported.folders.count) folders (\(fTracks) songs), \(imported.favorites.count) favs", type: .success)
            } else {
                showToast("Invalid or unreadable vaultindex_backup.json", type: .error)
            }
        }
    }

    func importBackupFile(_ url: URL) {
        if let imported = storage.importBackup(from: url, currentSettings: state.settings) {
            state = imported
            viewMode = imported.settings.viewMode
            appTheme = imported.settings.theme
            ThemeKit.current = imported.settings.theme
            currentFolderID = nil
            let bCount = imported.buckets.reduce(0) { $0 + $1.tracks.count }
            let fTracks = imported.folders.reduce(0) { $0 + $1.tracks.count }
            showToast("Synced \(bCount) bucket items & \(fTracks) songs from \(url.lastPathComponent)", type: .success)
        } else {
            showToast("Could not import \(url.lastPathComponent)", type: .error)
        }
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
            showToast("Saved M3U8 to \(url.path)", type: .success)
        }
    }

    func importM3u(_ urlStr: String) {
        let clean = urlStr.trimmingCharacters(in: .whitespaces)
        guard !clean.isEmpty else { return }
        showToast("Importing playlist…", type: .info)
        Task {
            do {
                let tracks = try await repo.importM3uFromURL(clean)
                if tracks.isEmpty { self.showToast("No stream links found", type: .warning); return }
                self.state.settings.preferredM3u8URL = clean
                self.addTracks(tracks)
            } catch { self.showToast("Import failed: \(error.localizedDescription)", type: .error) }
        }
    }
}
