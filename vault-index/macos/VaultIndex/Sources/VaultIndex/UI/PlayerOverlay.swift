import SwiftUI
import AVKit
import CoreMedia
import VLCKitSPM

struct TrackOption: Identifiable, Hashable {
    let id: Int32
    let name: String
}

enum VLCDeinterlaceMode: Int, CaseIterable, Identifiable {
    case off = 0, auto = -1, on = 1
    var id: Int { rawValue }
    var label: String {
        switch self {
        case .off: return "Off"
        case .auto: return "Auto"
        case .on: return "On (Yadif)"
        }
    }
    var vlcValue: VLCDeinterlace {
        switch self {
        case .off: return .off
        case .auto: return .auto
        case .on: return .on
        }
    }
}

enum VLCAudioChannelMode: Int32, CaseIterable, Identifiable {
    case original = 0, stereo = 1, reverseStereo = 2, left = 3, right = 4, dolby = 5
    var id: Int32 { rawValue }
    var label: String {
        switch self {
        case .original: return "Original"
        case .stereo: return "Stereo"
        case .reverseStereo: return "Reverse Stereo"
        case .left: return "Left"
        case .right: return "Right"
        case .dolby: return "Dolby Surround"
        }
    }
}

@MainActor
final class VLCPlayerController: NSObject, ObservableObject {
    let videoView: VLCVideoView
    let player: VLCMediaPlayer

    @Published var isPlaying = false
    @Published var isBuffering = true
    @Published var position: Double = 0
    @Published var currentTimeText = "00:00"
    @Published var durationText = "--:--"
    @Published var volume: Double = 100
    @Published var isMuted = false
    @Published var playbackRate: Float = 1.0
    @Published var audioTracks: [TrackOption] = []
    @Published var currentAudioTrackID: Int32 = -1
    @Published var subtitleTracks: [TrackOption] = []
    @Published var currentSubtitleTrackID: Int32 = -1
    @Published var discTitles: [TrackOption] = []
    @Published var currentTitleIndex: Int32 = -1
    @Published var discChapters: [TrackOption] = []
    @Published var currentChapterIndex: Int32 = -1
    @Published var isDiscStream: Bool = false
    @Published var errorMessage: String?
    @Published var detectedTracksSummary: [String] = []
    @Published var videoCodecBadge: String = ""
    @Published var audioCodecBadge: String = ""

    @Published var hardwareDecoding: Bool = true
    @Published var deinterlaceMode: VLCDeinterlaceMode = .off
    @Published var fillScreen: Bool = false
    @Published var audioChannelMode: VLCAudioChannelMode = .original

    var isScrubbing = false
    private var currentURL: URL?
    private var pendingSeekPosition: Float?

    override init() {
        let view = VLCVideoView()
        view.backColor = .black
        view.fillScreen = false
        self.videoView = view
        self.player = VLCMediaPlayer(videoView: view)
        super.init()
        self.player.delegate = self
    }

    func load(url: URL, forceReload: Bool = false) {
        if !forceReload && currentURL == url && (player.isPlaying || player.state == .opening || player.state == .buffering) {
            return
        }
        currentURL = url
        errorMessage = nil
        isBuffering = true
        isPlaying = false
        if !forceReload {
            position = 0
            currentTimeText = "00:00"
            durationText = "--:--"
        }
        audioTracks = []
        subtitleTracks = []
        discTitles = []
        discChapters = []
        currentTitleIndex = -1
        currentChapterIndex = -1
        isDiscStream = ArchiveRepository.detectDiscKind(name: url.lastPathComponent, format: "") != nil
        detectedTracksSummary = []
        videoCodecBadge = ""
        audioCodecBadge = ""

        player.stop()
        let media = VLCMedia(url: url)
        media.addOption(":network-caching=3500")
        media.addOption(":file-caching=2000")
        media.addOption(":http-reconnect")
        media.addOption(":clock-jitter=0")
        media.addOption(hardwareDecoding ? ":avcodec-hw=any" : ":avcodec-hw=none")
        player.media = media
        player.rate = playbackRate
        player.setDeinterlace(deinterlaceMode.vlcValue, withFilter: "yadif")
        player.audioChannel = audioChannelMode.rawValue
        player.play()
    }

    func toggleHardwareDecoding() {
        let resumePos = Float(position)
        hardwareDecoding.toggle()
        if resumePos > 0.01 { pendingSeekPosition = resumePos }
        if let url = currentURL {
            load(url: url, forceReload: true)
        }
    }

    func setDeinterlace(_ mode: VLCDeinterlaceMode) {
        deinterlaceMode = mode
        player.setDeinterlace(mode.vlcValue, withFilter: "yadif")
    }

    func setFillScreen(_ fill: Bool) {
        fillScreen = fill
        videoView.fillScreen = fill
    }

    func setAudioChannel(_ mode: VLCAudioChannelMode) {
        audioChannelMode = mode
        player.audioChannel = mode.rawValue
    }

    func togglePlayPause() {
        if player.isPlaying {
            player.pause()
            isPlaying = false
        } else {
            player.play()
            isPlaying = true
        }
    }

    func jumpBackward(_ seconds: Int32 = 10) {
        player.jumpBackward(seconds)
    }

    func jumpForward(_ seconds: Int32 = 10) {
        player.jumpForward(seconds)
    }

    func seek(to pos: Double) {
        let clamped = max(0, min(1, pos))
        position = clamped
        player.position = Float(clamped)
    }

    func setRate(_ rate: Float) {
        playbackRate = rate
        player.rate = rate
    }

    func setVolume(_ val: Double) {
        volume = max(0, min(100, val))
        player.audio?.volume = Int32(volume)
        if volume > 0 && isMuted {
            isMuted = false
            player.audio?.isMuted = false
        }
    }

    func toggleMute() {
        isMuted.toggle()
        player.audio?.isMuted = isMuted
    }

    func selectAudioTrack(_ id: Int32) {
        player.currentAudioTrackIndex = id
        currentAudioTrackID = id
    }

    func selectSubtitleTrack(_ id: Int32) {
        player.currentVideoSubTitleIndex = id
        currentSubtitleTrackID = id
    }

    func selectTitle(_ idx: Int32) {
        player.currentTitleIndex = idx
        currentTitleIndex = idx
        refreshDiscMetadata()
    }

    func selectChapter(_ idx: Int32) {
        player.currentChapterIndex = idx
        currentChapterIndex = idx
    }

