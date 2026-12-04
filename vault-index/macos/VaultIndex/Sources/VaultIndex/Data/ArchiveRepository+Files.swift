import Foundation
import Network

extension ArchiveRepository {

    // MARK: - Cache helpers (actor-isolated)

    func cachedSearch(_ key: String) -> SearchResponse? {
        if let hit = searchCacheStore[key], Date().timeIntervalSince(hit.at) < searchTTLValue {
            return hit.resp
        }
        return nil
    }
    func storeSearch(_ key: String, _ resp: SearchResponse) {
        searchCacheStore[key] = (resp, Date())
    }

    // MARK: - Item files (Metadata API)

    func fetchItemFiles(_ identifier: String) async throws -> [ArchiveFile] {
        if let cached = metadataCacheStore[identifier] { return cached }
        let url = URL(string: "https://archive.org/metadata/\(identifier)")!
        let (data, _) = try await getPublic(url)
        let json = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let server = (json?["server"] as? String) ?? "archive.org"
        let dir = (json?["dir"] as? String) ?? "/\(identifier)"
        let rawFiles = (json?["files"] as? [[String: Any]]) ?? []
        var files: [ArchiveFile] = []
        for f in rawFiles {
            guard let name = f["name"] as? String else { continue }
            let format = (f["format"] as? String) ?? ""
            let size = Int("\(f["size"] ?? "0")") ?? 0
            let source = (f["source"] as? String) ?? "derivative"
            let width = Int("\(f["width"] ?? "0")") ?? 0
            let height = Int("\(f["height"] ?? "0")") ?? 0
            let lengthStr = (f["length"] as? String) ?? ""
            let bitrateStr = (f["bitrate"] as? String) ?? ""
            let durationSec = Double(lengthStr).map { Int($0) } ?? -1
            let encodedName = name.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? name
            let downloadURL = "https://\(server)\(dir)/\(encodedName)"
            files.append(ArchiveFile(
                name: name,
                format: format,
                source: source,
                sizeBytes: size,
                width: width,
                height: height,
                durationSec: durationSec,
                durationLabel: lengthStr,
                bitrate: bitrateStr,
                category: Self.categorizePublic(format: format, name: name),
                downloadURL: downloadURL,
                title: (f["title"] as? String) ?? ""
            ))
        }
        metadataCacheStore[identifier] = files
        return files
    }

    func cachedItemFiles(_ identifier: String) -> [ArchiveFile]? { metadataCacheStore[identifier] }

    // MARK: - M3U8

    nonisolated static func buildM3u8Text(_ bucket: StreamBucket) -> String {
        var out = "#EXTM3U\n"
        for t in bucket.tracks {
            out += "#EXTINF:\(t.durationSec),\(t.title)\n\(t.url)\n"
        }
        return out
    }

    nonisolated static func parseM3u(_ text: String) -> [BucketTrack] {
        var tracks: [BucketTrack] = []
        var pendingTitle = ""
        var pendingDuration = -1
        for rawLine in text.split(separator: "\n", omittingEmptySubsequences: false) {
            let line = rawLine.trimmingCharacters(in: .whitespaces)
            if line.hasPrefix("#EXTINF:") {
                let info = line.dropFirst("#EXTINF:".count)
                if let comma = info.firstIndex(of: ",") {
                    pendingDuration = Int(info[..<comma].split(separator: " ").first.map(String.init) ?? "-1") ?? -1
                    pendingTitle = String(info[info.index(after: comma)...])
                }
            } else if !line.isEmpty && !line.hasPrefix("#") {
                tracks.append(BucketTrack(
                    id: "t_\(UUID().uuidString)",
                    title: pendingTitle.isEmpty ? line : pendingTitle,
                    url: line,
                    durationSec: pendingDuration
                ))
                pendingTitle = ""
                pendingDuration = -1
            }
        }
        return tracks
    }

    func importM3uFromURL(_ urlStr: String) async throws -> [BucketTrack] {
        guard let url = URL(string: urlStr) else { return [] }
        let (data, _) = try await getPublic(url)
        return Self.parseM3u(String(decoding: data, as: UTF8.self))
    }
}

// MARK: - YouTube-style Multi-Connection Stream Booster (Local Range Proxy)

