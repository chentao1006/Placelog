import SwiftUI
import MapKit
import SwiftData

struct MomentSettings: View {
    @AppStorage("momentHistory") private var history = true
    @AppStorage("momentForecast") private var forecast = true
    @AppStorage("momentDay") private var selection = MemoryDay.automatic
    @AppStorage("momentCustom") private var custom = Date.distantPast.timeIntervalSince1970
    private var yesterday: Date { Calendar.current.date(byAdding: .day, value: -1, to: Date()) ?? Date() }

    var body: some View {
        Form {
            Section {
                Toggle("显示过去的自己", isOn: $history)
                if history {
                    Picker("历史日期", selection: $selection) {
                        ForEach(MemoryDay.allCases, id: \.self) { Text(LocalizedStringKey($0.rawValue)).tag($0) }
                    }
                    if selection == .custom {
                        DatePicker("指定日期", selection: Binding(
                            get: { custom == Date.distantPast.timeIntervalSince1970 ? yesterday : min(yesterday, Date(timeIntervalSince1970: custom)) },
                            set: { custom = $0.timeIntervalSince1970 }
                        ), in: ...yesterday, displayedComponents: .date)
                    }
                }
            } footer: {
                Text("按设备当前时区回看同一时刻。没有对应记录时隐藏。")
            }
            Section {
                Toggle("显示未来预测", isOn: $forecast)
            } footer: {
                Text("在设备上分析相似日期的足迹。预测仅供参考，不会自动创建行程或足迹。")
            }
        }.navigationTitle("过去与未来")
    }
}

@Observable final class MomentPresentation {
    let reader = TimelineMomentReader()
    var targets: [MomentTarget] = []
    var prediction: MomentTarget?
    var history: TimelineDestination?
    var photo: String?

    func show(_ target: MomentTarget) {
        if target.future {
            prediction = target
        } else if target.footprintID == nil, let asset = target.photos.first {
            photo = asset
        } else {
            history = TimelineDestination(date: target.date, footprintID: target.footprintID)
        }
    }

    var destination: TimelineDestination?
    var hidden = Set<MomentTarget.ID>()
    var sheetHeight: CGFloat = 0
    var cameraRevision = 0
    var revision = 0
    var focus: MomentTarget?
    var columns = false
}

private struct MomentMapKey: EnvironmentKey {
    static let defaultValue: MomentPresentation? = nil
}

extension EnvironmentValues {
    var momentMap: MomentPresentation? {
        get { self[MomentMapKey.self] }
        set { self[MomentMapKey.self] = newValue }
    }
}

extension MomentTarget {
    var tint: Color {
        future ? Color(red: 0.27, green: 0.60, blue: 0.43) : Color(red: 0.58, green: 0.46, blue: 0.73)
    }
}

struct MomentRows: View {
    let state: MomentPresentation
    @State private var expanded = false

