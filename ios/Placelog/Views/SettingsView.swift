import Aptabase
import SwiftUI
import SwiftData
import StoreKit

struct SettingsView: View {
    @Environment(\.openURL) private var openURL
    @Environment(\.requestReview) private var requestReview
    @Environment(LocationManager.self) private var locationManager
    @AppStorage("isTrackingEnabled") private var isTrackingEnabled = true
    @Environment(\.modelContext) private var modelContext
    @State private var placeCounts = PlaceCategoryCounts()
    @State private var placeCountsRevision = 0
    @Query(sort: [SortDescriptor(\ActivityType.sortOrder)]) private var allActivities: [ActivityType]
    @AppStorage("isICloudSyncEnabled") private var isICloudSyncEnabled = false
    @AppStorage("isAiAssistantEnabled") private var isAiAssistantEnabled = false
    @AppStorage("isAutoPhotoLinkEnabled") private var isAutoPhotoLinkEnabled = true
    @AppStorage("aiServiceType") private var aiServiceType = "public"
    @AppStorage(LocationAccuracyMode.userDefaultsKey) private var locationAccuracyModeRaw = LocationAccuracyMode.automatic.rawValue

    private var locationAccuracyModeBinding: Binding<LocationAccuracyMode> {
        Binding(
            get: { LocationAccuracyMode(rawValue: locationAccuracyModeRaw) ?? .automatic },
            set: { mode in
                locationAccuracyModeRaw = mode.rawValue
                locationManager.applyLocationAccuracyMode()
                if isTrackingEnabled {
                    locationManager.startTracking()
                }
            }
        )
    }

    private var selectedLocationAccuracyMode: LocationAccuracyMode {
        LocationAccuracyMode(rawValue: locationAccuracyModeRaw) ?? .automatic
    }
    
