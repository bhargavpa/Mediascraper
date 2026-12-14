import SwiftUI

/// Compact brand and action logo views for table toolbars across Search, Detail, Collections, and Folders.
struct VaultLogoButton<Logo: View>: View {
    let tooltip: String
    var tint: Color = .white
    let action: () -> Void
    @ViewBuilder let label: () -> Logo
    @State private var hovering = false

    var body: some View {
        Button(action: action) {
            label()
                .frame(width: 28, height: 24)
                .background(
                    RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous)
                        .fill(hovering ? tint.opacity(0.20) : tint.opacity(0.08))
                )
                .overlay(
                    RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous)
                        .strokeBorder(hovering ? tint.opacity(0.55) : Theme.hairline, lineWidth: 1)
                )
                .contentShape(RoundedRectangle(cornerRadius: D3Radius.sm, style: .continuous))
        }
        .buttonStyle(D3LogoPressStyle())
        .onHover { hovering = $0 }
        .animation(D3Spring.settle, value: hovering)
        .help(tooltip)
    }
}

private struct D3LogoPressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.90 : 1.0)
            .animation(D3Spring.pop, value: configuration.isPressed)
    }
}

struct VaultPlayLogo: View {
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 5, style: .continuous)
                .fill(Theme.accentGradient)
                .frame(width: 22, height: 18)
            Image(systemName: "play.fill")
                .font(.system(size: 9.5, weight: .bold))
                .foregroundStyle(.white)
                .offset(x: 0.5)
        }
    }
}

struct VaultVlcConeLogo: View {
    var body: some View {
        Canvas { ctx, size in
            let w = size.width
            let h = size.height
            let orange = Color(red: 1.0, green: 0.52, blue: 0.08)
            let darkOrange = Color(red: 0.86, green: 0.36, blue: 0.0)

            // Base plate
            var base = Path()
            base.addRoundedRect(
                in: CGRect(x: w * 0.14, y: h * 0.78, width: w * 0.72, height: h * 0.16),
                cornerSize: CGSize(width: 2, height: 2)
            )
            ctx.fill(base, with: .color(darkOrange))

            // Traffic cone triangle clipped body
            var cone = Path()
            cone.move(to: CGPoint(x: w * 0.50, y: h * 0.08))
            cone.addLine(to: CGPoint(x: w * 0.74, y: h * 0.80))
            cone.addLine(to: CGPoint(x: w * 0.26, y: h * 0.80))
            cone.closeSubpath()
            ctx.fill(cone, with: .color(orange))

            // White stripes inside cone
            var stripe1 = Path()
            stripe1.move(to: CGPoint(x: w * 0.415, y: h * 0.34))
            stripe1.addLine(to: CGPoint(x: w * 0.585, y: h * 0.34))
            stripe1.addLine(to: CGPoint(x: w * 0.625, y: h * 0.46))
            stripe1.addLine(to: CGPoint(x: w * 0.375, y: h * 0.46))
            stripe1.closeSubpath()
            ctx.fill(stripe1, with: .color(.white))

            var stripe2 = Path()
            stripe2.move(to: CGPoint(x: w * 0.345, y: h * 0.57))
            stripe2.addLine(to: CGPoint(x: w * 0.655, y: h * 0.57))
            stripe2.addLine(to: CGPoint(x: w * 0.695, y: h * 0.69))
            stripe2.addLine(to: CGPoint(x: w * 0.305, y: h * 0.69))
            stripe2.closeSubpath()
            ctx.fill(stripe2, with: .color(.white))
        }
        .frame(width: 18, height: 18)
    }
}

