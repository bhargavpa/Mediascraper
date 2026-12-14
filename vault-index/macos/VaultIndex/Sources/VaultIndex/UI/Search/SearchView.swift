import SwiftUI

struct SearchView: View {
    @EnvironmentObject var vm: VaultViewModel
    @FocusState private var searchFocused: Bool

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.hairline)
            content
        }
        .sheet(item: $vm.selectedItem) { item in
            DetailView(item: item).environmentObject(vm)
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
                              text: Binding(get: { vm.query }, set: { vm.onQueryChanged($0) }))
                        .textFieldStyle(.plain)
                        .font(.system(size: 15))
                        .foregroundStyle(Theme.textPrimary)
                        .focused($searchFocused)
                        .onSubmit { vm.runSearch() }
                    if !vm.query.isEmpty {
                        Button { vm.query = ""; vm.suggestions = []; vm.showSuggestions = false } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.textTertiary)
                        }.buttonStyle(.plain)
                    }
                    Button("Search") { vm.runSearch() }
                        .buttonStyle(AccentButtonStyle())
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
            }
            .glassPanel(cornerRadius: 16, strong: true)
            .contentShape(Rectangle())
            .onTapGesture { searchFocused = true }
            .overlay(alignment: .topLeading) {
                if vm.showSuggestions && searchFocused {
                    suggestionsDropdown.offset(y: 54)
                }
            }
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
                    withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) { vm.setViewMode(mode) }
                } label: {
                    Image(systemName: mode.symbol)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(vm.viewMode == mode ? Color.white : Theme.textSecondary)
                        .frame(width: 30, height: 26)
                        .background(vm.viewMode == mode ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Color.clear),
                                    in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                        .contentShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                }
                .buttonStyle(.plain)
                .help(mode.label)
            }
        }
        .padding(3)
        .glassPanel(cornerRadius: 11)
    }

    private var suggestionsDropdown: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(vm.suggestions.enumerated()), id: \.offset) { _, s in
                Button {
                    vm.chooseSuggestion(s)
                    searchFocused = false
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
            ProgressView().controlSize(.large)
            Text("Searching Archive.org…")
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(Theme.textSecondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var welcomeState: some View {
        VStack(spacing: 20) {
            ZStack {
                Circle().fill(Theme.accentSoft).frame(width: 96, height: 96)
                Image(systemName: "sparkles.tv")
                    .font(.system(size: 40, weight: .light))
                    .foregroundStyle(Theme.accentGradient)
            }
            VStack(spacing: 6) {
                Text("Search the Internet Archive")
                    .font(.system(size: 20, weight: .bold, design: .rounded))
                    .foregroundStyle(Theme.textPrimary)
                Text("Millions of free movies, lossless music, books and software.")
                    .font(.system(size: 13))
                    .foregroundStyle(Theme.textSecondary)
            }
            if !vm.state.recentSearches.isEmpty { recentChips }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var recentChips: some View {
        VStack(spacing: 10) {
            Text("RECENT").font(.system(size: 10, weight: .semibold)).tracking(1).foregroundStyle(Theme.textTertiary)
            FlowRow(spacing: 8) {
                ForEach(vm.state.recentSearches.prefix(8), id: \.self) { q in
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
        .frame(maxWidth: 560)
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
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let symbol { Image(systemName: symbol).font(.system(size: 11, weight: .semibold)) }
                Text(label).font(.system(size: 12, weight: .semibold))
            }
            .foregroundStyle(active ? Color.white : Theme.textSecondary)
            .padding(.horizontal, 13).padding(.vertical, 7)
            .background(active ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Color.white.opacity(0.05)), in: Capsule())
            .overlay(Capsule().strokeBorder(active ? Color.clear : Theme.hairline, lineWidth: 1))
        }
        .buttonStyle(.plain)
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