    var body: some View {
        Form {

            Section(header: Text("通用")) {
                Toggle(isOn: $isTrackingEnabled) {
                    Label("开启定位记录", systemImage: "location")
                        .labelStyle(SettingsIconLabelStyle(color: .blue))
                }
                    .onChange(of: isTrackingEnabled) { oldValue, newValue in
                        if newValue {
                            Aptabase.shared.trackEvent("tracking_enable_requested")
                            locationManager.startTracking()
                        } else {
                            Aptabase.shared.trackEvent("tracking_disable_requested")
                            locationManager.stopTracking()
#if canImport(ActivityKit)
                            if #available(iOS 16.1, *) {
                                CurrentLiveActivityManager.shared.stop()
                            }
#endif
                        }
                    }

                if isTrackingEnabled && locationManager.isAuthorized {
                    NavigationLink {
                        Form {
                            ForEach(LocationAccuracyMode.allCases) { mode in
                                Button {
                                    if selectedLocationAccuracyMode != mode {
                                        Aptabase.shared.trackEvent("location_accuracy_setting_changed")
                                    }
                                    locationAccuracyModeBinding.wrappedValue = mode
                                } label: {
                                    HStack {
                                        VStack(alignment: .leading, spacing: 4) {
                                            Text(mode.title)
                                                .foregroundColor(.primary)
                                            Text(mode.description)
                                                .font(.caption)
                                                .foregroundColor(.secondary)
                                                .multilineTextAlignment(.leading)
                                        }
                                        Spacer()
                                        if selectedLocationAccuracyMode == mode {
                                            Image(systemName: "checkmark")
                                                .foregroundColor(.primary)
                                        }
                                    }
                                }
                            }
                        }
                        .navigationTitle("定位精度")
                        .navigationBarTitleDisplayMode(.inline)
                    } label: {
                        HStack {
                            Label("定位精度", systemImage: "scope")
                                .labelStyle(SettingsIconLabelStyle(color: .blue))
                            Spacer()
                            Text(selectedLocationAccuracyMode.title)
                                .foregroundColor(.secondary)
                        }
                    }
                }

                Toggle(isOn: $isICloudSyncEnabled) {
                    Label("开启 iCloud 同步", systemImage: "icloud")
                        .labelStyle(SettingsIconLabelStyle(color: .cyan))
                }
                Toggle(isOn: $isAutoPhotoLinkEnabled) {
                    Label("自动关联照片到足迹", systemImage: "photo")
                        .labelStyle(SettingsIconLabelStyle(color: .yellow))
                }

                NavigationLink {
                    HealthSettingsView()
                } label: {
                    Label("Apple 健康", systemImage: "heart")
                        .labelStyle(SettingsIconLabelStyle(color: .pink))
                }

                NavigationLink {
                    LiveActivitySettingsView()
                } label: {
                    Label("实时活动", systemImage: "waveform")
                        .labelStyle(SettingsIconLabelStyle(color: .mint))
                }
            }
            
            Section(header: Text("地点管理")) {
                NavigationLink(destination: PlacesManagerView()) {
                    HStack {
                        Label {
                            Text("重要地点").foregroundColor(.primary)
                        } icon: {
                            Image(systemName: "mappin.circle").foregroundColor(.orange)
                        }
                        Spacer()
                        Text("\(placeCounts.important)")
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                    }
                }
                NavigationLink(destination: SavedPlacesView()) {
                    HStack {
                        Label {
                            Text("已保存地点").foregroundColor(.primary)
                        } icon: {
                            Image(systemName: "bookmark").foregroundColor(.blue)
                        }
                        Spacer()
                        Text("\(placeCounts.saved)")
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                    }
                }

                NavigationLink(destination: IgnoredPlacesView()) {
                    HStack {
                        Label {
                            Text("已忽略地点").foregroundColor(.primary)
                        } icon: {
                            Image(systemName: "mappin.slash").foregroundColor(.secondary)
                        }
                        Spacer()
                        Text("\(placeCounts.ignored)")
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                    }
                }
                
                NavigationLink(destination: ActivityTypeSettingsView()) {
                    HStack {
                        Label {
                            Text("活动类型").foregroundColor(.primary)
                        } icon: {
                            Image(systemName: "tag.circle").foregroundColor(.green)
                        }
                        Spacer()
                        Text("\(allActivities.count)")
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                    }
                }
            }

            Section {
                NavigationLink(destination: MapStyleSettingsView()) {
                    Label("地图样式", systemImage: "map")
                        .labelStyle(SettingsIconLabelStyle(color: .teal))
                }
            }

            Section {
                Button {
                    if let url = URL(string: UIApplication.openSettingsURLString) {
                        openURL(url)
                    }
                } label: {
                    HStack {
                        Label("语言", systemImage: "globe")
                            .labelStyle(SettingsIconLabelStyle(color: .gray))
                        Spacer()
                        Text(AppLanguage.displayName).foregroundStyle(.secondary)
                        Image(systemName: "arrow.up.right").foregroundStyle(.secondary)
                    }
                }
                .foregroundStyle(.primary)
                .accessibilityHint("在系统设置中更改 App 语言")

                NavigationLink {
                    NotificationSettingsView()
                } label: {
                    Label("推送通知", systemImage: "bell")
                        .labelStyle(SettingsIconLabelStyle(color: .red))
                }
            }
            
            Section(header: Text("系统配置"), footer: Text("开启后，地点、日期时间、活动、交通、备注和聊天内容可能发送至所选 AI 服务；公共服务使用设备标识鉴权。可随时关闭。")) {
                Toggle(isOn: $isAiAssistantEnabled) {
                    Label("AI 智能辅助", systemImage: "sparkles")
                        .labelStyle(SettingsIconLabelStyle(color: .purple))
                }
                    .onChange(of: isAiAssistantEnabled) { _, _ in
                        Aptabase.shared.trackEvent("ai_setting_changed")
                        NotificationManager.shared.refreshSettings()
                        locationManager.triggerNotificationSummaryRefresh()
                    }
                if isAiAssistantEnabled {
                    NavigationLink(destination: AiSettingsView()) {
                        HStack {
                            Label("AI 服务配置", systemImage: "slider.horizontal.3")
                                .labelStyle(SettingsIconLabelStyle(color: .purple))
                            Spacer()
                            Text(aiServiceType == "custom" ? String(localized: "自定义") : String(localized: "公共服务"))
                                .font(.caption)
                                .foregroundColor(.secondary)
                        }
                    }
                }
            }
            
            Section {
                NavigationLink {
                    DataManagerView()
                } label: {
                    Label("数据备份与清理", systemImage: "externaldrive")
                        .labelStyle(SettingsIconLabelStyle(color: .cyan))
                }
            }

            Section("关于") {
                HStack {
                    Label("版本号", systemImage: "info.circle")
                        .labelStyle(SettingsIconLabelStyle(color: .gray))
                    Spacer()
                    Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0")
                        .foregroundColor(.secondary)
                }
                
                Button(action: {
                    if let url = URL(string: "https://ct106.com") {
                        UIApplication.shared.open(url)
                    }
                }) {
                    HStack {
                        Label("作者主页", systemImage: "person.crop.circle")
                            .labelStyle(SettingsIconLabelStyle(color: .blue))
                        Spacer()
                        Text("ct106.com")
                            .foregroundColor(.secondary)
                    }
                }
                .foregroundColor(.primary)
                
                Button(action: {
                    if let url = URL(string: "https://github.com/chentao1006/Placelog/issues") {
                        UIApplication.shared.open(url)
                    }
                }) {
                    HStack {
                        Label("反馈建议", systemImage: "bubble.left.and.bubble.right")
                            .labelStyle(SettingsIconLabelStyle(color: .green))
                        Spacer()
                        Text("GitHub Issues")
                            .foregroundColor(.secondary)
                    }
                }
                .foregroundColor(.primary)
                
                Button(action: {
                    requestReview()
                }) {
                    Label("给个好评", systemImage: "star")
                        .labelStyle(SettingsIconLabelStyle(color: .yellow))
                }
                .foregroundColor(.primary)
            }
        }
        .navigationTitle("设置")
        .navigationBarTitleDisplayMode(.large)
        .tint(.dfkAccent)
        .task(id: placeCountsRevision) {
            let container = modelContext.container
            let counts = await Task.detached(priority: .utility) {
                Self.fetchPlaceCounts(in: container)
            }.value
            guard !Task.isCancelled else { return }
            placeCounts = counts
        }
        .onAppear { placeCountsRevision += 1 }
        .onReceive(NotificationCenter.default.publisher(for: NSNotification.Name("FootprintDataChanged"))) { _ in
            placeCountsRevision += 1
        }
        .onReceive(NotificationCenter.default.publisher(for: NSNotification.Name("RemoteDataChanged"))) { _ in
            placeCountsRevision += 1
        }
    }

    struct PlaceCategoryCounts: Sendable {
        var important = 0
        var saved = 0
        var ignored = 0
    }

    // Counts are evaluated by the store in a background context instead of filtering every Place on main.
    nonisolated private static func fetchPlaceCounts(in container: ModelContainer) -> PlaceCategoryCounts {
        let context = ModelContext(container)
        let important = (try? context.fetchCount(FetchDescriptor<Place>(predicate: #Predicate {
            $0.isUserDefined == true
        }))) ?? 0
        let saved = (try? context.fetchCount(FetchDescriptor<Place>(predicate: #Predicate {
            $0.isUserDefined == false && $0.isIgnored == false
        }))) ?? 0
        let ignored = (try? context.fetchCount(FetchDescriptor<Place>(predicate: #Predicate {
            $0.isIgnored == true && $0.isUserDefined == false
        }))) ?? 0
        return PlaceCategoryCounts(important: important, saved: saved, ignored: ignored)
    }
}

