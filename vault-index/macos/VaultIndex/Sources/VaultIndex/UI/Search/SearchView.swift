import SwiftUI
import AppKit

struct SearchView: View {
    @EnvironmentObject var vm: VaultViewModel
    @FocusState private var searchFocused: Bool
    @State private var searchMenuActive = false
    @State private var searchContainerRect: CGRect = .zero
    @State private var dropdownRect: CGRect = .zero
    @State private var mouseMonitor: Any? = nil
    @Namespace private var viewModeNS

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.hairline)
            content
        }
        .sheet(item: $vm.selectedItem) { item in
            DetailView(item: item).environmentObject(vm)
        }
        .onAppear {
            // Prevent macOS from auto-focusing the search TextField and opening recent history on startup
            searchMenuActive = false
            vm.dismissSuggestions()
            DispatchQueue.main.async {
                if let win = NSApp.keyWindow ?? NSApp.windows.first {
                    win.makeFirstResponder(nil)
                }
                searchFocused = false
                searchMenuActive = false
                vm.dismissSuggestions()
            }
            installClickOutsideMonitor()
        }
        .onDisappear {
            removeClickOutsideMonitor()
        }
        .onExitCommand {
            dismissSearchInput()
        }
    }

    private func activateSearchInput() {
        searchFocused = true
        searchMenuActive = true
        vm.openSearchSuggestions()
    }

    private func dismissSearchInput() {
        searchMenuActive = false
        searchFocused = false
        vm.dismissSuggestions()
        NSApp.keyWindow?.makeFirstResponder(nil)
    }

    private func installClickOutsideMonitor() {
        removeClickOutsideMonitor()
        mouseMonitor = NSEvent.addLocalMonitorForEvents(matching: .leftMouseDown) { event in
            guard let win = event.window else { return event }
            let contentHeight = win.contentView?.bounds.height ?? win.frame.height
            let loc = event.locationInWindow
            // Convert AppKit bottom-left window point to SwiftUI top-left coordinates
            let flipped = CGPoint(x: loc.x, y: contentHeight - loc.y)
            let insideSearch = searchContainerRect.contains(flipped)
            let insideDrop = (searchMenuActive && vm.showSuggestions) && dropdownRect.contains(flipped)

            if insideSearch {
                DispatchQueue.main.async {
                    if !searchMenuActive {
                        searchMenuActive = true
                        vm.openSearchSuggestions()
                    }
                }
            } else if !insideDrop && (searchMenuActive || searchFocused || vm.showSuggestions) {
                DispatchQueue.main.async {
                    dismissSearchInput()
                }
            }
            return event
        }
    }

    private func removeClickOutsideMonitor() {
        if let m = mouseMonitor {
            NSEvent.removeMonitor(m)
            mouseMonitor = nil
        }
    }

    private var header: some View {
        VStack(spacing: 16) {
            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(Theme.textSecondary)
                    TextField("Search movies, music, books, software on Archive.org…",
                              text: Binding(
                                get: { vm.query },
                                set: { newVal in
                                    searchMenuActive = true
                                    vm.onQueryChanged(newVal)
                                }
                              ))
                        .textFieldStyle(.plain)
                        .font(.system(size: 15))
                        .foregroundStyle(Theme.textPrimary)
                        .focused($searchFocused)
                        .onSubmit {
                            searchMenuActive = false
                            vm.runSearch()
                        }
                    if !vm.query.isEmpty {
                        Button {
                            vm.query = ""
                            vm.suggestions = []
                            if searchMenuActive {
                                vm.openSearchSuggestions()
                            } else {
                                vm.dismissSuggestions()
                            }
                        } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.textTertiary)
                        }.buttonStyle(.plain)
                    }
                    Button("Search") {
                        searchMenuActive = false
                        vm.runSearch()
                    }
                        .buttonStyle(AccentButtonStyle())
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
            }
            .background(
                GeometryReader { geo in
                    Color.clear
                        .onAppear { searchContainerRect = geo.frame(in: .global) }
                        .onChange(of: geo.frame(in: .global)) { searchContainerRect = $0 }
                }
            )
            .glassPanel(cornerRadius: D3Radius.panel, strong: searchFocused)
            .overlay(
                RoundedRectangle(cornerRadius: D3Radius.panel, style: .continuous)
                    .strokeBorder(searchFocused ? Theme.accentGlow.opacity(0.75) : Color.clear, lineWidth: 1.5)
                    .allowsHitTesting(false)
            )
            .shadow(color: searchFocused ? Theme.accent.opacity(0.22) : .clear, radius: 14, y: 4)
            .animation(D3Spring.soft, value: searchFocused)
            .contentShape(Rectangle())
            .onTapGesture { activateSearchInput() }
            .overlay(alignment: .topLeading) {
                if searchMenuActive && vm.showSuggestions && searchFocused {
                    suggestionsDropdown
                        .background(
                            GeometryReader { geo in
                                Color.clear
                                    .onAppear { dropdownRect = geo.frame(in: .global) }
                                    .onChange(of: geo.frame(in: .global)) { dropdownRect = $0 }
                            }
                        )
                        .offset(y: 54)
                        .transition(.scale(scale: 0.97, anchor: .topLeading).combined(with: .opacity))
                }
            }
            .animation(D3Spring.soft, value: searchMenuActive && vm.showSuggestions && searchFocused)
            .zIndex(10)

            HStack(spacing: 10) {
                ForEach(MediaScope.allCases) { s in
                    PillToggle(label: s.label, symbol: s.symbol, active: vm.scope == s) {
                        vm.setScope(s)
                    }
                }
                Spacer()

                Menu {
                    ForEach(FileSourceFilter.allCases) { src in
                        Button {
                            vm.searchSourceFilter = src
                        } label: {
                            HStack {
                                Text(src.label)
                                if vm.searchSourceFilter == src { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "line.3.horizontal.decrease.circle")
                        Text(vm.searchSourceFilter == .all ? "Original / All" : vm.searchSourceFilter.label)
                    }
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(vm.searchSourceFilter == .all ? Theme.textSecondary : Color.white)
                    .padding(.horizontal, 12).padding(.vertical, 7)
                    .background(vm.searchSourceFilter == .all ? AnyShapeStyle(Color.clear) : AnyShapeStyle(Theme.accentGradient), in: Capsule())
                    .glassPanel(cornerRadius: 999)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()

                Menu {
                    ForEach(SortMode.allCases) { m in
                        Button(m.label) { vm.applySort(m) }
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "arrow.up.arrow.down")
                        Text(vm.sortMode.label)
                    }
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Theme.textSecondary)
                    .padding(.horizontal, 12).padding(.vertical, 7)
                    .glassPanel(cornerRadius: 999)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()

                viewModeSwitcher
            }
        }
        .padding(24)
    }

    private var viewModeSwitcher: some View {
        HStack(spacing: 2) {
            ForEach(ViewMode.allCases) { mode in
                Button {
                    withAnimation(D3Spring.lead) { vm.setViewMode(mode) }
                } label: {
                    Image(systemName: mode.symbol)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(vm.viewMode == mode ? Color.white : Theme.textSecondary)
                        .frame(width: 30, height: 26)
                        .background {
                            if vm.viewMode == mode {
                                RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous)
                                    .fill(Theme.accentGradient)
                                    .matchedGeometryEffect(id: "SEARCH_VIEWMODE_PILL", in: viewModeNS)
                            }
                        }
                        .contentShape(RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous))
                }
                .buttonStyle(.plain)
                .help(mode.label)
            }
        }
        .padding(3)
        .glassPanel(cornerRadius: D3Radius.concentric(outer: D3Radius.tile + 2, padding: 3))
    }

    private var suggestionsDropdown: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(vm.suggestions.enumerated()), id: \.offset) { _, s in
                Button {
                    searchMenuActive = false
                    vm.chooseSuggestion(s)
                    searchFocused = false
                    NSApp.keyWindow?.makeFirstResponder(nil)
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 11)).foregroundStyle(Theme.textTertiary)
                        Text(s).font(.system(size: 13)).foregroundStyle(Theme.textPrimary).lineLimit(1)
                        Spacer()
                        Image(systemName: "arrow.up.left").font(.system(size: 10)).foregroundStyle(Theme.textTertiary)
                    }
                    .padding(.horizontal, 14).padding(.vertical, 9)
                    .contentShape(Rectangle())
                }
                .buttonStyle(SuggestionRowStyle())
            }
        }
        .padding(.vertical, 5)
        .frame(width: 440, alignment: .leading)
        .glassPanel(cornerRadius: 14, strong: true)
    }

    @ViewBuilder private var content: some View {
        if vm.searching {
            loadingState
        } else if let err = vm.searchError {
            emptyState(icon: "exclamationmark.triangle", title: "Search failed", subtitle: err)
        } else if !vm.hasSearched {
            welcomeState
        } else if vm.filteredResults.isEmpty {
            emptyState(icon: "magnifyingglass", title: "No results", subtitle: vm.searchSourceFilter == .all ? "Try a different query or media scope." : "Try switching Source filter back to All Sources.")
        } else {
            resultsGrid
        }
    }

    private var resultsGrid: some View {
        let displayed = vm.filteredResults
        return ScrollView {
            HStack(spacing: 10) {
                Text(displayed.count == vm.results.count
                     ? "\(formatCount(vm.numFound)) results"
                     : "\(displayed.count) shown · \(formatCount(vm.numFound)) total")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Theme.textSecondary)
                Text("· \(vm.latencyMs) ms")
                    .font(.system(size: 11).monospacedDigit())
                    .foregroundStyle(Theme.textTertiary)
                Spacer()

                if !displayed.isEmpty {
                    Button {
                        vm.showBatchFolderPicker = true
                    } label: {
                        Label("All → Folder", systemImage: "folder.badge.plus")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))

                    Button {
                        vm.addAllFilteredResultsToBucket()
                    } label: {
                        Label("All → Collection", systemImage: "square.stack.3d.up")
                    }
                    .buttonStyle(AccentButtonStyle(filled: false))
                }
            }
            .padding(.horizontal, 24).padding(.top, 16).padding(.bottom, 8)

            switch vm.viewMode {
            case .grid:
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 170, maximum: 210), spacing: 16)], spacing: 16) {
                    ForEach(displayed) { item in
                        ResultCard(item: item, large: false).environmentObject(vm)
                            .onTapGesture { vm.openDetail(item) }
                    }
                }
                .padding(.horizontal, 24).padding(.bottom, 28)
            case .largeGrid:
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 280, maximum: 340), spacing: 20)], spacing: 20) {
                    ForEach(displayed) { item in
                        ResultCard(item: item, large: true).environmentObject(vm)
                            .onTapGesture { vm.openDetail(item) }
                    }
                }
                .padding(.horizontal, 24).padding(.bottom, 28)
            case .list:
                LazyVStack(spacing: 6) {
                    ForEach(displayed) { item in
                        ResultListRow(item: item, detailed: false).environmentObject(vm)
                    }
                }
                .padding(.horizontal, 24).padding(.bottom, 28)
            case .detailedList:
                LazyVStack(spacing: 6) {
                    ForEach(displayed) { item in
                        ResultListRow(item: item, detailed: true).environmentObject(vm)
                    }
                }
                .padding(.horizontal, 24).padding(.bottom, 28)
            }
        }
        .id("\(vm.viewMode.rawValue)-\(vm.searchSourceFilter.rawValue)")
    }

    private var loadingState: some View {
        VStack(spacing: 16) {
            RoundedRectangle(cornerRadius: D3Radius.pill, style: .continuous)
                .fill(Theme.cardBg)
                .frame(width: 210, height: 34)
                .overlay(
                    HStack(spacing: 10) {
                        ProgressView().controlSize(.small)
                        Text("Searching Archive.org…")
                            .font(.system(size: 12.5, weight: .semibold))
                            .foregroundStyle(Theme.textPrimary)
                    }
                )
                .overlay(D3ShimmerSweep().clipShape(Capsule()))
                .overlay(Capsule().strokeBorder(Theme.hairlineStrong, lineWidth: 1))
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var welcomeState: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                // Hero title + quick hint
                HStack(alignment: .bottom) {
                    VStack(alignment: .leading, spacing: 5) {
                        Text("ARCHIVE.ORG STUDIO DISCOVERY")
                            .font(.system(size: 10.5, weight: .bold))
                            .tracking(1.1)
                            .foregroundStyle(Theme.accentGlow)
                        Text("Search & Curate Lossless Media")
                            .font(.system(size: 24, weight: .bold, design: .rounded))
                            .tracking(-0.4)
                            .foregroundStyle(Theme.textPrimary)
                        Text("Launch a preset below, press ⌘K to jump anywhere, or browse your 4,656 multi-channel tracks.")
                            .font(.system(size: 12.5))
                            .foregroundStyle(Theme.textSecondary)
                    }
                    Spacer()
                }

                // 2x2 Bento Motion Presets Grid (concentric 20px cards / 10px icon tiles)
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)], spacing: 14) {
                    BentoPresetTile(
                        badge: "5.1 / ATMOS",
                        title: "Dolby Atmos & 5.1 Video",
                        subtitle: "Movies & concert masters with TrueHD Atmos, DD+ / AC3",
                        symbol: "hifispeaker.2.fill",
                        tint: Theme.accentGlow
                    ) {
                        vm.scope = .movies
                        vm.query = "dolby atmos 5.1"
                        vm.runSearch()
                    }
                    BentoPresetTile(
                        badge: "UHD / MKV",
                        title: "DTS / DTS-HD & Blu-ray",
                        subtitle: "High-bitrate MKV remuxes & lossless DTS-HD MA archives",
                        symbol: "film.stack.fill",
                        tint: Theme.indigo
                    ) {
                        vm.scope = .movies
                        vm.query = "dts bluray mkv"
                        vm.runSearch()
                    }
                    BentoPresetTile(
                        badge: "LOSSLESS",
                        title: "24-Bit FLAC & Audiophile",
                        subtitle: "Multi-channel FLAC, WAV & 24-bit studio recordings",
                        symbol: "waveform",
                        tint: Theme.emerald
                    ) {
                        vm.scope = .audio
                        vm.query = "24bit flac"
                        vm.runSearch()
                    }
                    BentoPresetTile(
                        badge: "DISC / ISO",
                        title: "DVD & Blu-ray ISOs",
                        subtitle: "Optical disc images with VLC titles, chapters & disc menus",
                        symbol: "opticaldisc.fill",
                        tint: Theme.teal
                    ) {
                        vm.scope = .software
                        vm.query = "dvd iso"
                        vm.runSearch()
                    }
                }

                // Curated Folder Library Shortcuts + Collections
                HStack(spacing: 14) {
                    ForEach(vm.rootFolders.prefix(2)) { folder in
                        Button {
                            withAnimation(D3Spring.soft) {
                                vm.nav = .folders
                                vm.openFolder(folder.id)
                            }
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "folder.fill")
                                    .font(.system(size: 16))
                                    .foregroundStyle(Theme.teal)
                                    .frame(width: 36, height: 36)
                                    .background(Theme.teal.opacity(0.14), in: RoundedRectangle(cornerRadius: D3Radius.row, style: .continuous))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(folder.name)
                                        .font(.system(size: 13.5, weight: .semibold))
                                        .foregroundStyle(Theme.textPrimary)
                                    Text("\(vm.subfolders(of: folder.id).count) languages · \(vm.recursiveTrackCount(for: folder.id)) songs")
                                        .font(.system(size: 11).monospacedDigit())
                                        .foregroundStyle(Theme.textSecondary)
                                }
                                Spacer()
                                Image(systemName: "arrow.right")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundStyle(Theme.textTertiary)
                            }
                            .padding(14)
                            .glassPanel(cornerRadius: D3Radius.panel)
                            .d3Magnetic(maxOffset: 3)
                        }
                        .buttonStyle(.plain)
                    }
                }

                if !vm.state.recentSearches.isEmpty { recentChips }
            }
            .padding(24)
            .frame(maxWidth: 960, alignment: .leading)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var recentChips: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("RECENT SEARCHES").font(.system(size: 10, weight: .bold)).tracking(1).foregroundStyle(Theme.textTertiary)
            FlowRow(spacing: 8) {
                ForEach(vm.state.recentSearches.prefix(10), id: \.self) { q in
                    Button {
                        vm.query = q; vm.runSearch()
                    } label: {
                        Text(q).font(.system(size: 12, weight: .medium))
                            .foregroundStyle(Theme.textSecondary)
                            .padding(.horizontal, 12).padding(.vertical, 6)
                            .glassPanel(cornerRadius: 999)
                    }.buttonStyle(.plain)
                }
            }
        }
    }

    private func emptyState(icon: String, title: String, subtitle: String) -> some View {
        VStack(spacing: 14) {
            Image(systemName: icon)
                .font(.system(size: 36, weight: .light))
                .foregroundStyle(Theme.textTertiary)
            Text(title).font(.system(size: 17, weight: .semibold)).foregroundStyle(Theme.textPrimary)
            Text(subtitle).font(.system(size: 12.5)).foregroundStyle(Theme.textSecondary)
                .multilineTextAlignment(.center).frame(maxWidth: 360)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

struct PillToggle: View {
    let label: String
    var symbol: String? = nil
    let active: Bool
    let action: () -> Void
    @State private var hovering = false

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let symbol { Image(systemName: symbol).font(.system(size: 11, weight: .semibold)) }
                Text(label).font(.system(size: 12, weight: .semibold))
            }
            .foregroundStyle(active ? Color.white : (hovering ? Theme.textPrimary : Theme.textSecondary))
            .padding(.horizontal, 13).padding(.vertical, 7)
            .background(
                active
                    ? AnyShapeStyle(Theme.accentGradient)
                    : AnyShapeStyle(hovering ? Theme.elevatedBg : Theme.cardBg),
                in: Capsule()
            )
            .overlay(Capsule().strokeBorder(active ? Theme.accentGlow.opacity(0.35) : Theme.hairline, lineWidth: 1))
        }
        .buttonStyle(D3PillPressStyle())
        .onHover { hovering = $0 }
        .animation(D3Spring.settle, value: hovering)
    }
}