    func previousChapter() {
        player.previousChapter()
        currentChapterIndex = player.currentChapterIndex
    }

    func nextChapter() {
        player.nextChapter()
        currentChapterIndex = player.currentChapterIndex
    }

    func discNavigate(_ action: VLCMediaPlaybackNavigationAction) {
        player.perform(action)
    }

    func stop() {
        player.delegate = nil
        player.stop()
        currentURL = nil
        pendingSeekPosition = nil
    }

    private func refreshTracksAndInfo() {
        if let names = player.audioTrackNames as? [String],
           let indexes = player.audioTrackIndexes as? [NSNumber] {
            audioTracks = zip(indexes, names).compactMap { idx, name in
                let id = idx.int32Value
                return id < 0 ? nil : TrackOption(id: id, name: name)
            }
            currentAudioTrackID = player.currentAudioTrackIndex
        }

        if let names = player.videoSubTitlesNames as? [String],
           let indexes = player.videoSubTitlesIndexes as? [NSNumber] {
            subtitleTracks = zip(indexes, names).compactMap { idx, name in
                let id = idx.int32Value
                return id < 0 ? nil : TrackOption(id: id, name: name)
            }
            currentSubtitleTrackID = player.currentVideoSubTitleIndex
        }

        if let rawTracks = player.media?.tracksInformation as? [[String: Any]] {
            var summary: [String] = []
            var vBadge = ""
            var aBadge = ""
            for t in rawTracks {
                let type = (t[VLCMediaTracksInformationType] as? String) ?? "track"
                var parts = [type.capitalized]
                var codecName = ""
                if let codecNum = t[VLCMediaTracksInformationCodec] as? NSNumber {
                    codecName = fourCC(codecNum.uint32Value)
                    parts.append(codecName)
                }
                if let w = t[VLCMediaTracksInformationVideoWidth] as? NSNumber,
                   let h = t[VLCMediaTracksInformationVideoHeight] as? NSNumber,
                   w.intValue > 0 && h.intValue > 0 {
                    parts.append("\(w.intValue)×\(h.intValue)")
                }
                if let fps = t[VLCMediaTracksInformationFrameRate] as? NSNumber,
                   let den = t[VLCMediaTracksInformationFrameRateDenominator] as? NSNumber,
                   den.doubleValue > 0, fps.doubleValue > 0 {
                    let val = fps.doubleValue / den.doubleValue
                    parts.append(String(format: "%.2f fps", val))
                }
                if let ch = t[VLCMediaTracksInformationAudioChannelsNumber] as? NSNumber, ch.intValue > 0 {
                    parts.append("\(ch.intValue) ch")
                    if aBadge.isEmpty && type == VLCMediaTracksInformationTypeAudio {
                        aBadge = codecName.isEmpty ? "\(ch.intValue)ch" : "\(codecName) \(ch.intValue)ch"
                    }
                }
                if let rate = t[VLCMediaTracksInformationAudioRate] as? NSNumber, rate.intValue > 0 {
                    parts.append("\(rate.intValue) Hz")
                }
                if let lang = t[VLCMediaTracksInformationLanguage] as? String, !lang.isEmpty {
                    parts.append(lang.uppercased())
                }
                if vBadge.isEmpty && type == VLCMediaTracksInformationTypeVideo && !codecName.isEmpty {
                    vBadge = codecName
                } else if aBadge.isEmpty && type == VLCMediaTracksInformationTypeAudio && !codecName.isEmpty {
                    aBadge = codecName
                }
                summary.append(parts.joined(separator: " · "))
            }
            if !summary.isEmpty { detectedTracksSummary = summary }
            if !vBadge.isEmpty { videoCodecBadge = vBadge }
            if !aBadge.isEmpty { audioCodecBadge = aBadge }
        }
        refreshDiscMetadata()
    }

    private func refreshDiscMetadata() {
        let titleCount = player.numberOfTitles
        if titleCount > 0, let rawTitles = player.titleDescriptions as? [[String: Any]] {
            discTitles = rawTitles.enumerated().map { idx, info in
                let rawName = (info[VLCTitleDescriptionName] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                let isMenu = (info[VLCTitleDescriptionIsMenu] as? NSNumber)?.boolValue ?? false
                let label = rawName.isEmpty ? (isMenu ? "Menu \(idx + 1)" : "Title \(idx + 1)") : (isMenu ? "\(rawName) (Menu)" : rawName)
                return TrackOption(id: Int32(idx), name: label)
            }
            currentTitleIndex = player.currentTitleIndex
        } else {
            discTitles = []
            currentTitleIndex = -1
        }

        let activeTitle = player.currentTitleIndex
        if activeTitle >= 0, let rawChapters = player.chapterDescriptions(ofTitle: activeTitle) as? [[String: Any]] {
            discChapters = rawChapters.enumerated().map { idx, info in
                let rawName = (info[VLCChapterDescriptionName] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                let label = rawName.isEmpty ? "Chapter \(idx + 1)" : rawName
                return TrackOption(id: Int32(idx), name: label)
            }
            currentChapterIndex = player.currentChapterIndex
        } else {
            discChapters = []
            currentChapterIndex = -1
        }
        if !discTitles.isEmpty || !discChapters.isEmpty {
            isDiscStream = true
        }
    }

    private func fourCC(_ code: UInt32) -> String {
        let bytes: [UInt8] = [
            UInt8(code & 0xff),
            UInt8((code >> 8) & 0xff),
            UInt8((code >> 16) & 0xff),
            UInt8((code >> 24) & 0xff),
        ]
        let raw = String(bytes: bytes, encoding: .ascii)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        switch raw.lowercased() {
        case "hevc", "hvc1", "hev1": return "HEVC"
        case "h264", "avc1": return "H.264"
        case "mp4a", "aac ": return "AAC"
        case "eac3": return "DD+ (EAC3)"
        case "ac3 ", "a52 ": return "AC3"
        default: return raw.isEmpty ? String(format: "0x%08X", code) : raw.uppercased()
        }
    }
}

extension VLCPlayerController: VLCMediaPlayerDelegate {
    nonisolated func mediaPlayerStateChanged(_ aNotification: Notification) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            let state = self.player.state
            self.isPlaying = self.player.isPlaying
            self.isBuffering = (state == .opening || state == .buffering)
            if state == .error {
                self.errorMessage = "VLC could not open or decode this stream."
            } else if state == .playing || state == .paused {
                self.errorMessage = nil
                if let seekPos = self.pendingSeekPosition, self.player.isSeekable {
                    self.pendingSeekPosition = nil
                    self.player.position = seekPos
                }
                self.refreshTracksAndInfo()
            }
            if let len = self.player.media?.length.stringValue, !len.isEmpty, len != "--:--" {
                self.durationText = len
            }
        }
    }