/// Colors a settings row icon by its purpose. Applied on the Label itself so
/// Toggle rows keep the same icon color instead of taking the accent tint.
private struct SettingsIconLabelStyle: LabelStyle {
    let color: Color

    func makeBody(configuration: Configuration) -> some View {
        Label {
            configuration.title
        } icon: {
            configuration.icon.foregroundStyle(color)
        }
    }
}

private struct NotificationSettingsView: View {
    @Environment(LocationManager.self) private var locationManager
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage("dailyNotificationHour") private var notificationHour: Int = 21
    @AppStorage("dailyNotificationMinute") private var notificationMinute: Int = 0
    @AppStorage("isDailyNotificationEnabled") private var isDailyNotificationEnabled = true
    @AppStorage("isHighlightNotificationEnabled") private var isHighlightNotificationEnabled = true
    @AppStorage("isPastMemoriesNotificationEnabled") private var isPastMemoriesNotificationEnabled = true
    @State private var showingSettingsAlert = false
    @State private var isSystemNotificationEnabled = false

    private var notificationTime: Binding<Date> {
        Binding(
            get: {
                Calendar.current.date(
                    bySettingHour: notificationHour,
                    minute: notificationMinute,
                    second: 0,
                    of: Date()
                ) ?? Date()
            },
            set: {
                let components = Calendar.current.dateComponents([.hour, .minute], from: $0)
                notificationHour = components.hour ?? 21
                notificationMinute = components.minute ?? 0
            }
        )
    }

