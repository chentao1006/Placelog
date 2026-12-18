import Foundation
import SwiftData
import CoreLocation

enum MemoryDay: String, CaseIterable {
    case automatic = "自动选择", yesterday = "昨天", week = "一周前", month = "一个月前"
    case year = "一年前", twoYears = "两年前", custom = "指定日期"

    func day(from today: Date, custom: Date, calendar: Calendar) -> Date? {
        switch self {
        case .automatic: return nil
        case .yesterday: return calendar.date(byAdding: .day, value: -1, to: today)
        case .week: return calendar.date(byAdding: .weekOfYear, value: -1, to: today)
        case .month: return calendar.date(byAdding: .month, value: -1, to: today)
        case .year: return calendar.date(byAdding: .year, value: -1, to: today)
        case .twoYears: return calendar.date(byAdding: .year, value: -2, to: today)
        case .custom:
            if custom == .distantPast { return calendar.date(byAdding: .day, value: -1, to: today) }
            return calendar.startOfDay(for: custom)
        }
    }
}

struct MomentTarget: Identifiable, Sendable {
    struct Visit: Identifiable, Sendable {
        let id: UUID
        let date: Date
        let name: String
    }
    let future: Bool
    let date: Date
    let coordinate: CLLocationCoordinate2D
    let title: String
    let name: String
    let detail: String
    var footprintID: UUID?
    var placeID: UUID?
    var photos: [String] = []
    var visits: [Visit] = []
    enum ID: Hashable, Sendable {
        case history
        case forecast(UUID?, Date)
    }
    var id: ID { future ? .forecast(placeID, date) : .history }
    var isNextStop = false
    var additional = false
    var remaining = 0
}

struct MomentOptions: Equatable, Sendable {
    let enabled: Bool
    let timelineDate: Date
    let currentPlaceID: UUID?
    let past: Bool
    let future: Bool
    let selection: MemoryDay
    let custom: Date
    let revision: Int
    var hidden: Set<MomentTarget.ID> = []
}