private struct D3PillPressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1.0)
            .animation(D3Spring.pop, value: configuration.isPressed)
    }
}

private struct BentoPresetTile: View {
    let badge: String
    let title: String
    let subtitle: String
    let symbol: String
    let tint: Color
    let action: () -> Void
    @State private var hovering = false

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text(badge)
                        .font(.system(size: 9.5, weight: .bold))
                        .tracking(0.6)
                        .foregroundStyle(tint)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(tint.opacity(0.14), in: Capsule())
                    Spacer()
                    Image(systemName: symbol)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(tint)
                        .frame(width: 28, height: 28)
                        .background(tint.opacity(0.12), in: RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous))
                }
                Text(title)
                    .font(.system(size: 14.5, weight: .bold))
                    .foregroundStyle(Theme.textPrimary)
                Text(subtitle)
                    .font(.system(size: 11.5))
                    .foregroundStyle(Theme.textSecondary)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassPanel(cornerRadius: D3Radius.card, strong: hovering)
            .d3Magnetic(maxOffset: 3.5)
        }
        .buttonStyle(.plain)
        .onHover { hovering = $0 }
        .animation(D3Spring.settle, value: hovering)
    }
}

struct SuggestionRowStyle: ButtonStyle {
    @State private var hovering = false
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background(hovering ? Theme.accentSoft : Color.clear)
            .onHover { hovering = $0 }
    }
}