    var body: some View {
        Form {
            Section {
                Button {
                    if let url = URL(string: UIApplication.openSettingsURLString) {
                        UIApplication.shared.open(url)
                    }
                } label: {
                    HStack {
                        Text("允许通知")
                            .foregroundStyle(.primary)
                        Spacer()
                        Toggle("", isOn: .constant(isSystemNotificationEnabled))
                            .labelsHidden()
                            .allowsHitTesting(false)
                    }
                    .contentShape(Rectangle())
                }
            } footer: {
                Text("通知总开关由系统管理，点此前往Placelog的系统设置。")
            }

            if isSystemNotificationEnabled {
                Section("通知内容") {
                    Toggle("每日足迹汇总", isOn: $isDailyNotificationEnabled)
                        .onChange(of: isDailyNotificationEnabled) { _, newValue in
                            if newValue {
                                NotificationManager.shared.requestAuthorization { granted in
                                    if granted {
                                        updateNotifications()
                                    } else {
                                        isDailyNotificationEnabled = false
                                        showingSettingsAlert = true
                                    }
                                }
                            } else {
                                updateNotifications()
                            }
                        }
                    if isDailyNotificationEnabled {
                        DatePicker("通知时间", selection: notificationTime, displayedComponents: .hourAndMinute)
                            .onChange(of: notificationHour) { _, _ in updateNotifications() }
                            .onChange(of: notificationMinute) { _, _ in updateNotifications() }
                    }

                    Toggle("新地点足迹提醒", isOn: $isHighlightNotificationEnabled)
                        .onChange(of: isHighlightNotificationEnabled) { _, newValue in
                            requestAuthorizationIfNeeded(newValue) {
                                isHighlightNotificationEnabled = false
                            }
                        }

                    Toggle("往年今日提醒", isOn: $isPastMemoriesNotificationEnabled)
                        .onChange(of: isPastMemoriesNotificationEnabled) { _, newValue in
                            requestAuthorizationIfNeeded(newValue) {
                                isPastMemoriesNotificationEnabled = false
                            }
                        }
                }
            }
        }
        .navigationTitle("推送通知")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            refreshSystemNotificationStatus()
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                refreshSystemNotificationStatus()
            }
        }
        .alert("需要通知权限", isPresented: $showingSettingsAlert) {
            Button("取消", role: .cancel) { }
            Button("前往设置") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
        } message: {
            Text("您已在系统中关闭了应用的通知权限，为及时收到足迹汇总提醒，请前往系统设置中开启。")
        }
    }

    private func refreshSystemNotificationStatus() {
        NotificationManager.shared.getAuthorizationStatus { status in
            isSystemNotificationEnabled = status == .authorized
                || status == .provisional
                || status == .ephemeral
        }
    }

    private func requestAuthorizationIfNeeded(_ isEnabled: Bool, onDenied: @escaping () -> Void) {
        guard isEnabled else { return }
        NotificationManager.shared.requestAuthorization { granted in
            guard !granted else { return }
            onDenied()
            showingSettingsAlert = true
        }
    }

    private func updateNotifications() {
        NotificationManager.shared.updateDailySummary(
            isEnabled: isDailyNotificationEnabled,
            hour: notificationHour,
            minute: notificationMinute
        )

        if isDailyNotificationEnabled {
            locationManager.triggerNotificationSummaryRefresh()
        }
    }
}