actor TimelineMomentReader {
    private let config = AppConfig.shared
    private var selectedDay: Date?
    private var sessionDay: Date?
    private var rawDay: Date?
    private var samples: [CLLocation] = []
    struct Stay: Sendable {
        let footprintID: UUID
        let placeID: UUID?
        let startTime: Date
        let endTime: Date
        let activity: String?
    }
    private var recent: [Stay]?
    private var dailyCache: [Date: [Match]] = [:]
    private var previous: MomentOptions?
    private var pending: (origin: UUID, destination: UUID, issued: Date, deadline: Date)?
    private var missed: (origin: UUID, destination: UUID, date: Date)?

    // Footprints and raw files are already in the map's display coordinate system.
    func read(_ options: MomentOptions, core: ModelContainer, trips: ModelContainer?,
              location: CLLocation?, anchor: CLLocation?, moving: Bool, dates: [Date]) -> [MomentTarget] {
        let now = Date()
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: now)
        guard options.enabled, calendar.isDate(options.timelineDate, inSameDayAs: today), !Task.isCancelled else { return [] }
        let invalidated = sessionDay != today || previous?.revision != options.revision
        if invalidated || !options.future {
            recent = nil
            dailyCache.removeAll()
            transportModes.removeAll()
        }
        if sessionDay != today || previous?.selection != options.selection || previous?.custom != options.custom {
            selectedDay = nil
            sessionDay = today
        }
        if invalidated || !options.past {
            rawDay = nil
            samples = []
        }
        previous = options
        if !options.future { pending = nil; missed = nil }
        let context = ModelContext(core)
        guard let places = try? context.fetch(FetchDescriptor<Place>()) else { return [] }
        let byID = Dictionary(places.map { ($0.placeID, $0) }, uniquingKeysWith: { first, _ in first })
        var result: [MomentTarget] = []
        if options.past, let past = history(options, now, today, calendar, dates, location, context, byID) {
            result.append(past)
        }
        if options.future, let trips, !Task.isCancelled {
            result += forecast(now, today, calendar, location, anchor, moving, options.currentPlaceID, context, trips, places, byID)
        }
        result.removeAll { options.hidden.contains($0.id) }
        if let first = result.firstIndex(where: \.future) {
            let remaining = result.count - first - 1
            result[first].remaining = remaining
            for index in result.indices where index > first { result[index].additional = true }
        }
        return result
    }

    // Reject nonexistent local times (spring forward) and select one occurrence in a repeated hour.
    private func correspondingTime(_ time: Date, on day: Date, _ calendar: Calendar) -> Date? {
        let clock = calendar.dateComponents([.hour, .minute, .second], from: time)
        guard let match = calendar.nextDate(after: calendar.startOfDay(for: day).addingTimeInterval(-1),
                                            matching: clock, matchingPolicy: .strict, repeatedTimePolicy: .first),
              calendar.isDate(match, inSameDayAs: day) else { return nil }
        return match
    }

    private func history(_ options: MomentOptions, _ now: Date, _ today: Date, _ cal: Calendar,
                         _ dates: [Date], _ location: CLLocation?, _ context: ModelContext,
                         _ places: [UUID: Place]) -> MomentTarget? {
        let automatic = options.selection == .automatic
        let available = selectedDay == nil && automatic ? Set(dates) : []
        let lastShown = UserDefaults.standard.object(forKey: "momentLastDay") as? Date
        var days: [Date] = []
        if let day = selectedDay ?? options.selection.day(from: today, custom: options.custom, calendar: cal) {
            days = [day]
        } else if automatic {
            let first = dates.min() ?? today
            let years = cal.dateComponents([.year], from: first, to: today).year ?? 0
            if years > 0 {
                for offset in 1...years {
                    if let day = cal.date(byAdding: .year, value: -offset, to: today),
                       cal.component(.day, from: day) == cal.component(.day, from: today) { days.append(day) }
                }
            }
            days += [MemoryDay.month, .week, .yesterday].compactMap { $0.day(from: today, custom: today, calendar: cal) }
        }
        var best: (day: Date, score: Int, target: MomentTarget)?
        let activities = (try? context.fetch(FetchDescriptor<ActivityType>())) ?? []
        let tolerance = config.double(forKey: "MOMENT_SAMPLE_SECONDS")
        for day in days where day < today {
            guard !Task.isCancelled, let instant = correspondingTime(now, on: day, cal) else { continue }
            let query = FetchDescriptor<Footprint>(predicate: #Predicate {
                $0.startTime <= instant && $0.endTime > instant && $0.statusValue != "ignored"
            }, sortBy: [SortDescriptor(\.startTime, order: .reverse)])
            let stay = (try? context.fetch(query))?.first
            let place = stay?.placeID.flatMap { places[$0] }
            let rich = stay?.isHighlight == true || stay?.photoAssetIDs.isEmpty == false || stay?.reason?.isEmpty == false
            if place?.isIgnored == true || (automatic && place?.isPriority == true && !rich) { continue }
            var point: CLLocation?
            var photo: (String, CLLocation, Date)?
            if rawDay == day {
                point = nearest(samples, instant, tolerance)
            } else if !automatic || selectedDay != nil || (stay == nil && available.contains(day)) {
                let raw = RawLocationStore.shared.loadAllDevicesLocations(for: day)
                point = nearest(raw, instant, tolerance)
                if !automatic || selectedDay != nil { samples = raw; rawDay = day }
            }
            if point == nil && stay == nil {
                let route = FetchDescriptor<TransportRecord>(predicate: #Predicate {
                    $0.startTime <= instant && $0.endTime >= instant && $0.statusRaw == "active"
                })
                if let record = try? context.fetch(route).first,
                   let path = try? JSONDecoder().decode([CodableCoordinate].self, from: record.pointsData),
                   let sample = path.compactMap({ entry -> (CLLocationCoordinate2D, Date)? in
                       guard entry.isSyntheticPadding != true, entry.isStableStayBoundary != true,
                             let date = entry.timestamp else { return nil }
                       return (.init(latitude: entry.lat, longitude: entry.lon), date)
                   }).min(by: { abs($0.1.timeIntervalSince(instant)) < abs($1.1.timeIntervalSince(instant)) }),
                   abs(sample.1.timeIntervalSince(instant)) <= tolerance {
                    point = CLLocation(coordinate: sample.0, altitude: 0, horizontalAccuracy: -1,
                                       verticalAccuracy: -1, timestamp: sample.1)
                }
            }
            if point == nil && (stay == nil || stay?.coordinates.isEmpty == true) {
                photo = PhotoService.momentPhoto(at: instant, tolerance: tolerance)
                point = photo?.1
            }
            if let stay, !stay.coordinates.isEmpty, let sample = point,
               sample.distance(from: CLLocation(latitude: stay.latitude, longitude: stay.longitude)) > config.stayDistanceThreshold {
                // A conflicting observation cannot substantiate this stay.
                continue
            }
            guard let coordinate = point?.coordinate ?? stay.flatMap({ $0.coordinates.isEmpty ? nil :
                CLLocationCoordinate2D(latitude: $0.latitude, longitude: $0.longitude) }),
                coordinate.isRenderableMapCoordinate else { continue }
            let here = location.map { $0.distance(from: CLLocation(latitude: coordinate.latitude, longitude: coordinate.longitude)) <= config.stayDistanceThreshold } ?? false
            let activity = stay?.getActivityType(from: activities)?.displayName
            let years = cal.dateComponents([.year], from: day, to: today).year ?? 0
            let label = automatic ? (years > 0 ? String(localized: "\(String(describing: years))年前") : day.formatted(.dateTime.month().day())) :
                (options.selection == .custom ? day.formatted(.dateTime.year().month().day()) : NSLocalizedString(options.selection.rawValue, comment: "Memory date"))
            if automatic && !rich {
                if here || (activity == nil && point == nil) { continue }
                if let id = stay?.placeID, let start = cal.date(byAdding: .day, value: -config.habitAnalysisLookbackDays, to: day) {
                    let nearby = FetchDescriptor<Footprint>(predicate: #Predicate {
                        $0.placeID == id && $0.startTime >= start && $0.startTime < day && $0.statusValue != "ignored"
                    })
                    if (try? context.fetchCount(nearby)) ?? 0 >= config.habitFrequencyThreshold { continue }
                }
            }
            let name = place?.name ?? stay?.address ?? (photo != nil ? String(localized: "照片拍摄地") : (point == nil ? String(localized: "停留地点") : String(localized: "轨迹位置")))
            let source = photo != nil ? String(localized: "照片定位") : (point == nil ? String(localized: "停留足迹") : String(localized: "轨迹采样"))
            let target = MomentTarget(future: false, date: photo?.2 ?? point?.timestamp ?? instant, coordinate: coordinate,
                                      title: String(localized: "\(String(describing: label))的此刻"), name: name,
                                      detail: [source, activity].compactMap { $0 }.joined(separator: " · "),
                                      footprintID: stay?.footprintID, placeID: stay?.placeID, photos: photo.map { [$0.0] } ?? stay?.photoAssetIDs ?? [])
            let score = [rich, activity != nil, years > 0, day != lastShown, stay != nil, !here].filter { $0 }.count
            if score > (best?.score ?? -1) { best = (day, score, target) }
        }
        guard var best else { return nil }
        if selectedDay == nil {
            selectedDay = best.day
            if automatic { UserDefaults.standard.set(best.day, forKey: "momentLastDay") }
        }
        if rawDay != best.day {
            samples = RawLocationStore.shared.loadAllDevicesLocations(for: best.day)
            rawDay = best.day
            if best.target.footprintID != nil, nearest(samples, best.target.date, tolerance) != nil {
                return history(options, now, today, cal, dates, location, context, places)
            }
        }
        if let id = best.target.placeID {
            var visits = FetchDescriptor<Footprint>(predicate: #Predicate {
                $0.placeID == id && $0.startTime < today && $0.statusValue != "ignored"
            }, sortBy: [SortDescriptor(\.startTime, order: .reverse)])
            visits.fetchLimit = config.habitFrequencyThreshold + 1
            let name = best.target.name
            let current = best.target.footprintID
            best.target.visits = ((try? context.fetch(visits)) ?? []).filter { $0.footprintID != current }
                .map { .init(id: $0.footprintID, date: $0.startTime, name: name) }
        }
        return best.target
    }

    private func nearest(_ samples: [CLLocation], _ time: Date, _ tolerance: Double) -> CLLocation? {
        let start = time.addingTimeInterval(-tolerance)
        let end = time.addingTimeInterval(tolerance)
        var low = 0, high = samples.count
        while low < high {
            let mid = (low + high) / 2
            if samples[mid].timestamp < start { low = mid + 1 } else { high = mid }
        }
        return samples[low...].prefix { $0.timestamp <= end }
            .filter { $0.horizontalAccuracy > 0 && $0.horizontalAccuracy <= config.rawStationaryMaxAccuracy }
            .min { abs($0.timestamp.timeIntervalSince(time)) < abs($1.timestamp.timeIntervalSince(time)) }
    }

    struct Transition: Sendable {
        let origin: UUID?
        let day: Date
        let destination: UUID
        let arrival: Date
        let visit: MomentTarget.Visit
        let weight: Double
        let activity: String?
        let leaveTime: Date?
    }

    private var transportModes: [UUID: String] = [:]

    private func mode(_ sample: Transition, _ context: ModelContext) -> String? {
        if let cached = transportModes[sample.visit.id] { return cached.isEmpty ? nil : cached }
        guard let start = sample.leaveTime else { return nil }
        let end = sample.visit.date
        let from = start.addingTimeInterval(-config.timelineOverlapTimeTolerance)
        let to = end.addingTimeInterval(config.timelineOverlapTimeTolerance)
        var descriptor = FetchDescriptor<TransportRecord>(predicate: #Predicate {
            $0.startTime >= from && $0.endTime <= to && $0.endTime > start &&
            $0.startTime < end && $0.statusRaw == "active"
        })
        descriptor.fetchLimit = 2 // Only a single recorded leg establishes one mode.
        guard let legs = try? context.fetch(descriptor) else { return nil }
        var typeRaw: String?
        if legs.count == 1, let leg = legs.first,
           abs(leg.startTime.timeIntervalSince(start)) <= config.timelineOverlapTimeTolerance,
           abs(leg.endTime.timeIntervalSince(end)) <= config.timelineOverlapTimeTolerance {
            typeRaw = TransportType(rawValue: leg.manualTypeRaw ?? leg.typeRaw)?.rawValue
        }
        transportModes[sample.visit.id] = typeRaw ?? ""
        return typeRaw
    }

    private func forecast(_ now: Date, _ today: Date, _ cal: Calendar, _ location: CLLocation?,
                          _ anchor: CLLocation?, _ moving: Bool, _ currentPlaceID: UUID?, _ context: ModelContext,
                          _ trips: ModelContainer, _ places: [Place], _ byID: [UUID: Place]) -> [MomentTarget] {
        let minimum = config.habitFrequencyThreshold
        let days = config.int(forKey: "MOMENT_FORECAST_DAYS")
        guard days > 0, minimum > 0,
              let end = cal.date(byAdding: .day, value: days, to: today),
              let start = cal.date(byAdding: .day, value: -config.int(forKey: "MOMENT_HISTORY_DAYS"), to: today) else { return [] }
        let tripContext = ModelContext(trips)
        let plans = FetchDescriptor<Trip>(predicate: #Predicate {
            $0.stateRaw == "active" || ($0.stateRaw == "planned" && $0.datesUserEdited &&
                $0.plannedStartDay < end && $0.plannedEndDay >= today)
        })
        guard let scheduled = try? tripContext.fetch(plans),
              !scheduled.contains(where: { $0.stateRaw == "active" }) else { pending = nil; return [] }
        let available = (0..<days).compactMap { cal.date(byAdding: .day, value: $0, to: today) }.filter { day in
            !scheduled.contains { cal.startOfDay(for: $0.plannedStartDay) <= day && $0.plannedEndDay >= day }
        }
        if !available.contains(today) { pending = nil }
        guard !available.isEmpty else { return [] }
        if let prediction = pending {
            let issued = prediction.issued
            var arrivals = FetchDescriptor<Footprint>(predicate: #Predicate {
                $0.startTime > issued && $0.startTime <= now && $0.statusValue != "ignored"
            }, sortBy: [SortDescriptor(\.startTime)])
            arrivals.fetchLimit = minimum
            if let actual = (try? context.fetch(arrivals))?.first(where: { $0.placeID != prediction.origin }) {
                if let id = actual.placeID, id != prediction.destination {
                    missed = (prediction.origin, prediction.destination, now)
                }
                pending = nil
            } else if now > prediction.deadline { pending = nil }
        }
        guard !moving, let anchor, let location, location.horizontalAccuracy > 0,
              location.horizontalAccuracy <= config.stayDistanceThreshold,
              abs(location.timestamp.timeIntervalSince(now)) <= config.rawStationaryHeartbeatInterval,
              anchor.distance(from: location) <= config.stayDistanceThreshold,
              let origin = currentPlaceID.flatMap({ byID[$0] }) ?? LocationManager.matchedPlace(for: anchor.coordinate, in: places),
              !origin.isIgnored,
              location.distance(from: CLLocation(latitude: origin.latitude, longitude: origin.longitude))
                <= Double(origin.radius) + location.horizontalAccuracy else { return [] }
        let originID = origin.placeID
        let query = FetchDescriptor<Footprint>(predicate: #Predicate {
            $0.startTime >= start && $0.startTime <= now && $0.statusValue != "ignored"
        }, sortBy: [SortDescriptor(\.startTime)])
        if recent == nil {
            recent = (try? context.fetch(query))?.map { footprint in
                var id = footprint.placeID
                // A place may have been saved after the visit. Only associate
                // unassigned stays inside the saved radius, without writing back.
                if id == nil, !footprint.coordinates.isEmpty {
                    let point = CLLocation(latitude: footprint.latitude, longitude: footprint.longitude)
                    if let match = LocationManager.matchedPlace(for: point.coordinate, in: places),
                       point.distance(from: CLLocation(latitude: match.latitude, longitude: match.longitude)) <= Double(match.radius) {
                        id = match.placeID
                    }
                }
                return Stay(footprintID: footprint.footprintID, placeID: id, startTime: footprint.startTime,
                            endTime: footprint.endTime, activity: footprint.activityTypeValue)
            }
        }
        guard let rows = recent else { return [] }
        let currentActivity = WatchSyncManager.currentStayFootprint(
            in: context, anchor: anchor, placeID: originID, now: now,
            distanceThreshold: config.stayDistanceThreshold
        )?.activityTypeValue
        let names = byID.compactMapValues { place in
            place.isIgnored || !place.coordinate.isRenderableMapCoordinate ? nil : place.name
        }
        var immediate: Match?
        if available.contains(today) {
            immediate = pattern(rows: rows, names: names, origin: originID, activity: currentActivity,
                                now: now, calendar: cal)
        }
        var later: [Match] = []
        for day in available {
            guard !Task.isCancelled else { return [] }
            if dailyCache[day] == nil {
                let arrivals = recurringArrivals(rows: rows, names: names, today: today, day: day, calendar: cal)
                guard !Task.isCancelled else { return [] }
                dailyCache[day] = arrivals
            }
            later += dailyCache[day] ?? []
        }
        if let missed, missed.origin == originID, cal.isDate(missed.date, inSameDayAs: today) {
            if immediate?.destination == missed.destination { immediate = nil }
            later.removeAll { $0.destination == missed.destination && cal.isDate($0.estimate, inSameDayAs: today) }
        }
        let choices = orderedForecasts(immediate: immediate, later: later, now: now, origin: originID)
        guard !choices.isEmpty else { return [] }
        let activities = (try? context.fetch(FetchDescriptor<ActivityType>())) ?? []
        return choices.compactMap { match in
            guard let place = byID[match.destination] else { return nil }
            let next = match.isNextStop
            let departures = next ? departureRange(rows: rows, origin: originID, activity: currentActivity,
                                                    now: now, anchor: anchor.timestamp, arrival: match.estimate, calendar: cal) : []
            if next, let last = match.winner.map(\.arrival).max(),
               pending?.origin != originID || pending?.destination != place.placeID {
                pending = (originID, place.placeID, now, last.addingTimeInterval(config.stayDurationThreshold))
            }
            return target(match, place: place, origin: origin, departures: departures,
                          activities: activities, tomorrow: match.estimate >= (cal.date(byAdding: .day, value: 1, to: today) ?? end),
                          context: context)
        }
    }

    private func target(_ match: Match, place: Place, origin: Place, departures: [Date],
                        activities: [ActivityType], tomorrow: Bool, context: ModelContext) -> MomentTarget {
        let winner = match.winner
        let minimum = config.habitFrequencyThreshold
        let threshold = config.double(forKey: "MOMENT_MIN_SUPPORT")
        let sameOrigin = winner.filter { $0.origin == origin.placeID }
        let arrivals = winner.map(\.arrival).sorted()
        let estimate = match.estimate
        func range(_ times: [Date]) -> String {
            let a = times[0].formatted(date: .omitted, time: .shortened)
            let b = times[times.count - 1].formatted(date: .omitted, time: .shortened)
            return a == b ? String(localized: "\(String(describing: a)) 左右") : "\(a)–\(b)"
        }
        let action = match.isNextStop ? String(localized: "下一站是") : String(localized: "在这个时段到达")
        let evidence = String(localized: "\(NSLocalizedString(match.label, comment: "Visit pattern")) · 过去 \(String(describing: match.count)) 个相似日中，有 \(String(describing: winner.count)) 天\(String(describing: action))\(String(describing: place.name))。")
        func frequent(_ values: [String]) -> String? {
            let counts = Dictionary(grouping: values, by: { $0 }).mapValues(\.count)
            guard let best = counts.max(by: { $0.value < $1.value }),
                  best.value >= minimum, Double(best.value) >= threshold * Double(winner.count) else { return nil }
            return best.key
        }
        var detail = String(localized: "历史到达时间 \(String(describing: range(arrivals)))\n\(String(describing: evidence))")
        if !departures.isEmpty {
            detail = String(localized: "预计出发 \(String(describing: range(departures)))\n") + detail
        }
        if let value = frequent(winner.compactMap(\.activity)),
           let activity = activities.first(where: { $0.id.uuidString == value || $0.name == value }) {
            detail += String(localized: "\n可能的活动 · \(activity.displayName)")
        }
        let transportTypeRaw = match.isNextStop ? frequent(sameOrigin.compactMap { mode($0, context) }) : nil
        if let transportTypeRaw, let type = TransportType(rawValue: transportTypeRaw) {
            detail += String(localized: "\n可能的交通方式 · \(String(describing: type.localizedName))")
        }
        return MomentTarget(future: true, date: estimate, coordinate: place.coordinate,
                            title: "\(tomorrow ? String(localized: "明天 ") : "")\(estimate.formatted(date: .omitted, time: .shortened))",
                            name: place.name, detail: detail, placeID: place.placeID,
                            visits: match.transitions.reversed().map(\.visit), isNextStop: match.isNextStop)
    }
}

