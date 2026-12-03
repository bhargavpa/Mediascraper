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
            HStack(spacing: 12) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(Theme.textSecondary)
                TextField("Search movies, music, books, software on Archive.org…", text: $vm.query)
                    .textFieldStyle(.plain)
                    .font(.system(size: 15))
                    .foregroundStyle(Theme.textPrimary)
                    .focused($searchFocused)
                    .onSubmit { vm.runSearch() }
                if !vm.query.isEmpty {
                    Button { vm.query = "" } label: {
                        Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.textTertiary)
                    }.buttonStyle(.plain)
                }
                Button("Search") { vm.runSearch() }
                    .buttonStyle(AccentButtonStyle())
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .glassPanel(cornerRadius: 16, strong: true)
            .contentShape(Rectangle())
            .onTapGesture { searchFocused = true }

            HStack(spacing: 10) {
                ForEach(MediaScope.allCases) { s in
                    PillToggle(label: s.label, symbol: s.symbol, active: vm.scope == s) {
                        vm.setScope(s)
                    }
                }
                Spacer()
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
            }
        }
        .padding(24)
    }

    @ViewBuilder private var content: some View {
        if vm.searching {
            loadingState
        } else if let err = vm.searchError {
            emptyState(icon: "exclamationmark.triangle", title: "Search failed", subtitle: err)
        } else if !vm.hasSearched {
            welcomeState
        } else if vm.results.isEmpty {
            emptyState(icon: "magnifyingglass", title: "No results", subtitle: "Try a different query or media scope.")
        } else {
            resultsGrid
        }
    }

    private var resultsGrid: some View {
        ScrollView {
            HStack {
                Text("\(formatCount(vm.numFound)) results")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Theme.textSecondary)
                Text("· \(vm.latencyMs) ms")
                    .font(.system(size: 11).monospacedDigit())
                    .foregroundStyle(Theme.textTertiary)
                Spacer()
            }
            .padding(.horizontal, 24).padding(.top, 16).padding(.bottom, 8)

            LazyVGrid(columns: [GridItem(.adaptive(minimum: 220, maximum: 260), spacing: 18)], spacing: 18) {
                ForEach(vm.results) { item in
                    ResultCard(item: item)
                        .environmentObject(vm)
                        .onTapGesture { vm.openDetail(item) }
                }
            }
            .padding(.horizontal, 24).padding(.bottom, 28)
        }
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

