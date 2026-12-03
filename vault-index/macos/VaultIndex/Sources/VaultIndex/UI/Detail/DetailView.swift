import SwiftUI

struct DetailView: View {
    @EnvironmentObject var vm: VaultViewModel
    let item: ArchiveItem

    private var filteredFiles: [ArchiveFile] {
        guard let cat = vm.fileCategoryFilter else { return vm.itemFiles }
        return vm.itemFiles.filter { $0.category == cat }
    }

    private var categories: [FileCategory] {
        Array(Set(vm.itemFiles.map { $0.category })).sorted { $0.rawValue < $1.rawValue }
    }

    var body: some View {
        ZStack {
            Theme.canvasGradient.ignoresSafeArea()
            VStack(spacing: 0) {
                headerBar
                Divider().overlay(Theme.hairline)
                body(for: item)
            }
        }
        .frame(width: 720, height: 620)
    }

    private var headerBar: some View {
        HStack(spacing: 14) {
            AsyncImage(url: item.thumbnailURL) { phase in
                if case .success(let img) = phase {
                    img.resizable().aspectRatio(contentMode: .fill)
                } else {
                    Theme.accentSoft
                }
            }
            .frame(width: 64, height: 64)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

            VStack(alignment: .leading, spacing: 3) {
                Text(item.title).font(.system(size: 17, weight: .bold)).foregroundStyle(Theme.textPrimary).lineLimit(2)
                if !item.creator.isEmpty {
                    Text(item.creator).font(.system(size: 12)).foregroundStyle(Theme.textSecondary).lineLimit(1)
                }
            }
            Spacer()
            Button { vm.closeDetail() } label: {
                Image(systemName: "xmark").font(.system(size: 13, weight: .bold))
                    .foregroundStyle(Theme.textSecondary).padding(9)
                    .background(.ultraThinMaterial, in: Circle())
            }.buttonStyle(.plain)
        }
        .padding(20)
    }

    @ViewBuilder private func body(for item: ArchiveItem) -> some View {
        if vm.loadingFiles {
            VStack(spacing: 14) { ProgressView(); Text("Loading files…").font(.system(size: 12)).foregroundStyle(Theme.textSecondary) }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let err = vm.filesError {
            Text(err).foregroundStyle(Theme.textSecondary).frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            VStack(spacing: 0) {
                actionBar
                categoryFilter
                fileList
            }
        }
    }

    private var actionBar: some View {
        HStack(spacing: 10) {
            Button {
                vm.playBest(item)
            } label: { Label("Play Best Stream", systemImage: "play.fill") }
                .buttonStyle(AccentButtonStyle())
            Button {
                vm.addBestToCollection(item)
            } label: { Label("Add Best to Collection", systemImage: "plus") }
                .buttonStyle(AccentButtonStyle(filled: false))
            Spacer()
            Text("\(vm.itemFiles.count) files")
                .font(.system(size: 11, weight: .medium)).foregroundStyle(Theme.textTertiary)
        }
        .padding(.horizontal, 20).padding(.vertical, 14)
    }

    private var categoryFilter: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                PillToggle(label: "All", active: vm.fileCategoryFilter == nil) { vm.fileCategoryFilter = nil }
                ForEach(categories) { cat in
                    PillToggle(label: cat.label, symbol: cat.symbol, active: vm.fileCategoryFilter == cat) {
                        vm.fileCategoryFilter = cat
                    }
                }
            }
            .padding(.horizontal, 20)
        }
        .padding(.bottom, 10)
    }

    private var fileList: some View {
        ScrollView {
            LazyVStack(spacing: 8) {
                ForEach(filteredFiles) { file in
                    FileRow(file: file, item: item).environmentObject(vm)
                }
            }
            .padding(.horizontal, 20).padding(.bottom, 20)
        }
    }
}

struct FileRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let file: ArchiveFile
    let item: ArchiveItem
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: file.category.symbol)
                .font(.system(size: 14)).foregroundStyle(Theme.accent).frame(width: 24)
            VStack(alignment: .leading, spacing: 2) {
                Text(file.name.components(separatedBy: "/").last ?? file.name)
                    .font(.system(size: 12.5, weight: .medium)).foregroundStyle(Theme.textPrimary).lineLimit(1)
                HStack(spacing: 8) {
                    Text(file.format).font(.system(size: 10.5))
                    if file.sizeBytes > 0 { Text(formatBytes(file.sizeBytes)).font(.system(size: 10.5).monospacedDigit()) }
                    if file.width > 0 { Text("\(file.width)×\(file.height)").font(.system(size: 10.5).monospacedDigit()) }
                }.foregroundStyle(Theme.textTertiary)
            }
            Spacer()
            if file.category == .video || file.category == .audio {
                Button { vm.playFile(file, itemTitle: item.title) } label: {
                    Image(systemName: "play.circle.fill").font(.system(size: 20)).foregroundStyle(Theme.accent)
                }.buttonStyle(.plain)
                Button { vm.addFileToCollection(file, item: item) } label: {
                    Image(systemName: "plus.circle").font(.system(size: 18)).foregroundStyle(Theme.textSecondary)
                }.buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 10)
        .glassPanel(cornerRadius: 12, strong: hovering)
        .onHover { hovering = $0 }
    }
}