extension TimelineMomentReader {
    struct Match: Sendable {
        let destination: UUID
        let label: String
        let count: Int
        let winner: [Transition]
        let transitions: [Transition]
        let support: Double
        let spread: TimeInterval
        let estimate: Date
        var isNextStop = true
    }

    private enum Pattern: String {
        case weeklyRoute = "每周同日 · 相同来路"
        case weeklyActivity = "每周同日 · 相同活动"
        case weekly = "每周同日"
        case weeklyArrival = "每周同日 · 不同起点到达同一地点"
        case cycle = "周期性到访"
        case route = "连续两站相同"
        case activity = "相同活动之后"
        case recent = "近期同一时段"
        case recentWeekly = "最近几周的同一天"
        case schedule = "相同工作日或周末时段"
        case daily = "相近时段"
    }

    private struct Observation {
        let day: Date
        let weight: Double
        let matches: Set<Pattern>
        let next: Transition?
    }

    private func median(_ sorted: [Date]) -> Date {
        let left = sorted[(sorted.count - 1) / 2]
        let right = sorted[sorted.count / 2]
        return left.addingTimeInterval(right.timeIntervalSince(left) / 2)
    }

    // Use completed stays at this place, independent of the next destination.
    func departureRange(rows: [Stay], origin: UUID, activity: String?, now: Date,
                        anchor: Date, arrival: Date, calendar cal: Calendar) -> [Date] {
        let elapsed = now.timeIntervalSince(anchor)
        guard elapsed >= config.stayDurationThreshold else { return [] }
        let minimum = config.habitFrequencyThreshold
        let window = Double(config.habitTimeWindow) * 60
        let today = cal.startOfDay(for: now)
        var estimates: [Date: Date] = [:]
        for row in rows where row.placeID == origin && row.endTime <= today {
            let duration = row.endTime.timeIntervalSince(row.startTime)
            let day = cal.startOfDay(for: row.startTime)
            guard duration > elapsed, estimates[day] == nil,
                  activity == nil || row.activity == activity,
                  cal.isDateInWeekend(anchor) == cal.isDateInWeekend(day),
                  let clock = correspondingTime(anchor, on: day, cal),
                  abs(clock.timeIntervalSince(row.startTime)) <= window else { continue }
            estimates[day] = anchor.addingTimeInterval(duration)
        }
        let sorted = estimates.values.sorted()
        guard minimum > 0, sorted.count >= minimum else { return [] }
        let middle = median(sorted)
        let stable = sorted.filter { abs($0.timeIntervalSince(middle)) <= window / 2 }
        guard stable.count >= minimum, let last = stable.last, last < arrival,
              Double(stable.count) >= Double(sorted.count) * config.double(forKey: "MOMENT_MIN_SUPPORT") else { return [] }
        return stable
    }