    nonisolated func mediaPlayerTimeChanged(_ aNotification: Notification) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            self.isBuffering = false
            self.isPlaying = self.player.isPlaying
            if !self.isScrubbing {
                self.position = Double(self.player.position)
            }
            self.currentTimeText = self.player.time.stringValue
            if let len = self.player.media?.length.stringValue, !len.isEmpty {
                self.durationText = len
            }
            if self.audioTracks.isEmpty || self.videoCodecBadge.isEmpty {
                self.refreshTracksAndInfo()
            }
        }
    }

    nonisolated func mediaPlayerTitleChanged(_ aNotification: Notification) {
        Task { @MainActor [weak self] in
            self?.refreshDiscMetadata()
        }
    }

    nonisolated func mediaPlayerChapterChanged(_ aNotification: Notification) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            self.currentChapterIndex = self.player.currentChapterIndex
        }
    }
}

struct VLCVideoRepresentable: NSViewRepresentable {
    let videoView: VLCVideoView

    func makeNSView(context: Context) -> VLCVideoView {
        videoView
    }

    func updateNSView(_ nsView: VLCVideoView, context: Context) {}
}

/// Transparent AppKit header drag & double-click-to-zoom layer for the player top bar.
struct WindowHeaderDragView: NSViewRepresentable {
    func makeNSView(context: Context) -> DragHeaderNSView {
        DragHeaderNSView()
    }
    func updateNSView(_ nsView: DragHeaderNSView, context: Context) {}

    final class DragHeaderNSView: NSView {
        override var mouseDownCanMoveWindow: Bool { true }
        override func mouseDown(with event: NSEvent) {
            if event.clickCount == 2 {
                window?.performZoom(nil)
            } else {
                super.mouseDown(with: event)
            }
        }
    }
}

struct PlayerOverlay: View {
    @EnvironmentObject var vm: VaultViewModel

    @StateObject private var vlc = VLCPlayerController()

    @State private var avAudioGroup: AVMediaSelectionGroup?
    @State private var avSelectedAudioName: String = "Default"
    @State private var avSubtitleGroup: AVMediaSelectionGroup?
    @State private var avSelectedSubtitleName: String = "Off"
    @State private var avPlaybackRate: Float = 1.0
    @State private var avFailedError: String?
    @State private var statusObserver: NSKeyValueObservation?
    @State private var avDetectedTracks: [String] = []
    @State private var avVideoCodecBadge: String = ""
    @State private var avAudioCodecBadge: String = ""
    @State private var avFillScreen: Bool = false

    @State private var copiedLink = false
    @State private var showPlayerInfo = false

