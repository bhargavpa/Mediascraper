import SwiftUI

// MARK: - Toast Model

struct ToastNotification: Identifiable, Equatable {
    let id = UUID()
    let message: String
    let type: ToastType
    let timestamp = Date()

    static func == (lhs: ToastNotification, rhs: ToastNotification) -> Bool {
        lhs.id == rhs.id
    }

    enum ToastType: Equatable {
        case info
        case success
        case warning
        case error

        var accentColor: Color {
            switch self {
            case .info:    return Theme.sky
            case .success: return Theme.emerald
            case .warning: return Theme.amber
            case .error:   return Theme.accent
            }
        }

        var icon: String {
            switch self {
            case .info:    return "info.circle.fill"
            case .success: return "checkmark.circle.fill"
            case .warning: return "exclamationmark.triangle.fill"
            case .error:   return "xmark.circle.fill"
            }
        }
    }
}

// MARK: - Toast Stack View Manager

@MainActor
final class ToastStackManager: ObservableObject {
    @Published var toasts: [ToastNotification] = []
    @Published var isHovered = false

    private var autoHideTasks: [UUID: Task<Void, Never>] = [:]
    private let maxStored = 5

    func show(_ message: String, type: ToastNotification.ToastType = .info, duration: TimeInterval = 3.5) {
        let toast = ToastNotification(message: message, type: type)

        withAnimation(.spring(response: 0.4, dampingFraction: 0.75)) {
            toasts.insert(toast, at: 0)
            if toasts.count > maxStored {
                let removed = toasts.removeLast()
                autoHideTasks[removed.id]?.cancel()
                autoHideTasks.removeValue(forKey: removed.id)
            }
        }

        let task = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(duration * 1_000_000_000))
            guard let self else { return }
            while self.isHovered {
                try? await Task.sleep(nanoseconds: 500_000_000)
            }
            self.dismiss(toast.id)
        }
        autoHideTasks[toast.id] = task
    }

    func dismiss(_ id: UUID) {
        autoHideTasks[id]?.cancel()
        autoHideTasks.removeValue(forKey: id)
        withAnimation(.spring(response: 0.35, dampingFraction: 0.8)) {
            toasts.removeAll { $0.id == id }
        }
    }

    func dismissAll() {
        autoHideTasks.values.forEach { $0.cancel() }
        autoHideTasks.removeAll()
        withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
            toasts.removeAll()
        }
    }
}


// MARK: - Toast Stack View

struct ToastStackView: View {
    @ObservedObject var manager: ToastStackManager
    @Namespace private var namespace

    private let maxVisible = 3
    private let baseWidth: CGFloat = 420

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.clear
                .frame(width: baseWidth, height: manager.toasts.isEmpty ? 0 : 120)
                .allowsHitTesting(manager.toasts.count > 1)

            VStack(spacing: manager.isHovered ? 8 : 0) {
                ForEach(Array(visibleToasts.enumerated()), id: \.element.id) { index, toast in
                    let isPeeking = !manager.isHovered && index > 0

                    ToastCard(
                        toast: toast,
                        index: index,
                        isPeeking: isPeeking,
                        onDismiss: { manager.dismiss(toast.id) }
                    )
                    .zIndex(Double(visibleToasts.count - index))
                    .scaleEffect(isPeeking ? 1.0 - CGFloat(index) * 0.04 : 1.0)
                    .opacity(isPeeking ? 1.0 - CGFloat(index) * 0.15 : 1.0)
                    .offset(y: isPeeking ? CGFloat(index) * 6 : 0)
                    .transition(.asymmetric(
                        insertion: .move(edge: .bottom)
                            .combined(with: .opacity)
                            .combined(with: .scale(scale: 0.92, anchor: .bottom)),
                        removal: .move(edge: .trailing)
                            .combined(with: .opacity)
                    ))
                }
            }
            .frame(width: baseWidth)
        }
        .onHover { hovering in
            withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) {
                manager.isHovered = hovering
            }
        }
        .overlay(alignment: .topTrailing) {
            if manager.toasts.count > maxVisible {
                Text("+\(manager.toasts.count - maxVisible)")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(Theme.accent, in: Capsule())
                    .transition(.scale.combined(with: .opacity))
                    .offset(x: -8, y: -4)
            }
        }
    }

    private var visibleToasts: [ToastNotification] {
        Array(manager.toasts.prefix(maxVisible))
    }
}

// MARK: - Individual Toast Card