    /// Daily records can split one stay at the calendar boundary. Only the
    /// first segment has an arrival; the next day's segment is not a visit.
    private func continuedStayIDs(in rows: [Stay], calendar: Calendar) -> Set<UUID> {
        var priorPlaceEnds: [UUID: Date] = [:]
        var continuations = Set<UUID>()
        for row in rows {
            guard let place = row.placeID else { continue }
            if row.startTime == calendar.startOfDay(for: row.startTime),
               priorPlaceEnds[place] == row.startTime {
                continuations.insert(row.footprintID)
            }
            priorPlaceEnds[place] = row.endTime
        }
        return continuations
    }

    func pattern(rows: [Stay], names: [UUID: String], origin: UUID, activity: String?,
                 now: Date, calendar cal: Calendar) -> Match? {
        let today = cal.startOfDay(for: now)
        let window = Double(config.habitTimeWindow) * 60
        let horizon = config.double(forKey: "MOMENT_HORIZON_SECONDS")
        let cycle = config.int(forKey: "MOMENT_CYCLE_DAYS")
        let recentDays = config.int(forKey: "MOMENT_RECENT_DAYS")
        let minimum = config.habitFrequencyThreshold
        let threshold = config.double(forKey: "MOMENT_MIN_SUPPORT")
        let margin = config.double(forKey: "MOMENT_SUPPORT_MARGIN")
        guard minimum > 0, window > 0, horizon > 0, cycle > 0,
              config.habitDecayHalfLifeDays > 0,
              let tomorrow = cal.date(byAdding: .day, value: 1, to: today) else { return nil }
        let continuations = continuedStayIDs(in: rows, calendar: cal)
        let prior = rows.last { $0.startTime >= today && $0.endTime <= now && $0.placeID != origin }?.placeID
        let weekday = cal.component(.weekday, from: today)
        let weekend = cal.isDateInWeekend(today)
        var weeklyArrivals: [Observation] = []
        var fixed: [Observation] = []
        for (index, row) in rows.enumerated() where row.endTime <= today {
            guard !Task.isCancelled else { return nil }
            let day = cal.startOfDay(for: row.endTime)
            guard let source = row.placeID, names[source] != nil else { continue }
            let weekly = cal.component(.weekday, from: day) == weekday
            guard source == origin || weekly else { continue }
            guard let clock = correspondingTime(now, on: day, cal),
                  let age = cal.dateComponents([.day], from: day, to: today).day, age > 0 else { continue }
            let sameSchedule = cal.isDateInWeekend(day) == weekend
            let sameActivity = activity != nil && activity == row.activity
            let sameRoute = prior != nil && index > 0 && rows[index - 1].placeID == prior &&
                rows[index - 1].startTime >= day && rows[index - 1].endTime <= row.startTime
            var matches: Set<Pattern> = [.daily]
            if weekly {
                matches.insert(.weekly)
                matches.insert(.weeklyArrival)
                if sameRoute { matches.insert(.weeklyRoute) }
                if sameActivity { matches.insert(.weeklyActivity) }
            }
            if age.isMultiple(of: cycle) { matches.insert(.cycle) }
            if sameRoute { matches.insert(.route) }
            if sameActivity { matches.insert(.activity) }
            if sameSchedule {
                matches.insert(.schedule)
                if age <= recentDays { matches.insert(.recent) }
            }
            let weight = dayWeight(age: age, weekly: weekly)
            // Keep recent earlier arrivals in the sample until after the median
            // is known. Otherwise the forecast drifts later as each visit expires.
            guard row.startTime <= clock, row.endTime >= clock.addingTimeInterval(-window) else { continue }
            func transition() -> Transition? {
                guard index + 1 < rows.count else { return nil }
                let next = rows[index + 1]
                guard !continuations.contains(next.footprintID),
                      let id = next.placeID, id != origin, id != source, let name = names[id],
                      next.startTime >= row.endTime, cal.isDate(next.startTime, inSameDayAs: day),
                      let arrival = correspondingTime(next.startTime, on: today, cal),
                      arrival < tomorrow, arrival.timeIntervalSince(now) <= horizon else { return nil }
                let visit = MomentTarget.Visit(id: next.footprintID, date: next.startTime, name: name)
                return Transition(origin: source, day: day, destination: id, arrival: arrival, visit: visit,
                                  weight: weight, activity: next.activity, leaveTime: row.endTime)
            }
            let sample = Observation(day: day, weight: weight, matches: matches, next: transition())
            if weekly {
                if weeklyArrivals.last?.day == day { weeklyArrivals.removeLast() }
                weeklyArrivals.append(sample)
            }
            if source == origin {
                if fixed.last?.day == day { fixed.removeLast() }
                fixed.append(sample)
            }
        }

        func evaluate(_ observations: [Observation], _ kind: Pattern) -> Match? {
            let base = kind == .recentWeekly ? Pattern.weekly : kind
            var cohort = observations.filter { $0.matches.contains(base) }
            if kind == .recentWeekly {
                guard cohort.count > minimum else { return nil }
                cohort = Array(cohort.suffix(minimum))
            }
            guard cohort.count >= minimum else { return nil }
            let transitions = cohort.compactMap(\.next)
            let total = cohort.reduce(0.0) { $0 + $1.weight }
            guard total > 0 else { return nil }
            let groups = Dictionary(grouping: transitions, by: \.destination)
            var candidates: [Match] = []
            for (id, group) in groups where group.count >= minimum {
                if let result = score(group, id: id, kind: kind, count: cohort.count, total: total,
                                      now: now, today: today, calendar: cal, origin: origin, alternatives: transitions) {
                    candidates.append(result)
                }
            }
            return candidates.count == 1 ? candidates.first : nil
        }

        // Never add the votes of overlapping
        // cohorts. Prefer established weekly patterns over broad daily habits.
        let priorities: [[Pattern]] = [
            [.weeklyRoute, .weeklyActivity], [.recentWeekly, .weekly], [.cycle],
            [.route, .activity], [.weeklyArrival], [.recent, .schedule], [.daily]
        ]
        for kinds in priorities {
            var choices: [Match] = []
            for kind in kinds {
                let observations = kind == .weeklyArrival ? weeklyArrivals : fixed
                if let match = evaluate(observations, kind) { choices.append(match) }
            }
            guard let best = choices.max(by: {
                if $0.support == $1.support {
                    if $0.count == $1.count { return $0.spread > $1.spread }
                    return $0.count < $1.count
                }
                return $0.support < $1.support
            }) else { continue }
            if choices.contains(where: { $0.destination != best.destination && best.support - $0.support < margin }) {
                return nil
            }
            // A broad weekday routine must not override conflicting evidence
            // for this particular weekday when there are enough matching days.
            if kinds.contains(.daily) || kinds.contains(.schedule) || kinds.contains(.weeklyArrival) {
                let sameDay = fixed.filter { $0.matches.contains(.weekly) }
                if sameDay.count >= minimum {
                    let hits = sameDay.filter { $0.next?.destination == best.destination }.count
                    if Double(hits) < threshold * Double(sameDay.count) { return nil }
                }
            }
            return best
        }
        return nil
    }
}

