import SwiftUI

struct CollectionsView: View {
    @EnvironmentObject var vm: VaultViewModel
    @State private var newName = ""
    @State private var importURL = ""

    var body: some View {
        VStack(spacing: 0) {
            header
            Divider().overlay(Theme.hairline)
            tracks
        }
    }

    private var header: some View {
        VStack(spacing: 16) {
            HStack {
                Text("Collections").font(.system(size: 22, weight: .bold, design: .rounded)).foregroundStyle(Theme.textPrimary)
                Spacer()
                Button { vm.exportActiveBucket() } label: { Label("Export M3U8", systemImage: "square.and.arrow.up") }
                    .buttonStyle(AccentButtonStyle(filled: false))
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(vm.state.buckets) { b in
                        PillToggle(label: "\(b.name) · \(b.tracks.count)", symbol: "square.stack.3d.up", active: b.id == vm.state.activeBucketID) {
                            vm.selectBucket(b.id)
                        }
                    }
                }
            }

            HStack(spacing: 10) {
                TextField("New collection name…", text: $newName)
                    .textFieldStyle(.plain).font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                    .padding(.horizontal, 12).padding(.vertical, 8).glassPanel(cornerRadius: 10)
                    .onSubmit { vm.createBucket(newName); newName = "" }
                Button { vm.createBucket(newName); newName = "" } label: { Label("Create", systemImage: "plus") }
                    .buttonStyle(AccentButtonStyle())
            }

            HStack(spacing: 10) {
                TextField("Import M3U/M3U8 URL…", text: $importURL)
                    .textFieldStyle(.plain).font(.system(size: 13)).foregroundStyle(Theme.textPrimary)
                    .padding(.horizontal, 12).padding(.vertical, 8).glassPanel(cornerRadius: 10)
                    .onSubmit { vm.importM3u(importURL); importURL = "" }
                Button { vm.importM3u(importURL); importURL = "" } label: { Label("Import", systemImage: "arrow.down.doc") }
                    .buttonStyle(AccentButtonStyle(filled: false))
            }
        }
        .padding(24)
    }

    @ViewBuilder private var tracks: some View {
        if vm.activeBucket.tracks.isEmpty {
            VStack(spacing: 12) {
                Image(systemName: "tray").font(.system(size: 34, weight: .light)).foregroundStyle(Theme.textTertiary)
                Text("No streams yet").font(.system(size: 15, weight: .semibold)).foregroundStyle(Theme.textPrimary)
                Text("Add streams from Search, or import an M3U8 playlist.").font(.system(size: 12)).foregroundStyle(Theme.textSecondary)
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVStack(spacing: 8) {
                    ForEach(Array(vm.activeBucket.tracks.enumerated()), id: \.element.id) { idx, track in
                        TrackRow(index: idx, track: track).environmentObject(vm)
                    }
                }
                .padding(20)
            }
        }
    }
}

struct TrackRow: View {
    @EnvironmentObject var vm: VaultViewModel
    let index: Int
    let track: BucketTrack
    @State private var hovering = false

    var body: some View {
        HStack(spacing: 12) {
            Text("\(index + 1)").font(.system(size: 11, weight: .bold).monospacedDigit())
                .foregroundStyle(Theme.textTertiary).frame(width: 22)
            Image(systemName: track.category.symbol).font(.system(size: 13)).foregroundStyle(Theme.accent)
            Text(track.title).font(.system(size: 12.5, weight: .medium)).foregroundStyle(Theme.textPrimary).lineLimit(1)
            Spacer()
            Text(track.format).font(.system(size: 10.5)).foregroundStyle(Theme.textTertiary)
            Button { vm.playTrack(track) } label: {
                Image(systemName: "play.circle.fill").font(.system(size: 19)).foregroundStyle(Theme.accent)
            }.buttonStyle(.plain)
            Button { vm.removeTrack(track.id) } label: {
                Image(systemName: "trash").font(.system(size: 13)).foregroundStyle(Theme.textSecondary)
            }.buttonStyle(.plain)
        }
        .padding(.horizontal, 14).padding(.vertical, 10)
        .glassPanel(cornerRadius: 12, strong: hovering)
        .onHover { hovering = $0 }
    }
}