final class FastStreamProxy: @unchecked Sendable {
    private let chunkSize: Int64 = 1_048_576 // 1 MB chunks
    private var listener: NWListener?
    private var cache: StreamChunkCache?
    private var activeConnections: [ObjectIdentifier: NWConnection] = [:]
    private let lock = NSLock()

    func start(for originalURL: URL) async -> (url: URL, boosted: Bool) {
        stop()
        guard let scheme = originalURL.scheme?.lowercased(), scheme == "http" || scheme == "https" else {
            return (originalURL, false)
        }

        guard let probe = await Self.probeRemote(originalURL),
              probe.supportsRanges,
              probe.totalSize > chunkSize else {
            return (originalURL, false)
        }

        let chunkCache = StreamChunkCache(
            remoteURL: probe.resolvedURL,
            totalSize: probe.totalSize,
            chunkSize: chunkSize
        )
        self.cache = chunkCache

        // Warm up initial 4 MB immediately so playback starts fast
        Task.detached(priority: .userInitiated) {
            await chunkCache.prefetch(fromChunk: 0, count: 4)
        }

        do {
            let params = NWParameters.tcp
            params.requiredLocalEndpoint = NWEndpoint.hostPort(host: .ipv4(.loopback), port: .any)
            let nwListener = try NWListener(using: params)
            self.listener = nwListener

            let port: UInt16 = try await withCheckedThrowingContinuation { cont in
                let resumeLock = NSLock()
                var resumed = false
                nwListener.stateUpdateHandler = { state in
                    resumeLock.lock()
                    defer { resumeLock.unlock() }
                    guard !resumed else { return }
                    switch state {
                    case .ready:
                        if let p = nwListener.port?.rawValue {
                            resumed = true
                            cont.resume(returning: p)
                        }
                    case .failed(let err):
                        resumed = true
                        cont.resume(throwing: err)
                    case .cancelled:
                        resumed = true
                        cont.resume(throwing: CancellationError())
                    default:
                        break
                    }
                }
                nwListener.newConnectionHandler = { [weak self] conn in
                    self?.handleConnection(conn, cache: chunkCache, totalSize: probe.totalSize, mimeType: probe.mimeType)
                }
                nwListener.start(queue: DispatchQueue(label: "vaultindex.streamproxy.accept"))
            }

            let ext = originalURL.pathExtension.isEmpty ? "mp4" : originalURL.pathExtension
            if let localURL = URL(string: "http://127.0.0.1:\(port)/stream.\(ext)") {
                return (localURL, true)
            }
        } catch {
            stop()
        }
        return (originalURL, false)
    }

    func stop() {
        listener?.cancel()
        listener = nil
        lock.lock()
        let conns = Array(activeConnections.values)
        activeConnections.removeAll()
        lock.unlock()
        for c in conns { c.cancel() }
        let oldCache = cache
        cache = nil
        if let oldCache {
            Task { await oldCache.cancelAll() }
        }
    }

    private func handleConnection(_ conn: NWConnection, cache: StreamChunkCache, totalSize: Int64, mimeType: String) {
        let key = ObjectIdentifier(conn)
        lock.lock()
        activeConnections[key] = conn
        lock.unlock()

        let queue = DispatchQueue(label: "vaultindex.streamproxy.conn.\(key.hashValue)")
        conn.stateUpdateHandler = { [weak self] state in
            if case .cancelled = state {
                self?.removeConnection(key)
            } else if case .failed = state {
                self?.removeConnection(key)
            }
        }
        conn.start(queue: queue)

        readHTTPRequest(on: conn) { [weak self] requestText in
            guard let self, let requestText else {
                conn.cancel()
                return
            }
            Task {
                await self.serve(requestText: requestText, on: conn, key: key, cache: cache, totalSize: totalSize, mimeType: mimeType)
            }
        }
    }

    private func removeConnection(_ key: ObjectIdentifier) {
        lock.lock()
        activeConnections.removeValue(forKey: key)
        lock.unlock()
    }