extension TimelineMomentReader {
    private func dayWeight(age: Int, weekly: Bool) -> Double {
        let factor = weekly ? 1.0 : config.double(forKey: "MOMENT_OTHER_WEEKDAY_WEIGHT")
        return pow(0.5, Double(age) / config.habitDecayHalfLifeDays) * factor
    }

    // Both next-stop and independent arrivals must pass the same evidence checks.
    private func score(_ group: [Transition], id: UUID, kind: Pattern, count: Int, total: Double,
                       now: Date, today: Date, calendar cal: Calendar, origin: UUID? = nil,
                       alternatives: [Transition]? = nil) -> Match? {
        let minimum = config.habitFrequencyThreshold
        guard minimum > 0, group.count >= minimum, count > 0, total > 0 else { return nil }
        let center = median(group.map(\.arrival).sorted())
        let radius = Double(config.habitTimeWindow) * 60 / 2
        let consistent = group.filter { abs($0.arrival.timeIntervalSince(center)) <= radius }.sorted { $0.day < $1.day }
        if kind == .weeklyArrival {
            guard consistent.contains(where: { $0.origin == origin }),
                  consistent.contains(where: { $0.origin != origin }) else { return nil }
        }
        let recent = config.int(forKey: "MOMENT_RECENT_DAYS")
        let freshness = kind == .cycle ? max(config.int(forKey: "MOMENT_CYCLE_DAYS"), recent) : recent
        guard center > now, consistent.count >= minimum, let last = consistent.last,
              let cutoff = cal.date(byAdding: .day, value: -freshness, to: today), last.day >= cutoff else { return nil }
        let estimate = median(consistent.map(\.arrival).sorted())
        let weighted = consistent.reduce(0.0) { $0 + $1.weight } / total
        let support = min(weighted, Double(consistent.count) / Double(count))
        guard estimate > now, support >= config.double(forKey: "MOMENT_MIN_SUPPORT") else { return nil }
        let spread = consistent.reduce(0.0) { $0 + abs($1.arrival.timeIntervalSince(center)) } / Double(consistent.count)
        return Match(destination: id, label: kind.rawValue, count: count, winner: consistent,
                     transitions: alternatives ?? consistent, support: support, spread: spread,
                     estimate: estimate, isNextStop: alternatives != nil)
    }

