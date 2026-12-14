import SwiftUI
import AppKit

@MainActor
final class PlayerWindowController: NSObject, ObservableObject, NSWindowDelegate {
    private var window: NSWindow?
    private weak var vm: VaultViewModel?
    private var isClosingFromVM = false

    func sync(url: URL?, title: String, vm: VaultViewModel) {
        self.vm = vm
        if url != nil {
            if window == nil {
                let w = NSWindow(
                    contentRect: NSRect(x: 0, y: 0, width: 1080, height: 660),
                    styleMask: [.titled, .closable, .miniaturizable, .resizable, .fullSizeContentView],
                    backing: .buffered,
                    defer: false
                )
                w.titlebarAppearsTransparent = true
                w.titleVisibility = .hidden
                w.backgroundColor = .black
                w.isReleasedWhenClosed = false
                w.collectionBehavior = [.fullScreenPrimary]
                w.minSize = NSSize(width: 780, height: 500)
                w.delegate = self
                w.contentView = NSHostingView(rootView: PlayerOverlay().environmentObject(vm))
                w.center()
                self.window = w
            }
            window?.title = title
            window?.makeKeyAndOrderFront(nil)
            NSApp.activate(ignoringOtherApps: true)
        } else if let w = window {
            isClosingFromVM = true
            w.close()
            isClosingFromVM = false
        }
    }

    func windowWillClose(_ notification: Notification) {
        if !isClosingFromVM {
            vm?.stopPlayback()
        }
    }
}

@main
struct VaultIndexApp: App {
    @StateObject private var vm = VaultViewModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(vm)
                .frame(minWidth: 1040, minHeight: 680)
                .preferredColorScheme(vm.appTheme == .dark ? .dark : .light)
        }
        .windowStyle(.hiddenTitleBar)
        .windowToolbarStyle(.unifiedCompact)
        .defaultSize(width: 1280, height: 820)
    }
}

struct RootView: View {
    @EnvironmentObject var vm: VaultViewModel
    @StateObject private var playerWindow = PlayerWindowController()

    var body: some View {
        ZStack {
            Theme.canvasGradient.ignoresSafeArea()
            // Ambient accent glow blobs for depth (decorative — must not block clicks)
            RadialGradient(colors: [Theme.accent.opacity(0.18), .clear], center: .topLeading, startRadius: 2, endRadius: 520)
                .ignoresSafeArea()
                .blendMode(.screen)
                .allowsHitTesting(false)
            RadialGradient(colors: [Theme.sky.opacity(0.10), .clear], center: .bottomTrailing, startRadius: 2, endRadius: 600)
                .ignoresSafeArea()
                .blendMode(.screen)
                .allowsHitTesting(false)

            HStack(spacing: 0) {
                SidebarView()
                    .frame(width: 236)
                ContentHost()
                    .sheet(item: Binding(
                        get: { vm.selectedItem == nil ? vm.inspectedMediaInfo : nil },
                        set: { if $0 == nil { vm.inspectedMediaInfo = nil } }
                    )) { info in
                        MediaInfoSheet(info: info) {
                            vm.inspectedMediaInfo = nil
                        }
                        .environmentObject(vm)
                    }
            }
        }
        .onChange(of: vm.nowPlayingURL) { url in
            playerWindow.sync(url: url, title: vm.nowPlayingTitle, vm: vm)
        }
        .onChange(of: vm.nowPlayingTitle) { title in
            if vm.nowPlayingURL != nil {
                playerWindow.sync(url: vm.nowPlayingURL, title: title, vm: vm)
            }
        }
        .animation(.easeInOut(duration: 0.35), value: vm.appTheme)
        .overlay(alignment: .bottom) {
            ToastStackView(manager: vm.toastManager)
                .padding(.bottom, 20)
        }
    }
}

struct ContentHost: View {
    @EnvironmentObject var vm: VaultViewModel
    var body: some View {
        ZStack {
            switch vm.nav {
            case .search: SearchView()
            case .collections: CollectionsView()
            case .folders: FoldersView()
            case .downloads: DownloadsView()
            case .favorites: FavoritesView()
            case .settings: SettingsView()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .sheet(item: $vm.folderPickerItem) { item in
            FolderDestinationPickerSheet(
                heading: "Add to Folder",
                subtitle: item.title,
                onSelectFolder: { folderID in
                    vm.addBestItemToFolder(item, folderID: folderID, allFiles: false)
                },
                onDismiss: { vm.folderPickerItem = nil }
            )
            .environmentObject(vm)
        }
        .sheet(isPresented: Binding(
            get: { vm.folderPickerFile != nil },
            set: { if !$0 { vm.folderPickerFile = nil } }
        )) {
            if let pair = vm.folderPickerFile {
                FolderDestinationPickerSheet(
                    heading: "Add File to Folder",
                    subtitle: pair.file.name.components(separatedBy: "/").last ?? pair.file.name,
                    onSelectFolder: { folderID in
                        let t = BucketTrack(
                            id: "t_\(UUID().uuidString)",
                            title: pair.file.title.isEmpty ? "\(pair.item.title) — \(pair.file.name)" : "\(pair.item.title) — \(pair.file.title)",
                            url: pair.file.downloadURL,
                            durationSec: pair.file.durationSec,
                            format: pair.file.format,
                            category: pair.file.category,
                            source: pair.file.source,
                            identifier: pair.item.identifier,
                            logoURL: pair.item.thumbnailURL?.absoluteString ?? "",
                            subtitleURLs: ArchiveRepository.pickSubtitleURLs(vm.itemFiles)
                        )
                        vm.addTracks([t], toFolder: folderID)
                    },
                    onDismiss: { vm.folderPickerFile = nil }
                )
                .environmentObject(vm)
            }
        }
        .sheet(isPresented: Binding(
            get: { vm.folderPickerTracks != nil },
            set: { if !$0 { vm.folderPickerTracks = nil } }
        )) {
            if let bundle = vm.folderPickerTracks {
                FolderDestinationPickerSheet(
                    heading: "Add Streams to Folder",
                    subtitle: "\(bundle.title) (\(bundle.tracks.count) item(s))",
                    onSelectFolder: { folderID in
                        vm.addTracks(bundle.tracks, toFolder: folderID)
                    },
                    onDismiss: { vm.folderPickerTracks = nil }
                )
                .environmentObject(vm)
            }
        }
        .sheet(isPresented: $vm.showBatchFolderPicker) {
            FolderDestinationPickerSheet(
                heading: "Add All Filtered Results to Folder",
                subtitle: "\(vm.filteredResults.count) results will resolve best stream & save into chosen folder",
                onSelectFolder: { folderID in
                    vm.addAllFilteredResultsToFolder(folderID: folderID)
                },
                onDismiss: { vm.showBatchFolderPicker = false }
            )
            .environmentObject(vm)
        }
    }
}

// StatusToast has been replaced by ToastStackView (see Design/ToastStack.swift)