    private func readHTTPRequest(on conn: NWConnection, buffer: Data = Data(), completion: @escaping (String?) -> Void) {
        conn.receive(minimumIncompleteLength: 1, maximumLength: 16_384) { [weak self] data, _, isComplete, error in
            if error != nil {
                completion(nil)
                return
            }
            var acc = buffer
            if let data { acc.append(data) }
            if let range = acc.range(of: Data("\r\n\r\n".utf8)) {
                let headerData = acc[..<range.upperBound]
                completion(String(data: headerData, encoding: .utf8))
                return
            }
            if isComplete || acc.count > 65_536 {
                completion(nil)
                return
            }
            self?.readHTTPRequest(on: conn, buffer: acc, completion: completion)
        }
    }

    private func serve(requestText: String, on conn: NWConnection, key: ObjectIdentifier, cache: StreamChunkCache, totalSize: Int64, mimeType: String) async {
        let lines = requestText.components(separatedBy: "\r\n")
        let requestLine = lines.first ?? ""
        let isHEAD = requestLine.hasPrefix("HEAD ")

        var rangeHeader: String?
        for line in lines.dropFirst() {
            if line.lowercased().hasPrefix("range:") {
                rangeHeader = line.dropFirst(6).trimmingCharacters(in: .whitespaces)
                break
            }
        }

        let (start, end, isPartial) = Self.parseRange(rangeHeader, totalSize: totalSize)
        guard start <= end && start < totalSize else {
            let errResp = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */\(totalSize)\r\nConnection: close\r\n\r\n"
            _ = await send(Data(errResp.utf8), on: conn)
            conn.cancel()
            return
        }

        let length = end - start + 1
        var header = isPartial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n"
        header += "Content-Type: \(mimeType)\r\n"
        header += "Accept-Ranges: bytes\r\n"
        header += "Content-Length: \(length)\r\n"
        if isPartial {
            header += "Content-Range: bytes \(start)-\(end)/\(totalSize)\r\n"
        }
        header += "Connection: close\r\n\r\n"

        guard await send(Data(header.utf8), on: conn) else {
            conn.cancel()
            return
        }

        if isHEAD {
            conn.send(content: nil, contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { _ in
                conn.cancel()
            })
            return
        }

        var cursor = start
        while cursor <= end {
            if Task.isCancelled { break }
            let chunkIdx = Int(cursor / chunkSize)
            let chunkOffset = Int(cursor % chunkSize)

            // Prefetch 16 MB ahead across 6 parallel connections
            Task.detached(priority: .utility) {
                await cache.prefetch(fromChunk: chunkIdx + 1, count: 16)
            }

            do {
                let chunkData = try await cache.fetchChunk(index: chunkIdx)
                let remainingInFile = Int(end - cursor + 1)
                let available = chunkData.count - chunkOffset
                if available <= 0 { break }
                let sliceLen = min(available, remainingInFile)
                let slice = chunkData[chunkOffset..<(chunkOffset + sliceLen)]

                guard await send(Data(slice), on: conn) else { break }
                cursor += Int64(sliceLen)
                await cache.evictBefore(chunkIndex: chunkIdx - 8)
            } catch {
                break
            }
        }

        conn.send(content: nil, contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { [weak self] _ in
            conn.cancel()
            self?.removeConnection(key)
        })
    }

    private func send(_ data: Data, on conn: NWConnection) async -> Bool {
        await withCheckedContinuation { cont in
            conn.send(content: data, completion: .contentProcessed { error in
                cont.resume(returning: error == nil)
            })
        }
    }

    private static func parseRange(_ header: String?, totalSize: Int64) -> (Int64, Int64, Bool) {
        guard let header, header.lowercased().hasPrefix("bytes=") else {
            return (0, max(0, totalSize - 1), false)
        }
        let spec = String(header.dropFirst(6)).split(separator: ",").first.map(String.init) ?? ""
        let parts = spec.split(separator: "-", omittingEmptySubsequences: false).map(String.init)
        guard parts.count == 2 else { return (0, max(0, totalSize - 1), false) }

        if parts[0].isEmpty, let suffix = Int64(parts[1]), suffix > 0 {
            let start = max(0, totalSize - suffix)
            return (start, totalSize - 1, true)
        }
        let start = Int64(parts[0]) ?? 0
        let end = parts[1].isEmpty ? (totalSize - 1) : min(totalSize - 1, Int64(parts[1]) ?? (totalSize - 1))
        return (start, end, true)
    }