    private let rates: [Float] = [0.5, 0.75, 1.0, 1.25, 1.5, 2.0]

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            VStack(spacing: 0) {
                headerBar

                ZStack {
                    if vm.nowPlayingPlayableURL == nil {
                        VStack(spacing: 10) {
                            ProgressView().controlSize(.large).tint(.white)
                            Text("Connecting multi-connection stream booster…")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundStyle(Color.white.opacity(0.8))
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    } else if vm.nowPlayingUseVLC {
                        vlcSurface
                    } else {
                        avkitSurface
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .padding(.horizontal, 14)
            .padding(.bottom, 14)
            .padding(.top, 8)
        }
        .environment(\.colorScheme, .dark)
        .contextMenu { playerContextMenu }
        .sheet(isPresented: $showPlayerInfo) {
            if let info = enrichedMediaInfo {
                MediaInfoSheet(
                    info: info,
                    detectedTracks: vm.nowPlayingUseVLC ? vlc.detectedTracksSummary : avDetectedTracks
                ) {
                    showPlayerInfo = false
                }
                .environmentObject(vm)
            }
        }
        .task(id: PlaybackKey(url: vm.nowPlayingPlayableURL, useVLC: vm.nowPlayingUseVLC)) {
            await configureActiveEngine()
        }
        .onDisappear {
            statusObserver?.invalidate()
            statusObserver = nil
            vlc.stop()
        }
    }

    // MARK: - VLC & AVKit Surfaces

    @ViewBuilder
    private var vlcSurface: some View {
        VStack(spacing: 0) {
            ZStack {
                VLCVideoRepresentable(videoView: vlc.videoView)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color.black)

                if vlc.isBuffering && vlc.errorMessage == nil {
                    VStack(spacing: 10) {
                        ProgressView().controlSize(.large).tint(.white)
                        Text(vm.nowPlayingBoosted ? "Buffering stream (6× boosted)…" : "Buffering stream with VLC…")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.white.opacity(0.9))
                    }
                    .padding(18)
                    .background(Color(hex: 0x0F0F12, opacity: 0.86), in: RoundedRectangle(cornerRadius: D3Radius.panel, style: .continuous))
                    .overlay(D3ShimmerSweep().clipShape(RoundedRectangle(cornerRadius: D3Radius.panel, style: .continuous)))
                    .overlay(RoundedRectangle(cornerRadius: D3Radius.panel, style: .continuous).strokeBorder(Color.white.opacity(0.12), lineWidth: 1))
                }

                if let err = vlc.errorMessage {
                    unsupportedFormatOverlay(
                        heading: "VLC could not play this stream",
                        errorText: err,
                        showSwitchToVLC: false
                    )
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

            vlcControlBar
        }
    }

    private var vlcControlBar: some View {
        VStack(spacing: 10) {
            D3JellyScrubber(
                value: Binding(
                    get: { vlc.position },
                    set: { vlc.position = $0 }
                ),
                onEditingChanged: { editing in
                    vlc.isScrubbing = editing
                    if !editing {
                        vlc.seek(to: vlc.position)
                    }
                }
            )

            HStack(spacing: 14) {
                Button { vlc.jumpBackward(10) } label: {
                    Image(systemName: "gobackward.10").font(.system(size: 15, weight: .semibold))
                }
                .buttonStyle(.plain)
                .help("Back 10s")

                Button { vlc.togglePlayPause() } label: {
                    Image(systemName: vlc.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                        .font(.system(size: 26))
                        .foregroundStyle(Theme.accentGlow)
                }
                .buttonStyle(.plain)
                .keyboardShortcut(.space, modifiers: [])

                Button { vlc.jumpForward(10) } label: {
                    Image(systemName: "goforward.10").font(.system(size: 15, weight: .semibold))
                }
                .buttonStyle(.plain)
                .help("Forward 10s")

                Text("\(vlc.currentTimeText) / \(vlc.durationText)")
                    .font(.system(size: 12, weight: .medium).monospacedDigit())
                    .foregroundStyle(Color.white.opacity(0.82))

                Spacer()

                HStack(spacing: 8) {
                    Button { vlc.toggleMute() } label: {
                        Image(systemName: vlc.isMuted || vlc.volume == 0 ? "speaker.slash.fill" : "speaker.wave.2.fill")
                            .font(.system(size: 13))
                    }
                    .buttonStyle(.plain)

                    Slider(
                        value: Binding(
                            get: { vlc.isMuted ? 0 : vlc.volume },
                            set: { vlc.setVolume($0) }
                        ),
                        in: 0...100
                    )
                    .frame(width: 90)
                    .tint(Theme.accent)
                }
            }
            .foregroundStyle(Color.white)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .padding(.top, 8)
    }

    @ViewBuilder
    private var avkitSurface: some View {
        ZStack {
            if let player = vm.nowPlayingPlayer {
                AVKitPlayerView(player: player, fillScreen: avFillScreen)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            } else {
                ProgressView()
                    .tint(.white)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }

            if let avFailedError {
                unsupportedFormatOverlay(
                    heading: "Built-in AVKit cannot play this format",
                    errorText: avFailedError,
                    showSwitchToVLC: true
                )
            }
        }
    }

    // MARK: - Header Bar (Traffic Lights + Double-Click Maximize + Controls)

    private var headerBar: some View {
        ZStack {
            WindowHeaderDragView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)

            HStack(spacing: 7) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(vm.nowPlayingTitle)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Color.white)
                        .lineLimit(1)
                    HStack(spacing: 6) {
                        if let info = vm.nowPlayingMediaInfo {
                            if !info.format.isEmpty { Text(info.format) }
                            if !info.resolution.isEmpty { Text(info.resolution) }
                            if info.sizeBytes > 0 { Text(formatBytes(info.sizeBytes)) }
                        }
                        if !activeVideoCodec.isEmpty {
                            badgeChip(activeVideoCodec)
                        }
                        if !activeAudioCodec.isEmpty {
                            badgeChip(activeAudioCodec)
                        }
                        if vm.nowPlayingBoosted {
                            badgeChip("⚡ 6× Boost", highlighted: true)
                        }
                        if activeAudioCount > 1 {
                            Text("\(activeAudioCount) audio")
                                .foregroundStyle(Theme.accentGlow)
                        }
                    }
                    .font(.system(size: 10.5))
                    .foregroundStyle(Color.white.opacity(0.65))
                    .lineLimit(1)
                }
                .frame(minWidth: 120, maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
                .onTapGesture(count: 2) {
                    NSApp.keyWindow?.performZoom(nil)
                }
                .layoutPriority(-1)

                // Codec & Video Options Menu
                codecOptionsMenu
                    .layoutPriority(1)

                // Audio track selector
                audioTrackMenu
                    .layoutPriority(1)

                // Subtitle selector
                subtitleMenu
                    .layoutPriority(1)

                // Disc Titles / Chapters / Menu Navigation (for ISO / DVD / Blu-ray / multi-chapter MKV)
                discMenu
                    .layoutPriority(1)

                // Speed selector
                Menu {
                    ForEach(rates, id: \.self) { r in
                        Button {
                            setRate(r)
                        } label: {
                            HStack {
                                Text(rateLabel(r))
                                if currentRate == r { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    playerPill(symbol: "gauge.with.needle", text: rateLabel(currentRate))
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .layoutPriority(1)
                .help("Playback speed")

                if let url = vm.nowPlayingURL {
                    // Multi-thread download
                    Button {
                        let name = url.lastPathComponent.isEmpty ? "\(vm.nowPlayingTitle).mp4" : url.lastPathComponent
                        vm.downloadURL(url, title: vm.nowPlayingTitle, fileName: name)
                    } label: {
                        playerPill(symbol: "arrow.down.circle", text: "Download")
                    }
                    .buttonStyle(.plain)
                    .fixedSize()
                    .layoutPriority(1)
                    .help("Download file with 8 parallel connections")

                    // Open in external player
                    Menu {
                        ForEach(PlayerEngine.externalPlayers) { engine in
                            Button {
                                vm.openExternalPlayer(engine, url: url, title: vm.nowPlayingTitle)
                            } label: {
                                Label(
                                    engine.isInstalled ? "Open in \(engine.label)" : "\(engine.label) (Copy URL)",
                                    systemImage: engine.symbol
                                )
                            }
                        }
                        Divider()
                        Button {
                            vm.openInBrowser(url)
                        } label: {
                            Label("Open in Browser", systemImage: "safari")
                        }
                    } label: {
                        playerPill(symbol: "arrow.up.forward.app", text: "Open In")
                    }
                    .menuStyle(.borderlessButton)
                    .fixedSize()
                    .layoutPriority(1)
                    .help("Open stream in IINA, VLC, Kodi, mpv, or browser")

                    // Copy stream link
                    Button {
                        vm.copyToClipboard(url.absoluteString, label: "stream URL")
                        copiedLink = true
                        Task {
                            try? await Task.sleep(nanoseconds: 1_800_000_000)
                            copiedLink = false
                        }
                    } label: {
                        playerPill(symbol: copiedLink ? "checkmark" : "link", text: copiedLink ? "Copied" : "Copy")
                    }
                    .buttonStyle(.plain)
                    .fixedSize()
                    .layoutPriority(1)
                    .help("Copy direct stream URL")
                }

                // Media Info
                Button {
                    showPlayerInfo = true
                } label: {
                    playerPill(symbol: "info.circle", text: "Info")
                }
                .buttonStyle(.plain)
                .fixedSize()
                .layoutPriority(1)
                .help("Media Info")
            }
            .padding(.leading, 72) // space for macOS Close / Minimize / Expand buttons
            .padding(.trailing, 4)
        }
        .frame(height: 44)
        .padding(.bottom, 8)
    }

    private func badgeChip(_ text: String, highlighted: Bool = false) -> some View {
        Text(text)
            .font(.system(size: 9.5, weight: .semibold))
            .foregroundStyle(highlighted ? Theme.accentGlow : Color.white.opacity(0.85))
            .padding(.horizontal, 6)
            .padding(.vertical, 1.5)
            .background(
                highlighted ? Theme.accent.opacity(0.22) : Color.white.opacity(0.12),
                in: Capsule()
            )
    }

    private var codecOptionsMenu: some View {
        let tracks = vm.nowPlayingUseVLC ? vlc.detectedTracksSummary : avDetectedTracks
        let pillLabel = activeVideoCodec.isEmpty ? "Codec" : activeVideoCodec

        return Menu {
            if !tracks.isEmpty {
                Section("Detected Codecs & Streams") {
                    ForEach(Array(tracks.enumerated()), id: \.offset) { _, line in
                        Text(line)
                    }
                }
                Divider()
            }

            Section("Built-in Player Engine") {
                Button {
                    vm.switchBuiltInEngine(useVLC: true)
                } label: {
                    HStack {
                        Text("Built-in VLC (MKV / AVI / HEVC / AC3)")
                        if vm.nowPlayingUseVLC { Image(systemName: "checkmark") }
                    }
                }
                Button {
                    vm.switchBuiltInEngine(useVLC: false)
                } label: {
                    HStack {
                        Text("Built-in AVKit (Apple Hardware)")
                        if !vm.nowPlayingUseVLC { Image(systemName: "checkmark") }
                    }
                }
            }

            Divider()

            if vm.nowPlayingUseVLC {
                Section("Decoder & Video Options") {
                    Button {
                        vlc.toggleHardwareDecoding()
                    } label: {
                        HStack {
                            Text("Hardware Decoding (VideoToolbox)")
                            if vlc.hardwareDecoding { Image(systemName: "checkmark") }
                        }
                    }

                    Menu("Deinterlace: \(vlc.deinterlaceMode.label)") {
                        ForEach(VLCDeinterlaceMode.allCases) { mode in
                            Button {
                                vlc.setDeinterlace(mode)
                            } label: {
                                HStack {
                                    Text(mode.label)
                                    if vlc.deinterlaceMode == mode { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    }

                    Menu("Audio Output: \(vlc.audioChannelMode.label)") {
                        ForEach(VLCAudioChannelMode.allCases) { ch in
                            Button {
                                vlc.setAudioChannel(ch)
                            } label: {
                                HStack {
                                    Text(ch.label)
                                    if vlc.audioChannelMode == ch { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    }
                }
            }

            Section("Aspect / Scaling") {
                Button {
                    if vm.nowPlayingUseVLC {
                        vlc.setFillScreen(false)
                    } else {
                        avFillScreen = false
                    }
                } label: {
                    HStack {
                        Text("Fit Window (Letterbox)")
                        if !(vm.nowPlayingUseVLC ? vlc.fillScreen : avFillScreen) { Image(systemName: "checkmark") }
                    }
                }
                Button {
                    if vm.nowPlayingUseVLC {
                        vlc.setFillScreen(true)
                    } else {
                        avFillScreen = true
                    }
                } label: {
                    HStack {
                        Text("Fill / Crop to Frame")
                        if vm.nowPlayingUseVLC ? vlc.fillScreen : avFillScreen { Image(systemName: "checkmark") }
                    }
                }
            }

            Divider()

            Button {
                showPlayerInfo = true
            } label: {
                Label("Full Media Info…", systemImage: "info.circle")
            }
        } label: {
            playerPill(symbol: "cpu", text: pillLabel)
        }
        .menuStyle(.borderlessButton)
        .fixedSize()
        .help("Codec info, hardware decoding, deinterlace, engine & scaling")
    }

    @ViewBuilder
    private var audioTrackMenu: some View {
        if vm.nowPlayingUseVLC {
            if !vlc.audioTracks.isEmpty {
                let currentName = vlc.audioTracks.first(where: { $0.id == vlc.currentAudioTrackID })?.name ?? "Default"
                Menu {
                    ForEach(vlc.audioTracks) { track in
                        Button {
                            vlc.selectAudioTrack(track.id)
                        } label: {
                            HStack {
                                Text(track.name)
                                if track.id == vlc.currentAudioTrackID { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    playerPill(
                        symbol: "speaker.wave.2",
                        text: vlc.audioTracks.count > 1 ? "Audio (\(vlc.audioTracks.count))" : currentName
                    )
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .help("Select audio track")
            }
        } else if let avAudioGroup, !avAudioGroup.options.isEmpty {
            Menu {
                ForEach(Array(avAudioGroup.options.enumerated()), id: \.offset) { _, option in
                    Button {
                        selectAVAudio(option, in: avAudioGroup)
                    } label: {
                        HStack {
                            Text(option.displayName)
                            if option.displayName == avSelectedAudioName { Image(systemName: "checkmark") }
                        }
                    }
                }
            } label: {
                playerPill(
                    symbol: "speaker.wave.2",
                    text: avAudioGroup.options.count > 1 ? "Audio (\(avAudioGroup.options.count))" : avSelectedAudioName
                )
            }
            .menuStyle(.borderlessButton)
            .fixedSize()
            .help("Select audio track")
        }
    }

    @ViewBuilder
    private var subtitleMenu: some View {
        if vm.nowPlayingUseVLC {
            if !vlc.subtitleTracks.isEmpty {
                let currentName = vlc.subtitleTracks.first(where: { $0.id == vlc.currentSubtitleTrackID })?.name ?? "Off"
                Menu {
                    Button {
                        vlc.selectSubtitleTrack(-1)
                    } label: {
                        HStack {
                            Text("Off")
                            if vlc.currentSubtitleTrackID < 0 { Image(systemName: "checkmark") }
                        }
                    }
                    Divider()
                    ForEach(vlc.subtitleTracks) { track in
                        Button {
                            vlc.selectSubtitleTrack(track.id)
                        } label: {
                            HStack {
                                Text(track.name)
                                if track.id == vlc.currentSubtitleTrackID { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    playerPill(symbol: "captions.bubble", text: currentName)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .help("Select subtitles")
            }
        } else if let avSubtitleGroup, !avSubtitleGroup.options.isEmpty {
            Menu {
                Button("Off") {
                    selectAVSubtitle(nil, in: avSubtitleGroup)
                }
                Divider()
                ForEach(Array(avSubtitleGroup.options.enumerated()), id: \.offset) { _, option in
                    Button(option.displayName) {
                        selectAVSubtitle(option, in: avSubtitleGroup)
                    }
                }
            } label: {
                playerPill(symbol: "captions.bubble", text: avSelectedSubtitleName)
            }
            .menuStyle(.borderlessButton)
            .fixedSize()
            .help("Select subtitles")
        }
    }

    @ViewBuilder
    private var discMenu: some View {
        if vm.nowPlayingUseVLC && (vlc.isDiscStream || vlc.discTitles.count > 1 || vlc.discChapters.count > 1) {
            Menu {
                if !vlc.discTitles.isEmpty {
                    Menu("Titles (\(vlc.discTitles.count))") {
                        ForEach(vlc.discTitles) { title in
                            Button {
                                vlc.selectTitle(title.id)
                            } label: {
                                HStack {
                                    Text(title.name)
                                    if title.id == vlc.currentTitleIndex { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    }
                }
                if !vlc.discChapters.isEmpty {
                    Menu("Chapters (\(vlc.discChapters.count))") {
                        ForEach(vlc.discChapters) { ch in
                            Button {
                                vlc.selectChapter(ch.id)
                            } label: {
                                HStack {
                                    Text(ch.name)
                                    if ch.id == vlc.currentChapterIndex { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    }
                    Button { vlc.previousChapter() } label: { Label("Previous Chapter", systemImage: "backward.end") }
                    Button { vlc.nextChapter() } label: { Label("Next Chapter", systemImage: "forward.end") }
                    Divider()
                }
                Section("Disc Menu Navigation") {
                    Button { vlc.discNavigate(.activate) } label: { Label("Menu Select / OK", systemImage: "return") }
                    Button { vlc.discNavigate(.up) } label: { Label("Menu Up", systemImage: "arrow.up") }
                    Button { vlc.discNavigate(.down) } label: { Label("Menu Down", systemImage: "arrow.down") }
                    Button { vlc.discNavigate(.left) } label: { Label("Menu Left", systemImage: "arrow.left") }
                    Button { vlc.discNavigate(.right) } label: { Label("Menu Right", systemImage: "arrow.right") }
                }
            } label: {
                playerPill(symbol: "opticaldisc", text: vlc.discChapters.count > 1 ? "Disc (\(vlc.discChapters.count)ch)" : "Disc")
            }
            .menuStyle(.borderlessButton)
            .fixedSize()
            .help("ISO / DVD / Blu-ray titles, chapters & disc menu controls")
        }
    }

    private func playerPill(symbol: String, text: String) -> some View {
        HStack(spacing: 4) {
            Image(systemName: symbol).font(.system(size: 10.5, weight: .semibold))
            Text(text).font(.system(size: 11, weight: .medium)).lineLimit(1)
        }
        .foregroundStyle(Color.white.opacity(0.95))
        .padding(.horizontal, 9)
        .padding(.vertical, 5.5)
        .background(Color.white.opacity(0.14), in: Capsule())
        .overlay(Capsule().strokeBorder(Color.white.opacity(0.18), lineWidth: 1))
    }

    @ViewBuilder
    private func unsupportedFormatOverlay(heading: String, errorText: String, showSwitchToVLC: Bool) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "exclamationmark.triangle.fill")
                .font(.system(size: 34))
                .foregroundStyle(Theme.amber)
            Text(heading)
                .font(.system(size: 15, weight: .bold))
                .foregroundStyle(Color.white)
            Text(errorText)
                .font(.system(size: 12))
                .foregroundStyle(Color.white.opacity(0.74))
                .multilineTextAlignment(.center)
                .frame(maxWidth: 460)

            HStack(spacing: 10) {
                if showSwitchToVLC {
                    Button {
                        vm.switchBuiltInEngine(useVLC: true)
                    } label: {
                        Label("Play with Built-in VLC", systemImage: "cone.fill")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.white)
                            .padding(.horizontal, 13)
                            .padding(.vertical, 8)
                            .background(Theme.accentGradient, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }

                if let url = vm.nowPlayingURL {
                    ForEach([PlayerEngine.iina, .vlc]) { engine in
                        Button {
                            vm.openExternalPlayer(engine, url: url, title: vm.nowPlayingTitle)
                        } label: {
                            Label("Open in \(engine == .vlc ? "VLC App" : engine.label)", systemImage: engine.symbol)
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Color.white)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(Color.white.opacity(0.16), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                    Button {
                        vm.copyToClipboard(url.absoluteString, label: "stream URL")
                    } label: {
                        Label("Copy URL", systemImage: "doc.on.doc")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(Color.white.opacity(0.16), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(28)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    @ViewBuilder
    private var playerContextMenu: some View {
        if let url = vm.nowPlayingURL {
            Button {
                vm.switchBuiltInEngine(useVLC: !vm.nowPlayingUseVLC)
            } label: {
                Label(
                    vm.nowPlayingUseVLC ? "Switch to Built-in AVKit" : "Switch to Built-in VLC",
                    systemImage: vm.nowPlayingUseVLC ? "play.rectangle.fill" : "cone.fill"
                )
            }

            Divider()

            Button {
                let name = url.lastPathComponent.isEmpty ? "\(vm.nowPlayingTitle).mp4" : url.lastPathComponent
                vm.downloadURL(url, title: vm.nowPlayingTitle, fileName: name)
            } label: {
                Label("Download File (8-Thread Fast)", systemImage: "arrow.down.circle")
            }

            Button {
                vm.copyToClipboard(url.absoluteString, label: "stream URL")
            } label: {
                Label("Copy Stream URL", systemImage: "doc.on.doc")
            }

            Button {
                showPlayerInfo = true
            } label: {
                Label("Media Info…", systemImage: "info.circle")
            }

            Divider()

            Menu {
                ForEach(PlayerEngine.externalPlayers) { engine in
                    Button {
                        vm.openExternalPlayer(engine, url: url, title: vm.nowPlayingTitle)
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
    }

    // MARK: - Helpers

    private struct PlaybackKey: Equatable {
        let url: URL?
        let useVLC: Bool
    }

    private var activeAudioCount: Int {
        vm.nowPlayingUseVLC ? vlc.audioTracks.count : (avAudioGroup?.options.count ?? 0)
    }

    private var activeVideoCodec: String {
        vm.nowPlayingUseVLC ? vlc.videoCodecBadge : avVideoCodecBadge
    }

    private var activeAudioCodec: String {
        vm.nowPlayingUseVLC ? vlc.audioCodecBadge : avAudioCodecBadge
    }

    private var currentRate: Float {
        vm.nowPlayingUseVLC ? vlc.playbackRate : avPlaybackRate
    }

    private var enrichedMediaInfo: MediaInfoSnapshot? {
        if var base = vm.nowPlayingMediaInfo {
            if base.streamURL.isEmpty, let url = vm.nowPlayingURL { base.streamURL = url.absoluteString }
            return base
        }
        guard let url = vm.nowPlayingURL else { return nil }
        return MediaInfoSnapshot(title: vm.nowPlayingTitle, kind: "Stream", streamURL: url.absoluteString)
    }

    private func configureActiveEngine() async {
        statusObserver?.invalidate()
        statusObserver = nil
        avFailedError = nil

        guard let url = vm.nowPlayingPlayableURL else {
            vlc.stop()
            return
        }

        if vm.nowPlayingUseVLC {
            vlc.load(url: url)
        } else {
            vlc.stop()
            await inspectAVPlayer()
        }
    }

    private func inspectAVPlayer() async {
        avAudioGroup = nil
        avSubtitleGroup = nil
        avDetectedTracks = []
        avVideoCodecBadge = ""
        avAudioCodecBadge = ""
        avPlaybackRate = 1.0

        guard let item = vm.nowPlayingPlayer?.currentItem else { return }

        statusObserver = item.observe(\.status, options: [.initial, .new]) { observed, _ in
            Task { @MainActor in
                if observed.status == .failed {
                    self.avFailedError = observed.error?.localizedDescription ?? "Unsupported codec or container."
                }
            }
        }

        let asset = item.asset
        if let audible = try? await asset.loadMediaSelectionGroup(for: .audible) {
            self.avAudioGroup = audible
            let current = item.currentMediaSelection.selectedMediaOption(in: audible)
            self.avSelectedAudioName = current?.displayName ?? audible.options.first?.displayName ?? "Default"
        }
        if let legible = try? await asset.loadMediaSelectionGroup(for: .legible) {
            self.avSubtitleGroup = legible
            let current = item.currentMediaSelection.selectedMediaOption(in: legible)
            self.avSelectedSubtitleName = current?.displayName ?? "Off"
        }

        if let tracks = try? await asset.load(.tracks) {
            var summary: [String] = []
            var vBadge = ""
            var aBadge = ""
            for track in tracks {
                let type = track.mediaType == .video ? "Video" : (track.mediaType == .audio ? "Audio" : track.mediaType.rawValue)
                var parts: [String] = [type]
                var codecName = ""
                if let descs = try? await track.load(.formatDescriptions), let first = descs.first {
                    let subType = CMFormatDescriptionGetMediaSubType(first)
                    codecName = fourCCString(subType)
                    parts.append(codecName)
                }
                if track.mediaType == .video, let nat = try? await track.load(.naturalSize) {
                    if nat.width > 0 && nat.height > 0 {
                        parts.append("\(Int(nat.width))×\(Int(nat.height))")
                    }
                    if let fps = try? await track.load(.nominalFrameRate), fps > 0 {
                        parts.append(String(format: "%.2f fps", fps))
                    }
                    if vBadge.isEmpty && !codecName.isEmpty { vBadge = codecName }
                } else if track.mediaType == .audio, aBadge.isEmpty, !codecName.isEmpty {
                    aBadge = codecName
                }
                if let lang = try? await track.load(.languageCode), !lang.isEmpty {
                    parts.append(lang.uppercased())
                }
                summary.append(parts.joined(separator: " · "))
            }
            self.avDetectedTracks = summary
            self.avVideoCodecBadge = vBadge
            self.avAudioCodecBadge = aBadge
        }
    }

    private func selectAVAudio(_ option: AVMediaSelectionOption, in group: AVMediaSelectionGroup) {
        vm.nowPlayingPlayer?.currentItem?.select(option, in: group)
        avSelectedAudioName = option.displayName
    }

    private func selectAVSubtitle(_ option: AVMediaSelectionOption?, in group: AVMediaSelectionGroup) {
        vm.nowPlayingPlayer?.currentItem?.select(option, in: group)
        avSelectedSubtitleName = option?.displayName ?? "Off"
    }

    private func setRate(_ rate: Float) {
        if vm.nowPlayingUseVLC {
            vlc.setRate(rate)
        } else {
            avPlaybackRate = rate
            guard let player = vm.nowPlayingPlayer else { return }
            if #available(macOS 13.0, *) {
                player.defaultRate = rate
            }
            if player.timeControlStatus != .paused {
                player.rate = rate
            }
        }
    }

    private func rateLabel(_ r: Float) -> String {
        r == floor(r) ? String(format: "%.0f×", r) : String(format: "%g×", r)
    }

    private func fourCCString(_ code: FourCharCode) -> String {
        let bytes: [UInt8] = [
            UInt8((code >> 24) & 0xff),
            UInt8((code >> 16) & 0xff),
            UInt8((code >> 8) & 0xff),
            UInt8(code & 0xff),
        ]
        let raw = String(bytes: bytes, encoding: .ascii)?.trimmingCharacters(in: .whitespaces) ?? ""
        switch raw.lowercased() {
        case "hvc1", "hev1": return "HEVC"
        case "avc1": return "H.264"
        case "mp4a": return "AAC"
        default: return raw.uppercased()
        }
    }
}

struct AVKitPlayerView: NSViewRepresentable {
    let player: AVPlayer
    var fillScreen: Bool = false

    func makeNSView(context: Context) -> AVPlayerView {
        let view = AVPlayerView()
        view.player = player
        view.controlsStyle = .floating
        view.allowsPictureInPicturePlayback = true
        view.showsFullScreenToggleButton = true
        view.showsSharingServiceButton = true
        view.videoGravity = fillScreen ? .resizeAspectFill : .resizeAspect
        return view
    }

    func updateNSView(_ nsView: AVPlayerView, context: Context) {
        if nsView.player !== player {
            nsView.player = player
        }
        let targetGravity: AVLayerVideoGravity = fillScreen ? .resizeAspectFill : .resizeAspect
        if nsView.videoGravity != targetGravity {
            nsView.videoGravity = targetGravity
        }
    }
}

struct MediaInfoSheet: View {
    @EnvironmentObject var vm: VaultViewModel
    let info: MediaInfoSnapshot
    var detectedTracks: [String] = []
    let onClose: () -> Void

    var body: some View {
        ZStack {
            Theme.canvasGradient.ignoresSafeArea()

            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    Image(systemName: "info.circle.fill")
                        .font(.system(size: 18))
                        .foregroundStyle(Theme.accent)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(info.title)
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(Theme.textPrimary)
                            .lineLimit(2)
                        if !info.subtitle.isEmpty {
                            Text(info.subtitle)
                                .font(.system(size: 12))
                                .foregroundStyle(Theme.textSecondary)
                                .lineLimit(1)
                        }
                    }
                    Spacer()
                    Button(action: onClose) {
                        Image(systemName: "xmark")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundStyle(Theme.textSecondary)
                            .padding(8)
                            .background(.ultraThinMaterial, in: Circle())
                    }
                    .buttonStyle(.plain)
                }
                .padding(20)

                Divider().overlay(Theme.hairline)

                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        infoSection("Details") {
                            infoRow("Kind", info.kind)
                            if !info.format.isEmpty { infoRow("Format", info.format) }
                            if !info.resolution.isEmpty { infoRow("Resolution", info.resolution) }
                            if !info.duration.isEmpty { infoRow("Duration", info.duration) }
                            if info.sizeBytes > 0 { infoRow("Size", formatBytes(info.sizeBytes)) }
                            if !info.bitrate.isEmpty { infoRow("Bitrate", "\(info.bitrate) kbps") }
                            if !info.source.isEmpty { infoRow("Source", info.source) }
                            if info.year > 0 { infoRow("Year", "\(info.year)") }
                            if info.downloads > 0 { infoRow("Downloads", formatCount(info.downloads)) }
                            if info.rating > 0 { infoRow("Rating", String(format: "%.1f (%d reviews)", info.rating, info.numReviews)) }
                            if !info.identifier.isEmpty { infoRow("Identifier", info.identifier, copyable: true) }
                        }

                        if !detectedTracks.isEmpty {
                            infoSection("Detected Media Tracks & Codecs") {
                                ForEach(Array(detectedTracks.enumerated()), id: \.offset) { idx, t in
                                    infoRow("Track \(idx + 1)", t)
                                }
                            }
                        }

                        if !info.streamURL.isEmpty {
                            infoSection("Direct Stream URL") {
                                Text(info.streamURL)
                                    .font(.system(size: 11.5, design: .monospaced))
                                    .foregroundStyle(Theme.textPrimary)
                                    .textSelection(.enabled)
                                    .frame(maxWidth: .infinity, alignment: .leading)

                                HStack(spacing: 8) {
                                    Button {
                                        vm.copyToClipboard(info.streamURL, label: "stream URL")
                                    } label: {
                                        Label("Copy Stream URL", systemImage: "doc.on.doc")
                                    }
                                    .buttonStyle(AccentButtonStyle())

                                    if let url = URL(string: info.streamURL) {
                                        Button {
                                            let name = url.lastPathComponent.isEmpty ? "\(info.title).mp4" : url.lastPathComponent
                                            vm.downloadURL(url, title: info.title, fileName: name)
                                        } label: {
                                            Label("Download (8-Thread)", systemImage: "arrow.down.circle")
                                        }
                                        .buttonStyle(AccentButtonStyle(filled: false))

                                        Menu {
                                            ForEach(PlayerEngine.externalPlayers) { engine in
                                                Button {
                                                    vm.openExternalPlayer(engine, url: url, title: info.title)
                                                } label: {
                                                    Label(engine.label, systemImage: engine.symbol)
                                                }
                                            }
                                            Divider()
                                            Button {
                                                vm.openInBrowser(url)
                                            } label: {
                                                Label("Open in Browser", systemImage: "safari")
                                            }
                                        } label: {
                                            Label("Open in Player", systemImage: "arrow.up.forward.app")
                                        }
                                        .menuStyle(.borderlessButton)
                                        .fixedSize()
                                    }
                                }
                                .padding(.top, 4)
                            }
                        }

                        if !info.archiveURL.isEmpty {
                            infoSection("Archive.org Page") {
                                HStack {
                                    Text(info.archiveURL)
                                        .font(.system(size: 11.5, design: .monospaced))
                                        .foregroundStyle(Theme.textSecondary)
                                        .textSelection(.enabled)
                                    Spacer()
                                    Button {
                                        vm.copyToClipboard(info.archiveURL, label: "Archive.org link")
                                    } label: {
                                        Image(systemName: "doc.on.doc")
                                            .font(.system(size: 12))
                                            .foregroundStyle(Theme.accent)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }

                        if !info.formats.isEmpty {
                            infoSection("Available Formats") {
                                Text(info.formats.joined(separator: " · "))
                                    .font(.system(size: 12))
                                    .foregroundStyle(Theme.textSecondary)
                            }
                        }

                        if !info.description.isEmpty {
                            infoSection("Description") {
                                Text(info.description)
                                    .font(.system(size: 12))
                                    .foregroundStyle(Theme.textSecondary)
                                    .textSelection(.enabled)
                            }
                        }
                    }
                    .padding(20)
                }
            }
        }
        .frame(width: 560, height: 520)
    }

    private func infoSection<Content: View>(_ title: String, @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title.uppercased())
                .font(.system(size: 10, weight: .semibold))
                .tracking(0.8)
                .foregroundStyle(Theme.textTertiary)
            VStack(alignment: .leading, spacing: 8) {
                content()
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassPanel(cornerRadius: 12)
        }
    }

    private func infoRow(_ key: String, _ value: String, copyable: Bool = false) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Text(key)
                .font(.system(size: 12))
                .foregroundStyle(Theme.textSecondary)
                .frame(width: 96, alignment: .leading)
            Text(value)
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(Theme.textPrimary)
                .textSelection(.enabled)
            Spacer()
            if copyable {
                Button {
                    vm.copyToClipboard(value, label: key.lowercased())
                } label: {
                    Image(systemName: "doc.on.doc")
                        .font(.system(size: 11))
                        .foregroundStyle(Theme.accent)
                }
                .buttonStyle(.plain)
            }
        }
    }
}