struct VaultMpvLogo: View {
    var body: some View {
        ZStack {
            Circle()
                .fill(
                    LinearGradient(
                        colors: [Color(red: 0.55, green: 0.26, blue: 0.78), Color(red: 0.36, green: 0.15, blue: 0.58)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
                .frame(width: 18, height: 18)
            Image(systemName: "play.fill")
                .font(.system(size: 8.5, weight: .bold))
                .foregroundStyle(.white)
                .offset(x: 0.6)
        }
    }
}

struct VaultKodiLogo: View {
    var body: some View {
        Canvas { ctx, size in
            let w = size.width
            let h = size.height
            let kodiBlue = Color(red: 0.08, green: 0.68, blue: 0.90)
            var diamond = Path()
            diamond.move(to: CGPoint(x: w * 0.5, y: h * 0.08))
            diamond.addLine(to: CGPoint(x: w * 0.92, y: h * 0.5))
            diamond.addLine(to: CGPoint(x: w * 0.5, y: h * 0.92))
            diamond.addLine(to: CGPoint(x: w * 0.08, y: h * 0.5))
            diamond.closeSubpath()
            ctx.fill(diamond, with: .color(kodiBlue))

            var kLine = Path()
            kLine.move(to: CGPoint(x: w * 0.40, y: h * 0.30))
            kLine.addLine(to: CGPoint(x: w * 0.40, y: h * 0.70))
            kLine.move(to: CGPoint(x: w * 0.62, y: h * 0.32))
            kLine.addLine(to: CGPoint(x: w * 0.42, y: h * 0.50))
            kLine.addLine(to: CGPoint(x: w * 0.62, y: h * 0.68))
            ctx.stroke(kLine, with: .color(.white), lineWidth: 1.8)
        }
        .frame(width: 17, height: 17)
    }
}

struct DiscBadgePill: View {
    let text: String
    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: "opticaldisc")
                .font(.system(size: 8.5, weight: .bold))
            Text(text)
                .font(.system(size: 9.5, weight: .bold))
        }
        .foregroundStyle(Color(red: 0.52, green: 0.84, blue: 1.0))
        .padding(.horizontal, 6)
        .padding(.vertical, 2)
        .background(Color(red: 0.14, green: 0.45, blue: 0.72).opacity(0.30), in: Capsule())
    }
}

/// Reusable modal sheet to save any item, file, track list, or batch search results into any hierarchical folder.
struct FolderDestinationPickerSheet: View {
    @EnvironmentObject var vm: VaultViewModel
    let heading: String
    let subtitle: String
    let onSelectFolder: (String) -> Void
    let onDismiss: () -> Void

    @State private var newFolderName = ""
    @State private var selectedParentID: String? = nil

    private var orderedFolders: [(folder: MediaFolder, depth: Int)] {
        var out: [(MediaFolder, Int)] = []
        func visit(parentID: String?, depth: Int) {
            for f in vm.state.folders where f.parentId == parentID {
                out.append((f, depth))
                visit(parentID: f.id, depth: depth + 1)
            }
        }
        visit(parentID: nil, depth: 0)
        return out
    }

    var body: some View {
        ZStack {
            Theme.canvasGradient.ignoresSafeArea()
            VStack(spacing: 0) {
                HStack {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(heading)
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(Theme.textPrimary)
                        Text(subtitle)
                            .font(.system(size: 11.5))
                            .foregroundStyle(Theme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button(action: onDismiss) {
                        Image(systemName: "xmark")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundStyle(Theme.textSecondary)
                            .padding(8)
                            .background(.ultraThinMaterial, in: Circle())
                    }
                    .buttonStyle(.plain)
                }
                .padding(18)

                Divider().overlay(Theme.hairline)

                HStack(spacing: 8) {
                    TextField("Quick-create new folder…", text: $newFolderName)
                        .textFieldStyle(.plain)
                        .font(.system(size: 12.5))
                        .foregroundStyle(Theme.textPrimary)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .glassPanel(cornerRadius: 9)
                    Picker("", selection: $selectedParentID) {
                        Text("At Root").tag(Optional<String>.none)
                        ForEach(orderedFolders, id: \.folder.id) { entry in
                            Text(String(repeating: "  ", count: entry.depth) + entry.folder.name)
                                .tag(Optional(entry.folder.id))
                        }
                    }
                    .labelsHidden()
                    .frame(width: 150)

                    Button {
                        let clean = newFolderName.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !clean.isEmpty else { return }
                        vm.createFolder(name: clean, parentID: selectedParentID)
                        newFolderName = ""
                    } label: {
                        Label("Create", systemImage: "folder.badge.plus")
                    }
                    .buttonStyle(AccentButtonStyle())
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 12)

                Divider().overlay(Theme.hairline)

                ScrollView {
                    LazyVStack(spacing: 6) {
                        ForEach(orderedFolders, id: \.folder.id) { entry in
                            Button {
                                onSelectFolder(entry.folder.id)
                                onDismiss()
                            } label: {
                                HStack(spacing: 10) {
                                    Spacer().frame(width: CGFloat(entry.depth) * 18)
                                    Image(systemName: "folder.fill")
                                        .font(.system(size: 13))
                                        .foregroundStyle(Theme.accent)
                                    Text(entry.folder.name)
                                        .font(.system(size: 13, weight: .medium))
                                        .foregroundStyle(Theme.textPrimary)
                                    Spacer()
                                    Text("\(entry.folder.tracks.count) direct")
                                        .font(.system(size: 11).monospacedDigit())
                                        .foregroundStyle(Theme.textTertiary)
                                    Image(systemName: "plus.circle.fill")
                                        .font(.system(size: 14))
                                        .foregroundStyle(Theme.accent)
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .glassPanel(cornerRadius: 10)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(16)
                }
            }
        }
        .frame(width: 520, height: 480)
    }
}