private struct LiveActivitySettingsView: View {
    @Environment(LocationManager.self) private var locationManager
    @AppStorage(CurrentLiveActivitySettings.enabledKey) private var isEnabled = true
    @AppStorage(CurrentLiveActivitySettings.footprintEnabledKey) private var isFootprintEnabled = true
    @AppStorage(CurrentLiveActivitySettings.transportEnabledKey) private var isTransportEnabled = true
    @AppStorage(CurrentLiveActivitySettings.tripProgressEnabledKey) private var isTripProgressEnabled = true

    var body: some View {
        Form {
            Section {
                Toggle("实时活动", isOn: $isEnabled)
                    .onChange(of: isEnabled) { _, enabled in
                        updateCurrentLiveActivity(enabled: enabled)
                    }
            } footer: {
                Text("在锁屏和灵动岛显示实时状态")
            }

            if isEnabled {
                Section("显示内容") {
                    Toggle("地点停留", isOn: $isFootprintEnabled)
                        .onChange(of: isFootprintEnabled) { _, _ in
                            refreshCurrentLiveActivity()
                        }
                    Toggle("交通移动", isOn: $isTransportEnabled)
                        .onChange(of: isTransportEnabled) { _, _ in
                            refreshCurrentLiveActivity()
                        }
                    Toggle("旅程进度", isOn: $isTripProgressEnabled)
                        .onChange(of: isTripProgressEnabled) { _, enabled in
#if canImport(ActivityKit)
                            guard #available(iOS 16.1, *) else { return }
                            if enabled {
                                TripScanManager.shared.refreshActiveTripProgress()
                            } else {
                                TripProgressLiveActivityManager.shared.stop()
                            }
#endif
                        }
                }
            }
        }
        .navigationTitle("实时活动")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func updateCurrentLiveActivity(enabled: Bool) {
#if canImport(ActivityKit)
        guard #available(iOS 16.1, *) else { return }
        if enabled {
            locationManager.checkLiveActivity(forceContentUpdate: true)
            TripScanManager.shared.refreshActiveTripProgress()
        } else {
            CurrentLiveActivityManager.shared.stop()
            TripProgressLiveActivityManager.shared.stop()
        }
#endif
    }

    private func refreshCurrentLiveActivity() {
#if canImport(ActivityKit)
        if #available(iOS 16.1, *) {
            locationManager.checkLiveActivity(forceContentUpdate: true)
            TripScanManager.shared.refreshActiveTripProgress()
        }
#endif
    }
}

private struct HealthSettingsView: View {
    @ObservedObject private var healthManager = HealthManager.shared

    var body: some View {
        Form {
            Section(footer: Text("Placelog通过 HealthKit 从「健康」App 读取步数、步行距离和已爬楼层，用于区分步行与慢速交通，并在交通详情中显示步数，不会写入任何健康数据。可在「健康」App 中找到Placelog并管理数据访问权限。")) {
                HStack {
                    Text("状态")
                    Spacer()
                    Text(statusText)
                        .foregroundColor(.secondary)
                }

                switch healthManager.authorizationRequestStatus {
                case .shouldRequest:
                    Button("连接 Apple 健康") {
                        healthManager.requestAuthorization { _ in }
                    }
                case .unnecessary:
                    Button("打开「健康」App 管理权限") {
                        if let url = URL(string: "x-apple-health://") {
                            UIApplication.shared.open(url)
                        }
                    }
                default:
                    EmptyView()
                }
            }
        }
        .navigationTitle("Apple 健康")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            healthManager.refreshAuthorizationRequestStatus()
        }
    }

    private var statusText: String {
        switch healthManager.authorizationRequestStatus {
        case .shouldRequest: return String(localized: "未连接")
        case .unnecessary: return String(localized: "已设置")
        default: return String(localized: "不可用")
        }
    }
}