    // Build once per calendar day and data revision. No predicted entry is used
    // as a new origin. Count unrecorded days against a routine's support.
    func recurringArrivals(rows: [Stay], names: [UUID: String], today: Date, day: Date,
                           calendar cal: Calendar) -> [Match] {
        guard let first = rows.first, first.startTime < today else { return [] }
        let weekday = cal.component(.weekday, from: day)
        let weekend = cal.isDateInWeekend(day)
        var weights: [Date: Double] = [:]
        var weekly = Set<Date>()
        var date = cal.startOfDay(for: first.startTime)
        while date < today {
            let same = cal.component(.weekday, from: date) == weekday
            if same || cal.isDateInWeekend(date) == weekend {
                let age = cal.dateComponents([.day], from: date, to: today).day ?? 0
                weights[date] = dayWeight(age: age, weekly: same)
                if same { weekly.insert(date) }
            }
            guard let following = cal.date(byAdding: .day, value: 1, to: date), following > date else { break }
            date = following
        }
        let continuations = continuedStayIDs(in: rows, calendar: cal)
        var grouped: [UUID: [Transition]] = [:]
        for row in rows where row.startTime < today && !continuations.contains(row.footprintID) {
            guard !Task.isCancelled else { return [] }
            let source = cal.startOfDay(for: row.startTime)
            guard let weight = weights[source], let id = row.placeID, let name = names[id],
                  let arrival = correspondingTime(row.startTime, on: day, cal) else { continue }
            let visit = MomentTarget.Visit(id: row.footprintID, date: row.startTime, name: name)
            grouped[id, default: []].append(Transition(origin: nil, day: source, destination: id,
                arrival: arrival, visit: visit, weight: weight, activity: row.activity, leaveTime: nil))
        }
        let window = Double(config.habitTimeWindow) * 60
        var results: [Match] = []
        for kind in [Pattern.weekly, .schedule] {
            let cohort = kind == .weekly ? weights.filter { weekly.contains($0.key) } : weights
            let total = cohort.values.reduce(0, +)
            for (id, visits) in grouped {
                let sorted = visits.filter { cohort[$0.day] != nil }.sorted { $0.arrival < $1.arrival }
                var index = 0
                while index < sorted.count {
                    let start = sorted[index].arrival
                    var seen = Set<Date>()
                    var cluster: [Transition] = []
                    while index < sorted.count && sorted[index].arrival.timeIntervalSince(start) <= window {
                        let item = sorted[index]
                        if seen.insert(item.day).inserted { cluster.append(item) }
                        index += 1
                    }
                    if let match = score(cluster, id: id, kind: kind, count: cohort.count, total: total,
                                         now: day.addingTimeInterval(-1), today: today, calendar: cal) {
                        results.append(match)
                    }
                }
            }
        }
        return results
    }

