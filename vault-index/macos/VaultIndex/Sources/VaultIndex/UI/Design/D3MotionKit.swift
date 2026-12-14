import SwiftUI

// MARK: - 1. Magnetic Pointer Tracking Modifier (D3 follow + settle springs)

struct D3MagneticModifier: ViewModifier {
    var maxOffset: CGFloat = 5
    @State private var offset: CGSize = .zero
    @State private var isHovered = false
    @State private var boxSize: CGSize = CGSize(width: 120, height: 60)

    func body(content: Content) -> some View {
        content
            .background(
                GeometryReader { geo in
                    Color.clear
                        .onAppear { boxSize = geo.size }
                        .onChange(of: geo.size) { boxSize = $0 }
                }
            )
            .offset(offset)
            .scaleEffect(isHovered ? 1.012 : 1.0)
            .animation(isHovered ? D3Spring.follow : D3Spring.settle, value: offset)
            .animation(D3Spring.settle, value: isHovered)
            .onContinuousHover { phase in
                switch phase {
                case .active(let loc):
                    isHovered = true
                    let cx = max(boxSize.width / 2, 1)
                    let cy = max(boxSize.height / 2, 1)
                    let nx = max(-1, min(1, (loc.x - cx) / cx))
                    let ny = max(-1, min(1, (loc.y - cy) / cy))
                    offset = CGSize(width: nx * maxOffset, height: ny * maxOffset)
                case .ended:
                    isHovered = false
                    offset = .zero
                }
            }
    }
}

extension View {
    func d3Magnetic(maxOffset: CGFloat = 4.5) -> some View {
        modifier(D3MagneticModifier(maxOffset: maxOffset))
    }
}

// MARK: - 2. Like Burst Heart Button (Particle burst + D3Spring.pop)

struct D3LikeBurstButton: View {
    let isLiked: Bool
    var size: CGFloat = 14
    var showBackground: Bool = false
    let action: () -> Void

    @State private var burstPhase: CGFloat = 0
    @State private var burstOpacity: Double = 0
    @State private var scale: CGFloat = 1.0

    var body: some View {
        Button {
            let willLike = !isLiked
            action()
            withAnimation(D3Spring.pop) {
                scale = willLike ? 1.28 : 0.85
            }
            if willLike {
                burstPhase = 0
                burstOpacity = 1
                withAnimation(.easeOut(duration: 0.48)) {
                    burstPhase = 1
                    burstOpacity = 0
                }
            }
            Task { @MainActor in
                try? await Task.sleep(nanoseconds: 150_000_000)
                withAnimation(D3Spring.settle) { scale = 1.0 }
            }
        } label: {
            ZStack {
                ForEach(0..<8, id: \.self) { i in
                    let angle = (Double(i) / 8.0) * (.pi * 2)
                    let dist = Double(size) * 1.45 * Double(burstPhase)
                    Circle()
                        .fill(i % 2 == 0 ? Theme.rose : Theme.accentGlow)
                        .frame(width: max(2.5, 4.5 * (1 - burstPhase)), height: max(2.5, 4.5 * (1 - burstPhase)))
                        .offset(x: CGFloat(cos(angle) * dist), y: CGFloat(sin(angle) * dist))
                        .opacity(burstOpacity)
                }

                Image(systemName: isLiked ? "heart.fill" : "heart")
                    .font(.system(size: size, weight: .bold))
                    .foregroundStyle(isLiked ? Theme.rose : (showBackground ? .white : Theme.textSecondary))
                    .scaleEffect(scale)
            }
            .padding(showBackground ? 7 : 4)
            .background {
                if showBackground {
                    Color.black.opacity(0.45)
                        .background(.ultraThinMaterial, in: Circle())
                        .clipShape(Circle())
                }
            }
        }
        .buttonStyle(.plain)
        .help(isLiked ? "Remove from Favorites" : "Save to Favorites")
    }
}

// MARK: - 3. Hold-to-Confirm Trash Button (Prevents accidental folder deletion)

struct D3HoldDeleteButton: View {
    let tooltip: String
    let action: () -> Void