    struct ProbeResult {
        let resolvedURL: URL
        let totalSize: Int64
        let supportsRanges: Bool
        let mimeType: String
    }

    static func probeRemote(_ url: URL) async -> ProbeResult? {
        var req = URLRequest(url: url)
        req.setValue("VaultIndexMac/1.0 (Archive.org media browser)", forHTTPHeaderField: "User-Agent")
        req.setValue("bytes=0-0", forHTTPHeaderField: "Range")
        req.timeoutInterval = 15

        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 15
        let session = URLSession(configuration: cfg)
        defer { session.finishTasksAndInvalidate() }

        guard let (_, resp) = try? await session.data(for: req),
              let http = resp as? HTTPURLResponse else { return nil }

        let resolved = http.url ?? url
        let mime = http.value(forHTTPHeaderField: "Content-Type") ?? "application/octet-stream"

        if http.statusCode == 206,
           let contentRange = http.value(forHTTPHeaderField: "Content-Range"),
           let slash = contentRange.lastIndex(of: "/"),
           let total = Int64(contentRange[contentRange.index(after: slash)...]) {
            return ProbeResult(resolvedURL: resolved, totalSize: total, supportsRanges: true, mimeType: mime)
        }

        if let lenStr = http.value(forHTTPHeaderField: "Content-Length"),
           let total = Int64(lenStr),
           http.value(forHTTPHeaderField: "Accept-Ranges")?.lowercased().contains("bytes") == true {
            return ProbeResult(resolvedURL: resolved, totalSize: total, supportsRanges: true, mimeType: mime)
        }

        return nil
    }
}

private actor StreamChunkCache {
    let remoteURL: URL
    let totalSize: Int64
    let chunkSize: Int64
    private let maxConcurrency = 6
    private let session: URLSession

    private var cached: [Int: Data] = [:]
    private var inFlight: [Int: Task<Data, Error>] = [:]
    private var cancelled = false

    init(remoteURL: URL, totalSize: Int64, chunkSize: Int64) {
        self.remoteURL = remoteURL
        self.totalSize = totalSize
        self.chunkSize = chunkSize
        let cfg = URLSessionConfiguration.ephemeral
        cfg.httpMaximumConnectionsPerHost = 12
        cfg.timeoutIntervalForRequest = 30
        cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
        self.session = URLSession(configuration: cfg)
    }

    func fetchChunk(index: Int) async throws -> Data {
        if cancelled { throw CancellationError() }
        if let hit = cached[index] { return hit }
        if let task = inFlight[index] { return try await task.value }

        let task = startChunkTask(index: index)
        inFlight[index] = task
        do {
            let data = try await task.value
            inFlight.removeValue(forKey: index)
            if !cancelled { cached[index] = data }
            return data
        } catch {
            inFlight.removeValue(forKey: index)
            throw error
        }
    }

    func prefetch(fromChunk: Int, count: Int) {
        guard !cancelled else { return }
        let maxChunk = Int((totalSize - 1) / chunkSize)
        guard fromChunk <= maxChunk else { return }
        let endChunk = min(maxChunk, fromChunk + count - 1)

        for idx in fromChunk...endChunk {
            if cached[idx] != nil || inFlight[idx] != nil { continue }
            if inFlight.count >= maxConcurrency { break }
            let task = startChunkTask(index: idx)
            inFlight[idx] = task
            Task { [weak self] in
                guard let self else { return }
                if let data = try? await task.value {
                    await self.storePrefetched(index: idx, data: data)
                } else {
                    await self.clearInFlight(index: idx)
                }
            }
        }
    }

    private func storePrefetched(index: Int, data: Data) {
        inFlight.removeValue(forKey: index)
        if !cancelled { cached[index] = data }
    }

    private func clearInFlight(index: Int) {
        inFlight.removeValue(forKey: index)
    }

    func evictBefore(chunkIndex: Int) {
        guard chunkIndex > 0 else { return }
        for k in cached.keys where k < chunkIndex {
            cached.removeValue(forKey: k)
        }
        if cached.count > 64 {
            for k in cached.keys.sorted().prefix(cached.count - 48) {
                cached.removeValue(forKey: k)
            }
        }
    }

    func cancelAll() {
        cancelled = true
        for t in inFlight.values { t.cancel() }
        inFlight.removeAll()
        cached.removeAll()
        session.invalidateAndCancel()
    }

    private func startChunkTask(index: Int) -> Task<Data, Error> {
        let start = Int64(index) * chunkSize
        let end = min(totalSize - 1, start + chunkSize - 1)
        let url = remoteURL
        let sess = session

        return Task.detached(priority: .userInitiated) {
            var lastError: Error = URLError(.unknown)
            for attempt in 0..<3 {
                if Task.isCancelled { throw CancellationError() }
                var req = URLRequest(url: url)
                req.setValue("VaultIndexMac/1.0 (Archive.org media browser)", forHTTPHeaderField: "User-Agent")
                req.setValue("bytes=\(start)-\(end)", forHTTPHeaderField: "Range")
                do {
                    let (data, resp) = try await sess.data(for: req)
                    if let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode), !data.isEmpty {
                        return data
                    }
                    lastError = URLError(.badServerResponse)
                } catch {
                    lastError = error
                }
                try? await Task.sleep(nanoseconds: UInt64(200_000_000 * (attempt + 1)))
            }
            throw lastError
        }
    }
}