struct ToastCard: View {
    let toast: ToastNotification
    let index: Int
    let isPeeking: Bool
    let onDismiss: () -> Void

    @State private var dragOffset: CGFloat = 0
    @State private var isDragging = false
    @State private var isHovered = false

    private let dismissThreshold: CGFloat = 100

    var body: some View {
        HStack(spacing: 12) {
            // Accent icon pill
            ZStack {
                Circle()
                    .fill(
                        LinearGradient(
                            colors: [
                                toast.type.accentColor.opacity(0.9),
                                toast.type.accentColor.opacity(0.65)
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
                    .frame(width: 30, height: 30)

                Image(systemName: toast.type.icon)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(.white)
            }
            .shadow(color: toast.type.accentColor.opacity(0.35), radius: 8, x: 0, y: 3)

            // Message + relative time
            VStack(alignment: .leading, spacing: 2) {
                Text(toast.message)
                    .font(.system(size: 12.5, weight: .medium))
                    .foregroundStyle(Theme.textPrimary)
                    .lineLimit(isPeeking ? 1 : 2)
                    .multilineTextAlignment(.leading)

                if !isPeeking {
                    TimelineView(.periodic(from: .now, by: 10)) { _ in
                        Text(relativeTime(from: toast.timestamp))
                            .font(.system(size: 10, weight: .regular))
                            .foregroundStyle(Theme.textTertiary)
                    }
                    .transition(.opacity.combined(with: .scale(scale: 0.8, anchor: .leading)))
                }
            }

            Spacer(minLength: 0)

            // X button on hover
            if isHovered && !isPeeking {
                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundStyle(Theme.textSecondary)
                        .frame(width: 20, height: 20)
                        .background(Theme.hairline, in: Circle())
                }
                .buttonStyle(.plain)
                .transition(.scale(scale: 0.6).combined(with: .opacity))
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 11)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassPanel(cornerRadius: 14, strong: true)
        // Accent colored edge glow
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(
                    LinearGradient(
                        colors: [
                            toast.type.accentColor.opacity(isHovered ? 0.55 : 0.25),
                            toast.type.accentColor.opacity(0.08)
                        ],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    lineWidth: 1.2
                )
                .allowsHitTesting(false)
        )
        // Swipe interaction
        .offset(x: dragOffset)
        .rotationEffect(.degrees(dragOffset / 55), anchor: .bottom)
        .opacity(swipeOpacity)
        .onHover { hovering in
            withAnimation(.easeInOut(duration: 0.2)) {
                isHovered = hovering
            }
        }
        .gesture(swipeToDismiss)
        .animation(.spring(response: 0.35, dampingFraction: 0.75), value: isPeeking)
        .animation(.spring(response: 0.3, dampingFraction: 0.8), value: isHovered)
    }

    private var swipeOpacity: Double {
        let progress = min(abs(dragOffset) / 300, 1.0)
        return 1.0 - progress * 0.4
    }

    private var swipeToDismiss: some Gesture {
        DragGesture(minimumDistance: 8)
            .onChanged { value in
                isDragging = true
                let raw = value.translation.width
                if abs(raw) > dismissThreshold {
                    let excess = abs(raw) - dismissThreshold
                    let sign: CGFloat = raw > 0 ? 1 : -1
                    dragOffset = sign * (dismissThreshold + excess * 0.3)
                } else {
                    dragOffset = raw
                }
            }
            .onEnded { value in
                isDragging = false
                if abs(value.translation.width) > dismissThreshold ||
                   abs(value.predictedEndTranslation.width) > dismissThreshold * 1.5 {
                    let direction: CGFloat = dragOffset > 0 ? 1 : -1
                    withAnimation(.spring(response: 0.25, dampingFraction: 0.7)) {
                        dragOffset = direction * 600
                    }
                    Task {
                        try? await Task.sleep(nanoseconds: 120_000_000)
                        onDismiss()
                    }
                } else {
                    withAnimation(.spring(response: 0.4, dampingFraction: 0.6)) {
                        dragOffset = 0
                    }
                }
            }
    }

    private func relativeTime(from date: Date) -> String {
        let seconds = Int(Date().timeIntervalSince(date))
        if seconds < 5  { return "just now" }
        if seconds < 60 { return "\(seconds)s ago" }
        let minutes = seconds / 60
        if minutes < 60 { return "\(minutes)m ago" }
        return "\(minutes / 60)h ago"
    }
}