    func orderedForecasts(immediate: Match?, later: [Match], now: Date, origin: UUID) -> [Match] {
        let spacing = config.double(forKey: "MOMENT_ARRIVAL_SPACING_SECONDS")
        let tolerance = Double(config.habitTimeWindow) * 60 / 2
        let margin = config.double(forKey: "MOMENT_SUPPORT_MARGIN")
        func eligible(_ match: Match) -> Bool {
            match.destination != origin && match.estimate > now
        }
        let sorted = later.filter(eligible).sorted {
            if $0.estimate == $1.estimate { return $0.support > $1.support }
            return $0.estimate < $1.estimate
        }
        var result: [Match] = []
        if let immediate, eligible(immediate) { result.append(immediate) }
        for candidate in sorted {
            if let previous = result.last {
                guard candidate.estimate.timeIntervalSince(previous.estimate) >= spacing else { continue }
            }
            if sorted.contains(where: { other in
                guard abs(other.estimate.timeIntervalSince(candidate.estimate)) < spacing else { return false }
                if other.label != candidate.label { return other.label == Pattern.weekly.rawValue }
                return other.destination != candidate.destination && candidate.support - other.support < margin
            }) { continue }
            if result.contains(where: { $0.destination == candidate.destination &&
                abs($0.estimate.timeIntervalSince(candidate.estimate)) <= tolerance }) { continue }
            result.append(candidate)
        }
        return result
    }
}