// MARK: - Multi-Threaded HTTP Range File Downloader

private actor ChunkFileWriter {
    private let handle: FileHandle
    private var totalWritten: Int64 = 0

    init(fileURL: URL, preallocateBytes: Int64) throws {
        FileManager.default.createFile(atPath: fileURL.path, contents: nil)
        self.handle = try FileHandle(forWritingTo: fileURL)
        if preallocateBytes > 0 {
            try self.handle.truncate(atOffset: UInt64(preallocateBytes))
        }
    }

    func write(_ data: Data, at offset: Int64) throws -> Int64 {
        try handle.seek(toOffset: UInt64(offset))
        try handle.write(contentsOf: data)
        totalWritten += Int64(data.count)
        return totalWritten
    }

    func close() {
        try? handle.close()
    }
}

enum MultiThreadDownloader {
    static func uniqueDownloadsURL(for fileName: String) -> URL {
        let downloads = FileManager.default.urls(for: .downloadsDirectory, in: .userDomainMask).first!
        let cleanName = fileName.components(separatedBy: "/").last?
            .replacingOccurrences(of: ":", with: "_") ?? "download"
        let baseURL = downloads.appendingPathComponent(cleanName)
        if !FileManager.default.fileExists(atPath: baseURL.path) {
            return baseURL
        }
        let stem = baseURL.deletingPathExtension().lastPathComponent
        let ext = baseURL.pathExtension
        var idx = 1
        while true {
            let candidateName = ext.isEmpty ? "\(stem) (\(idx))" : "\(stem) (\(idx)).\(ext)"
            let candidate = downloads.appendingPathComponent(candidateName)
            if !FileManager.default.fileExists(atPath: candidate.path) {
                return candidate
            }
            idx += 1
        }
    }

