import SwiftUI

struct FavoritesView: View {
    @EnvironmentObject var vm: VaultViewModel

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text("Favorites").font(.system(size: 22, weight: .bold, design: .rounded)).foregroundStyle(Theme.textPrimary)
                Spacer()
                Text("\(vm.state.favorites.count) saved").font(.system(size: 12, weight: .medium)).foregroundStyle(Theme.textTertiary)
            }
            .padding(24)
            Divider().overlay(Theme.hairline)

            if vm.state.favorites.isEmpty {
                VStack(spacing: 12) {
                    Image(systemName: "heart").font(.system(size: 34, weight: .light)).foregroundStyle(Theme.textTertiary)
                    Text("No favorites yet").font(.system(size: 15, weight: .semibold)).foregroundStyle(Theme.textPrimary)
                    Text("Tap the heart on any result to save it here.").font(.system(size: 12)).foregroundStyle(Theme.textSecondary)
                }.frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 220, maximum: 260), spacing: 18)], spacing: 18) {
                        ForEach(vm.state.favorites) { item in
                            ResultCard(item: item).environmentObject(vm)
                                .onTapGesture { vm.openDetail(item) }
                        }
                    }
                    .padding(24)
                }
                .sheet(item: $vm.selectedItem) { item in
                    DetailView(item: item).environmentObject(vm)
                }
            }
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject var vm: VaultViewModel

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text("Settings").font(.system(size: 22, weight: .bold, design: .rounded)).foregroundStyle(Theme.textPrimary)
                Spacer()
            }.padding(24)
            Divider().overlay(Theme.hairline)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    section("Playback") {
                        Toggle(isOn: $vm.state.settings.autoPlayBest) {
                            Text("Auto-play best stream on open").font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                        }
                        .toggleStyle(.switch).tint(Theme.accent)
                        .onChange(of: vm.state.settings.autoPlayBest) { _ in vm.persist(nil) }

                        Divider().overlay(Theme.hairline)

                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Default Player").font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                                Text("Used when clicking Play (right-click any item to choose another)")
                                    .font(.system(size: 11)).foregroundStyle(Theme.textTertiary)
                            }
                            Spacer()
                            Picker("", selection: Binding(
                                get: { vm.state.settings.preferredPlayer },
                                set: { vm.setPreferredPlayer($0) }
                            )) {
                                ForEach(PlayerEngine.allCases) { engine in
                                    Text(engine.isBuiltIn || engine.isInstalled ? engine.label : "\(engine.label) (Not Installed)")
                                        .tag(engine)
                                }
                            }
                            .labelsHidden()
                            .frame(width: 230)
                        }

                        Divider().overlay(Theme.hairline)

                        Toggle(isOn: Binding(
                            get: { vm.state.settings.enableStreamBooster },
                            set: { vm.setStreamBooster($0) }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("YouTube-style Stream Booster (6× Parallel Chunks)")
                                    .font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                                Text("Prefetches upcoming 1 MB chunks in parallel over multiple connections for faster Archive.org playback")
                                    .font(.system(size: 11)).foregroundStyle(Theme.textTertiary)
                            }
                        }
                        .toggleStyle(.switch).tint(Theme.accent)
                    }

                    section("Vault Backup & TV Device Sync (.json)") {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Compatible with VaultIndex Android TV (Jio STB & Realme 4K Stick) vaultindex_backup.json.")
                                .font(.system(size: 12))
                                .foregroundStyle(Theme.textSecondary)
                            Text("Indexed: \(vm.state.folders.count) folders (\(vm.totalFolderTracksCount) songs) · \(vm.activeBucket.tracks.count) in \"\(vm.activeBucket.name)\" · \(vm.state.favorites.count) favorites")
                                .font(.system(size: 11).monospacedDigit())
                                .foregroundStyle(Theme.textTertiary)
                        }

                        HStack(spacing: 10) {
                            Button {
                                vm.exportBackupViaPanel()
                            } label: {
                                Label("Export Full Backup (.json)", systemImage: "square.and.arrow.up")
                            }
                            .buttonStyle(AccentButtonStyle())

                            Button {
                                vm.importBackupViaPanel()
                            } label: {
                                Label("Import & Sync TV Backup (.json)", systemImage: "square.and.arrow.down")
                            }
                            .buttonStyle(AccentButtonStyle(filled: false))
                        }
                    }

                    section("Privacy & Security") {
                        privacyRow("No account — nothing to sign in to")
                        privacyRow("No servers — all data stays in Application Support on this Mac")
                        privacyRow("No device ID / fingerprint sent — only a generic User-Agent + your query")
                        privacyRow("No third-party assets — zero external requests at launch")
                        privacyRow("TLS always verified for every Archive.org request")
                    }

                    section("About") {
                        aboutRow("App", "VaultIndex for Mac")
                        aboutRow("Source", "Archive.org (Scrape + Metadata API)")
                        aboutRow("Engine", "Native SwiftUI · VLCKit + AVKit + External Players")
                        aboutRow("Data location", "~/Library/Application Support/VaultIndex/")
                    }
                }
                .padding(24)
                .frame(maxWidth: 640, alignment: .leading)
            }
        }
    }

    private func section<Content: View>(_ title: String, @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title.uppercased()).font(.system(size: 10.5, weight: .semibold)).tracking(1).foregroundStyle(Theme.textTertiary)
            VStack(alignment: .leading, spacing: 12) { content() }
                .padding(16).frame(maxWidth: .infinity, alignment: .leading).glassPanel(cornerRadius: 16)
        }
    }

    private func privacyRow(_ text: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "checkmark.shield.fill").font(.system(size: 13)).foregroundStyle(Theme.emerald)
            Text(text).font(.system(size: 12.5)).foregroundStyle(Theme.textSecondary)
            Spacer()
        }
    }

    private func aboutRow(_ k: String, _ v: String) -> some View {
        HStack {
            Text(k).font(.system(size: 12.5)).foregroundStyle(Theme.textSecondary)
            Spacer()
            Text(v).font(.system(size: 12.5, weight: .medium)).foregroundStyle(Theme.textPrimary)
        }
    }
}