    @State private var holding = false
    @State private var progress: CGFloat = 0
    @State private var holdTask: Task<Void, Never>? = nil
    @State private var hovering = false

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous)
                .fill(holding ? Theme.rose.opacity(0.24) : (hovering ? Theme.rose.opacity(0.14) : Theme.rose.opacity(0.06)))
            RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous)
                .strokeBorder(holding ? Theme.rose : (hovering ? Theme.rose.opacity(0.45) : Theme.hairline), lineWidth: 1)

            Circle()
                .trim(from: 0, to: progress)
                .stroke(Theme.rose, style: StrokeStyle(lineWidth: 2, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .frame(width: 19, height: 19)

            Image(systemName: "trash")
                .font(.system(size: 10.5, weight: .semibold))
                .foregroundStyle(holding ? .white : Theme.rose.opacity(0.9))
                .scaleEffect(holding ? 0.88 : 1.0)
        }
        .frame(width: 28, height: 24)
        .contentShape(RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous))
        .onHover { hovering = $0 }
        .help("\(tooltip) (Hold to confirm)")
        .gesture(
            DragGesture(minimumDistance: 0)
                .onChanged { _ in
                    guard !holding else { return }
                    holding = true
                    progress = 0
                    withAnimation(.linear(duration: 0.58)) {
                        progress = 1.0
                    }
                    holdTask?.cancel()
                    holdTask = Task { @MainActor in
                        try? await Task.sleep(nanoseconds: 600_000_000)
                        if !Task.isCancelled && holding {
                            holding = false
                            progress = 0
                            action()
                        }
                    }
                }
                .onEnded { _ in
                    holdTask?.cancel()
                    holdTask = nil
                    holding = false
                    withAnimation(D3Spring.settle) {
                        progress = 0
                    }
                }
        )
    }
}

// MARK: - 4. Shimmer Sweep Overlay (Active loading / 8-thread download telemetry)

struct D3ShimmerSweep: View {
    @State private var phase: CGFloat = -0.7

    var body: some View {
        GeometryReader { geo in
            LinearGradient(
                colors: [.clear, Color.white.opacity(0.10), .clear],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .frame(width: geo.size.width * 0.55)
            .offset(x: phase * (geo.size.width * 1.4))
            .onAppear {
                withAnimation(.linear(duration: 1.5).repeatForever(autoreverses: false)) {
                    phase = 1.1
                }
            }
        }
        .allowsHitTesting(false)
        .clipped()
    }
}

// MARK: - 5. Command Palette (⌘K) — Spotlight Navigation & Actions

struct D3CommandAction: Identifiable {
    let id: String
    let title: String
    let subtitle: String
    let symbol: String
    let tint: Color
    let badge: String
    let run: () -> Void
}

struct D3CommandPaletteOverlay: View {
    @EnvironmentObject var vm: VaultViewModel
    @Binding var isPresented: Bool
    @State private var searchText = ""
    @State private var highlightedIndex = 0
    @FocusState private var fieldFocused: Bool