    static func download(
        url: URL,
        suggestedFileName: String,
        threads: Int = 8,
        onProgress: @Sendable @escaping (_ downloaded: Int64, _ total: Int64, _ speedBytesPerSec: Double, _ actualThreads: Int) -> Void
    ) async throws -> URL {
        let probe = await FastStreamProxy.probeRemote(url)
        let finalURL = probe?.resolvedURL ?? url
        let totalBytes = probe?.totalSize ?? 0
        let supportsRanges = probe?.supportsRanges ?? false

        let destURL = uniqueDownloadsURL(for: suggestedFileName)
        let partURL = destURL.appendingPathExtension("vaultpart")
        try? FileManager.default.removeItem(at: partURL)

        let startTime = Date()

        if supportsRanges && totalBytes >= 2 * 1024 * 1024 {
            let chunkBytes: Int64 = 4 * 1024 * 1024 // 4 MB work units
            var ranges: [(Int64, Int64)] = []
            var offset: Int64 = 0
            while offset < totalBytes {
                let end = min(totalBytes - 1, offset + chunkBytes - 1)
                ranges.append((offset, end))
                offset = end + 1
            }

            let writer = try ChunkFileWriter(fileURL: partURL, preallocateBytes: totalBytes)
            let cfg = URLSessionConfiguration.ephemeral
            cfg.httpMaximumConnectionsPerHost = max(threads + 2, 10)
            cfg.timeoutIntervalForRequest = 45
            let session = URLSession(configuration: cfg)
            defer { session.finishTasksAndInvalidate() }

            do {
                let workerCount = min(threads, ranges.count)
                onProgress(0, totalBytes, 0, workerCount)

                try await withThrowingTaskGroup(of: Void.self) { group in
                    var nextIdx = 0

                    func enqueueNext() {
                        guard nextIdx < ranges.count else { return }
                        let (s, e) = ranges[nextIdx]
                        nextIdx += 1
                        group.addTask {
                            let data = try await fetchRange(session: session, url: finalURL, start: s, end: e)
                            let written = try await writer.write(data, at: s)
                            let elapsed = max(0.2, Date().timeIntervalSince(startTime))
                            let speed = Double(written) / elapsed
                            onProgress(written, totalBytes, speed, workerCount)
                        }
                    }

                    for _ in 0..<workerCount {
                        enqueueNext()
                    }
                    while try await group.next() != nil {
                        enqueueNext()
                    }
                }

                await writer.close()
                try FileManager.default.moveItem(at: partURL, to: destURL)
                onProgress(totalBytes, totalBytes, Double(totalBytes) / max(0.1, Date().timeIntervalSince(startTime)), workerCount)
                return destURL
            } catch {
                await writer.close()
                try? FileManager.default.removeItem(at: partURL)
                throw error
            }
        } else {
            // Single-stream fallback for small files or servers without Range support
            var req = URLRequest(url: finalURL)
            req.setValue("VaultIndexMac/1.0 (Archive.org media browser)", forHTTPHeaderField: "User-Agent")
            let (bytesStream, resp) = try await URLSession.shared.bytes(for: req)
            let expected = max(totalBytes, resp.expectedContentLength)
            FileManager.default.createFile(atPath: partURL.path, contents: nil)
            let handle = try FileHandle(forWritingTo: partURL)
            defer { try? handle.close() }

            var buffer = Data()
            buffer.reserveCapacity(256 * 1024)
            var downloaded: Int64 = 0
            var lastTick = Date()

            do {
                for try await byte in bytesStream {
                    if Task.isCancelled { throw CancellationError() }
                    buffer.append(byte)
                    if buffer.count >= 131_072 {
                        try handle.write(contentsOf: buffer)
                        downloaded += Int64(buffer.count)
                        buffer.removeAll(keepingCapacity: true)
                        if Date().timeIntervalSince(lastTick) >= 0.25 {
                            lastTick = Date()
                            let speed = Double(downloaded) / max(0.2, Date().timeIntervalSince(startTime))
                            onProgress(downloaded, expected, speed, 1)
                        }
                    }
                }
                if !buffer.isEmpty {
                    try handle.write(contentsOf: buffer)
                    downloaded += Int64(buffer.count)
                }
                try handle.close()
                try FileManager.default.moveItem(at: partURL, to: destURL)
                onProgress(downloaded, max(downloaded, expected), Double(downloaded) / max(0.1, Date().timeIntervalSince(startTime)), 1)
                return destURL
            } catch {
                try? handle.close()
                try? FileManager.default.removeItem(at: partURL)
                throw error
            }
        }
    }

    private static func fetchRange(session: URLSession, url: URL, start: Int64, end: Int64) async throws -> Data {
        var lastError: Error = URLError(.unknown)
        for attempt in 0..<3 {
            if Task.isCancelled { throw CancellationError() }
            var req = URLRequest(url: url)
            req.setValue("VaultIndexMac/1.0 (Archive.org media browser)", forHTTPHeaderField: "User-Agent")
            req.setValue("bytes=\(start)-\(end)", forHTTPHeaderField: "Range")
            do {
                let (data, resp) = try await session.data(for: req)
                if let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode), !data.isEmpty {
                    return data
                }
                lastError = URLError(.badServerResponse)
            } catch {
                lastError = error
            }
            try? await Task.sleep(nanoseconds: UInt64(250_000_000 * (attempt + 1)))
        }
        throw lastError
    }
}