    var body: some View {
        ForEach(state.targets) { target in
            if expanded || !target.additional { row(target) }
            if target.remaining > 0 {
                Button {
                    withAnimation(.easeInOut) { expanded.toggle() }
                } label: {
                    HStack {
                        Text(expanded ? String(localized: "收起后续") : String(localized: "查看后续 \(String(describing: target.remaining)) 条"))
                        Image(systemName: expanded ? "chevron.up" : "chevron.down")
                    }
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .padding(.leading, 54)
                    .frame(minHeight: 44)
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func row(_ target: MomentTarget) -> some View {
        Button { state.show(target) } label: {
            HStack(spacing: 0) {
                Image(systemName: target.future ? "circle" : "circle.fill")
                    .font(.caption).frame(width: 54)
                Text(target.title)
                Text(target.future ? String(localized: "　到达 \(String(describing: target.name))") : "　\(target.name)")
                    .foregroundStyle(.secondary).lineLimit(1)
                Spacer()
                Image(systemName: "chevron.right").font(.caption2)
            }
            .font(.subheadline)
            .foregroundStyle(target.tint)
            .padding(.trailing).frame(minHeight: 44).contentShape(Rectangle())
        }.buttonStyle(.plain)
        .contextMenu {
            if !target.future {
                Button("查看当天时间线") { state.history = TimelineDestination(date: target.date) }
                if !target.visits.isEmpty {
                    Menu("其他到访") {
                        ForEach(target.visits) { row in
                            Button(row.date.formatted(date: .abbreviated, time: .shortened)) {
                                state.history = TimelineDestination(date: row.date, footprintID: row.id)
                            }
                        }
                    }
                }
            }
            Button("本次浏览隐藏") { state.hidden.insert(target.id) }
        }
    }
}

struct MomentSheet: ViewModifier {
    @Bindable var state: MomentPresentation
    let trips: ModelContainer?
    let open: (TimelineDestination) -> Void
    @State private var planning = false

    func body(content: Content) -> some View {
        content
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { state.sheetHeight = $0 }
            .sheet(item: $state.prediction, onDismiss: {
                if let destination = state.destination {
                    state.destination = nil
                    open(destination)
                }
            }) { target in
                NavigationStack {
                    List {
                        Section {
                            Text(target.name).font(.headline)
                            Text(target.date.formatted(date: .long, time: .shortened))
                            Text(target.detail).foregroundStyle(.secondary)
                            if trips != nil {
                                Button("加入新计划…") { planning = true }
                            }
                        }
                        if !target.visits.isEmpty {
                            Section(target.isNextStop ? String(localized: "相似日的下一站") : String(localized: "相似时段的到访")) {
                                ForEach(target.visits) { row in
                                    Button { visit(row.date, row.id) } label: {
                                        LabeledContent(row.name, value: row.date.formatted(date: .abbreviated, time: .shortened))
                                    }
                                }
                            }
                        }
                        Button("本次浏览隐藏") {
                            state.hidden.insert(target.id)
                            state.prediction = nil
                        }
                    }
                    .navigationTitle(target.title)
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { state.prediction = nil } } }
                }
                .presentationDetents([.medium, .large])
                .sheet(isPresented: $planning) {
                    if let trips {
                        PlanTripCreateView(prediction: target) { _ in
                            state.revision &+= 1
                            state.prediction = nil
                        }.modelContainer(trips)
                    }
                }
            }
    }

    private func visit(_ date: Date, _ id: UUID?) {
        state.destination = TimelineDestination(date: date, footprintID: id)
        state.prediction = nil
    }
}

private struct MomentLayout: Equatable, Sendable {
    let size: CGSize
    let top: CGFloat
    let bottom: CGFloat
    let leading: CGFloat
    let trailing: CGFloat
    let past: CGPoint?
    let future: CGPoint?

    struct Pin: Identifiable, Sendable {
        let id: Bool
        var center: CGPoint
        let angle: Double?
    }

    nonisolated func pins(previous: [Pin]) async -> [Pin] {
        let bounds = CGRect(x: leading + 24, y: top + 24, width: size.width - leading - trailing - 48,
                            height: size.height - top - bottom - 48)
        guard bounds.size.width > 44, bounds.size.height > 44 else { return [] }
        var result: [Pin] = []
        for (id, point) in [(false, past), (true, future)] {
            guard let point, point.x.isFinite, point.y.isFinite else { continue }
            let wasArrow = previous.first(where: { $0.id == id })?.angle != nil
            let margin: CGFloat = wasArrow ? 4 : -4
            let dx = point.x - bounds.midX, dy = point.y - bounds.midY
            let scale = max(abs(dx) / (bounds.width / 2), abs(dy) / (bounds.height / 2), 1)
            let outside = !bounds.insetBy(dx: margin, dy: margin).contains(point)
            var center = outside ? CGPoint(x: bounds.midX + dx / scale, y: bounds.midY + dy / scale) : point
            // Reserve the MapKit control stack and the collapsed memory control.
            let right = center.x > bounds.maxX - 56 && center.y < bounds.minY + 132
            let left = center.x < bounds.minX + 56 && center.y < bounds.minY + 52
            if right || left { center.x = right ? bounds.maxX - 56 : bounds.minX + 56 }
            let arrow = outside || right || left
            if let first = result.first, hypot(center.x - first.center.x, center.y - first.center.y) < 44 {
                if arrow || first.angle != nil {
                    let index = arrow ? 1 : 0
                    var shifted = arrow ? center : first.center
                    if abs(shifted.y - bounds.midY) > bounds.height / 2 - 10 {
                        shifted.x += shifted.x > bounds.midX ? -44 : 44
                    } else {
                        shifted.y += shifted.y > bounds.midY ? -44 : 44
                    }
                    if index == 1 { center = shifted } else { result[0].center = shifted }
                }
            }
            result.append(Pin(id: id, center: center, angle: arrow ? atan2(dy, dx) : nil))
        }
        return result
    }
}

struct MomentMapOverlay: View {
    let state: MomentPresentation
    let proxy: MapProxy
    let window: UIEdgeInsets
    @Environment(\.duoVerticalBarEdge) private var verticalBarEdge
    @State private var pins: [MomentLayout.Pin] = []

    var body: some View {
        GeometryReader { geometry in
            let _ = state.cameraRevision
            let safe = geometry.safeAreaInsets
            let targets = state.targets
            let forecast = targets.first(where: \.future)
            let past = targets.first(where: { !$0.future })
            let bar = verticalBarEdge == nil ? nativeTabBarHeight : 0
            let bottom = max(window.bottom, safe.bottom)
            let layout = MomentLayout(size: geometry.size, top: max(window.top, safe.top),
                                      bottom: state.columns ? bottom : state.sheetHeight + bar + bottom,
                                      leading: max(window.left, safe.leading), trailing: max(window.right, safe.trailing),
                                      past: past.flatMap { proxy.convert($0.coordinate, to: .local) },
                                      future: forecast.flatMap { proxy.convert($0.coordinate, to: .local) })
            ZStack(alignment: .topLeading) {
                ForEach(pins) { pin in
                    if let target = pin.id ? forecast : past {
                        Button {
                            if pin.angle != nil && target.footprintID == nil { state.focus = target }
                            else { state.show(target) }
                        } label: {
                            Group {
                                if let angle = pin.angle {
                                    Image(systemName: "arrowtriangle.right.fill")
                                        .font(.system(size: 15)).rotationEffect(.radians(angle))
                                } else if target.future {
                                    ForecastMapMarker(tint: target.tint)
                                } else {
                                    Circle().fill(target.tint.opacity(0.18)).frame(width: 26, height: 26)
                                        .overlay {
                                            Circle().fill(target.tint)
                                                .stroke(target.tint, lineWidth: 2).frame(width: 11, height: 11)
                                        }
                                }
                            }
                            .foregroundStyle(target.tint)
                            .shadow(color: .white.opacity(target.future ? 0 : 0.9), radius: 2)
                            .frame(width: 44, height: 44).contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("\(target.title) · \(target.name)")
                        .animation(.easeOut(duration: 0.15), value: pin.angle == nil)
                        .position(pin.center)
                    }
                }
            }
            .frame(width: geometry.size.width, height: geometry.size.height)
            .task(id: layout) {
                let updated = await layout.pins(previous: pins)
                if !Task.isCancelled { pins = updated }
            }
        }
    }
}

/// Keep forecast markers compact and distinct from observed footprints.
private struct ForecastMapMarker: View {
    let tint: Color

    var body: some View {
        Circle()
            .fill(tint.opacity(0.20))
            .overlay {
                Circle()
                    .stroke(tint.opacity(0.75), style: StrokeStyle(lineWidth: 1.5, lineCap: .round, dash: [3, 3]))
            }
            .frame(width: 16, height: 16)
    }
}