    private var commands: [D3CommandAction] {
        var list: [D3CommandAction] = []
        let q = searchText.trimmingCharacters(in: .whitespacesAndNewlines)

        if !q.isEmpty {
            list.append(D3CommandAction(
                id: "search_\(q)",
                title: "Search Archive.org for \"\(q)\"",
                subtitle: "Run ranked query across all media",
                symbol: "magnifyingglass",
                tint: Theme.accent,
                badge: "SEARCH"
            ) {
                vm.query = q
                vm.runSearch()
            })
        }

        // Core Navigation
        for section in NavSection.allCases {
            list.append(D3CommandAction(
                id: "nav_\(section.rawValue)",
                title: "Go to \(section.label)",
                subtitle: navSubtitle(for: section),
                symbol: section.symbol,
                tint: Theme.accentGlow,
                badge: "VIEW"
            ) {
                withAnimation(D3Spring.soft) {
                    vm.nav = section
                    vm.selectedItem = nil
                }
            })
        }

        // Folders (match query if typed, else top folders & language subfolders)
        let matchingFolders = vm.state.folders.filter { f in
            q.isEmpty || f.name.localizedCaseInsensitiveContains(q) || vm.folderFullPath(f.id).localizedCaseInsensitiveContains(q)
        }
        for folder in matchingFolders.prefix(q.isEmpty ? 6 : 10) {
            list.append(D3CommandAction(
                id: "folder_\(folder.id)",
                title: "Open Folder: \(folder.name)",
                subtitle: "\(vm.folderFullPath(folder.id)) · \(vm.recursiveTrackCount(for: folder.id)) songs",
                symbol: "folder.fill",
                tint: Theme.teal,
                badge: "FOLDER"
            ) {
                withAnimation(D3Spring.soft) {
                    vm.nav = .folders
                    vm.openFolder(folder.id)
                }
            })
        }

        // Preset Searches & Actions
        let presets: [(String, String, MediaScope, String)] = [
            ("Preset: Dolby Atmos & 5.1 Video", "Search multi-channel Surround & Atmos streams", .movies, "dolby atmos 5.1"),
            ("Preset: DTS / DTS-HD Blu-ray", "Search high-bitrate DTS / Matroska archives", .movies, "dts bluray mkv"),
            ("Preset: DVD & Blu-ray ISOs", "Search optical disc rips for VLC / Kodi", .software, "dvd iso"),
            ("Preset: 24-Bit FLAC Lossless", "Search 24-bit audiophile music archives", .audio, "24bit flac"),
        ]
        for (idx, p) in presets.enumerated() {
            list.append(D3CommandAction(
                id: "preset_\(idx)",
                title: p.0,
                subtitle: p.1,
                symbol: "sparkles",
                tint: Theme.emerald,
                badge: "PRESET"
            ) {
                vm.scope = p.2
                vm.query = p.3
                vm.runSearch()
            })
        }

        list.append(D3CommandAction(
            id: "act_theme",
            title: "Switch Theme (\(vm.appTheme == .dark ? "Daylight Paper" : "Studio Dark"))",
            subtitle: "Toggle neutral D3 Studio Dark / Airy Paper",
            symbol: vm.appTheme.symbol,
            tint: Theme.amber,
            badge: "THEME"
        ) {
            withAnimation(D3Spring.soft) { vm.toggleTheme() }
        })

        list.append(D3CommandAction(
            id: "act_import_backup",
            title: "Import & Sync TV Backup (.json)",
            subtitle: "Sync buckets, folders & favorites from Jio STB / Realme TV",
            symbol: "square.and.arrow.down",
            tint: Theme.teal,
            badge: "SYNC"
        ) {
            vm.importBackupViaPanel()
        })

        list.append(D3CommandAction(
            id: "act_export_backup",
            title: "Export Full Backup (.json)",
            subtitle: "Save TV-compatible vaultindex_backup.json",
            symbol: "square.and.arrow.up",
            tint: Theme.indigo,
            badge: "BACKUP"
        ) {
            vm.exportBackupViaPanel()
        })

        guard !q.isEmpty else { return list }
        let searchTerms = q.lowercased().split(separator: " ").map(String.init)
        return list.filter { act in
            if act.id.hasPrefix("search_") { return true }
            let hay = "\(act.title) \(act.subtitle) \(act.badge)".lowercased()
            return searchTerms.allSatisfy { hay.contains($0) }
        }
    }

    private func navSubtitle(for section: NavSection) -> String {
        switch section {
        case .search: return "Search & rank Archive.org media"
        case .collections: return "\(vm.state.buckets.count) collections · \(vm.activeBucket.tracks.count) active"
        case .folders: return "\(vm.state.folders.count) folders · \(vm.totalFolderTracksCount) songs"
        case .downloads: return "\(vm.downloads.count) download tasks"
        case .favorites: return "\(vm.state.favorites.count) saved favorites"
        case .settings: return "Players, Stream Booster, TV Sync & Themes"
        }
    }

