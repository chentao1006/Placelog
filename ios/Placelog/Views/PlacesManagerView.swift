import SwiftUI
import SwiftData
import MapKit
import CoreLocation

// MARK: - Places Manager List

struct PlacesManagerView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(LocationManager.self) private var locationManager
    @Query(filter: Place.homePredicate, sort: \Place.address) private var homes: [Place]
    // Filtered and localized-standard sorted by the store so body never scans every Place on main.
    @Query(
        filter: Place.otherImportantPlacesPredicate,
        sort: [SortDescriptor(\Place.name, comparator: .localizedStandard)]
    )
    private var otherPlaces: [Place]
    var startInAddMode: Bool = false
    
    @State private var editingNewHome = false
    @State private var showingAddPlace = false
    @State private var editingPlace: Place?
    @State private var placeToDelete: Place?
    @State private var showDeleteConfirm = false

    var body: some View {
        List {
            Section(header: Text("个性化设置“重要地点”能让系统更好地理解您的生活重心（如家、办公室），助您更高效、有序地管理和筛选每日足迹。")) {
                if homes.isEmpty {
                    placeRow(nil)
                } else {
                    ForEach(homes) { home in
                        placeRow(home)
                    }
                }
                ForEach(otherPlaces) { place in
                    placeRow(place)
                        .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                            if !place.isHome {
                                Button(role: .destructive) {
                                    placeToDelete = place
                                    showDeleteConfirm = true
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                                .tint(.red)
                            }
                        }
                }
            }
        }
        .navigationTitle("重要地点")
        .navigationBarTitleDisplayMode(.inline)
        .tint(.dfkAccent)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    showingAddPlace = true
                } label: {
                    Image(systemName: "plus").dfkToolbarIcon()
                }
            }
        }
        .sheet(isPresented: $showingAddPlace) {
            AddPlaceSheet { newPlace in
                modelContext.insert(newPlace)
                try? modelContext.save()
                CloudSettingsManager.shared.triggerDataSyncPulse()
            }
        }
        .sheet(isPresented: $editingNewHome) {
            EditPlaceSheet(newHomeAt: locationManager.lastLocation?.coordinate)
        }
        .sheet(item: $editingPlace) { place in
            EditPlaceSheet(place: place) {
                guard !place.isHome else { return }
                modelContext.delete(place)
                try? modelContext.save()
                CloudSettingsManager.shared.triggerDataSyncPulse()
                editingPlace = nil
            }
        }
        .alert("确认删除", isPresented: $showDeleteConfirm) {
            Button("删除", role: .destructive) {
                if let place = placeToDelete, !place.isHome {
                    modelContext.delete(place)
                    try? modelContext.save()
                    LocationManager.shared.clearOngoingStayState()
                    CloudSettingsManager.shared.triggerDataSyncPulse()
                }
                placeToDelete = nil
            }
            Button("取消", role: .cancel) {
                placeToDelete = nil
            }
        } message: {
            if let place = placeToDelete, !place.isHome {
                Text(String(localized: "确定要删除“\(AppLanguage.placeLabel(place.name))”及其关联配置吗？此操作不可撤销。"))
            }
        }
        .onAppear {
            if startInAddMode {
                showingAddPlace = true
            }
        }
    }

    private func placeRow(_ place: Place?) -> some View {
        let name = place.map { AppLanguage.placeLabel($0.name) } ?? String(localized: "家")
        let ignored = place?.isIgnored == true
        return Button {
            if let place {
                editingPlace = place
            } else {
                editingNewHome = true
            }
        } label: {
            HStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(Color.orange.opacity(0.12))
                        .frame(width: 44, height: 44)
                    Image(systemName: importantIcon(for: name))
                        .font(.system(size: 20))
                        .foregroundColor(.orange)
                }

                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        Text(name)
                            .font(.system(size: 19, weight: .bold, design: .rounded))
                            .foregroundColor(ignored ? .secondary.opacity(0.8) : .primary)
                        
                        if ignored {
                            Text("忽略足迹")
                                .font(.system(size: 10, weight: .bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color.secondary.opacity(0.1))
                                .foregroundColor(.secondary)
                                .clipShape(Capsule())
                        }
                    }

                    if let place {
                        Text(place.address ?? String(localized: "未知地址"))
                            .font(.caption2)
                            .foregroundColor(.secondary)
                            .lineLimit(2)
                    }
                }

                Spacer()
                if place == nil {
                    Text("未设置")
                        .foregroundStyle(.secondary)
                    Image(systemName: "chevron.right")
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .padding(.vertical, 4)
        }
        .buttonStyle(.plain)
    }

    private func importantIcon(for name: String) -> String {
        switch name {
        case String(localized: "家"): return "house.fill"
        case String(localized: "公司"): return "building.2.fill"
        case String(localized: "学校"): return "graduationcap.fill"
        default: return "mappin.circle.fill"
        }
    }
}