    var body: some View {
        ZStack {
            Color.black.opacity(ThemeKit.current == .dark ? 0.58 : 0.28)
                .ignoresSafeArea()
                .onTapGesture { dismiss() }

            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    Image(systemName: "command")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundStyle(Theme.accent)
                    TextField("Jump to folder, search Archive.org, switch view or player…", text: $searchText)
                        .textFieldStyle(.plain)
                        .font(.system(size: 14.5, weight: .medium))
                        .foregroundStyle(Theme.textPrimary)
                        .focused($fieldFocused)
                        .onSubmit {
                            if commands.indices.contains(highlightedIndex) {
                                execute(commands[highlightedIndex])
                            } else if let first = commands.first {
                                execute(first)
                            }
                        }
                    Button("ESC") { dismiss() }
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(Theme.textTertiary)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(Theme.hairline, in: RoundedRectangle(cornerRadius: 5, style: .continuous))
                        .buttonStyle(.plain)
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 14)

                Divider().overlay(Theme.hairline)

                ScrollView {
                    LazyVStack(spacing: 4) {
                        ForEach(Array(commands.enumerated()), id: \.element.id) { idx, cmd in
                            let selected = idx == highlightedIndex
                            Button {
                                execute(cmd)
                            } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: cmd.symbol)
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundStyle(cmd.tint)
                                        .frame(width: 28, height: 28)
                                        .background(cmd.tint.opacity(0.14), in: RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous))

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(cmd.title)
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundStyle(Theme.textPrimary)
                                            .lineLimit(1)
                                        Text(cmd.subtitle)
                                            .font(.system(size: 11))
                                            .foregroundStyle(Theme.textSecondary)
                                            .lineLimit(1)
                                    }

                                    Spacer()

                                    Text(cmd.badge)
                                        .font(.system(size: 9.5, weight: .bold))
                                        .foregroundStyle(cmd.tint)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 2.5)
                                        .background(cmd.tint.opacity(0.12), in: Capsule())
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(
                                    RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                                        .fill(selected ? Theme.accentSoft : Color.clear)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous)
                                        .strokeBorder(selected ? Theme.accent.opacity(0.45) : Color.clear, lineWidth: 1)
                                )
                                .contentShape(RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous))
                            }
                            .buttonStyle(.plain)
                            .onHover { over in
                                if over {
                                    withAnimation(D3Spring.lead) { highlightedIndex = idx }
                                }
                            }
                        }
                    }
                    .padding(10)
                }
                .frame(maxHeight: 360)
            }
            .frame(width: 620)
            .glassPanel(cornerRadius: D3Radius.sheet, strong: true)
            .shadow(color: .black.opacity(0.55), radius: 36, y: 20)
            .transition(.scale(scale: 0.96).combined(with: .opacity))
        }
        .onAppear {
            highlightedIndex = 0
            fieldFocused = true
        }
        .onChange(of: searchText) { _ in
            highlightedIndex = 0
        }
    }

    private func execute(_ action: D3CommandAction) {
        dismiss()
        action.run()
    }

    private func dismiss() {
        withAnimation(D3Spring.soft) { isPresented = false }
    }
}

// MARK: - 6. Jelly Scrubber (Velocity-squashed thumb + spring-settled track)

struct D3JellyScrubber: View {
    @Binding var value: Double
    var onEditingChanged: (Bool) -> Void

    @State private var isDragging = false
    @State private var isHovered = false
    @State private var stretchX: CGFloat = 1.0
    @State private var stretchY: CGFloat = 1.0
    @State private var lastDragX: CGFloat? = nil

    var body: some View {
        GeometryReader { geo in
            let width = max(geo.size.width, 1)
            let clamped = max(0, min(1, value))
            let fillWidth = width * clamped
            let trackHeight: CGFloat = (isDragging || isHovered) ? 8 : 5

            ZStack(alignment: .leading) {
                Capsule()
                    .fill(Color.white.opacity(0.18))
                    .frame(height: trackHeight)

                Capsule()
                    .fill(Theme.accentGradient)
                    .frame(width: max(fillWidth, isDragging ? 8 : 0), height: trackHeight)

                Capsule()
                    .fill(Color.white)
                    .frame(width: (isDragging || isHovered) ? 14 : 10, height: (isDragging || isHovered) ? 14 : 10)
                    .scaleEffect(x: stretchX, y: stretchY)
                    .shadow(color: Theme.accent.opacity(0.65), radius: isDragging ? 8 : 3)
                    .offset(x: max(0, min(width - 14, fillWidth - 7)))
            }
            .frame(height: 18)
            .contentShape(Rectangle())
            .animation(isDragging ? D3Spring.follow : D3Spring.settle, value: isHovered)
            .animation(D3Spring.settle, value: isDragging)
            .animation(isDragging ? D3Spring.follow : D3Spring.settle, value: stretchX)
            .onHover { isHovered = $0 }
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { drag in
                        if !isDragging {
                            isDragging = true
                            onEditingChanged(true)
                        }
                        let ratio = max(0, min(1, Double(drag.location.x / width)))
                        value = ratio

                        if let prevX = lastDragX {
                            let vx = abs(drag.location.x - prevX)
                            let factor = min(0.38, vx * 0.018)
                            stretchX = 1.0 + factor
                            stretchY = max(0.76, 1.0 - factor * 0.5)
                        }
                        lastDragX = drag.location.x
                    }
                    .onEnded { _ in
                        lastDragX = nil
                        isDragging = false
                        stretchX = 1.0
                        stretchY = 1.0
                        onEditingChanged(false)
                    }
            )
        }
        .frame(height: 18)
    }
}
