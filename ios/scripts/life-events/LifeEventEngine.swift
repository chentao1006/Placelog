import Foundation
import CoreLocation

struct LifeEventCoordinate: Codable, Equatable {
    let latitude: Double
    let longitude: Double

    func isNear(_ other: LifeEventCoordinate, meters: Double) -> Bool {
        let first = CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
        let second = CLLocationCoordinate2D(latitude: other.latitude, longitude: other.longitude)
        guard CLLocationCoordinate2DIsValid(first), CLLocationCoordinate2DIsValid(second),
              (first.latitude != 0 || first.longitude != 0),
              (second.latitude != 0 || second.longitude != 0) else { return false }
        return CLLocation(latitude: first.latitude, longitude: first.longitude)
            .distance(from: CLLocation(latitude: second.latitude, longitude: second.longitude)) <= meters
    }
}

/// Phase-one boundary: plain value snapshots in; event references and diagnostics out.
/// Never import SwiftData here. Time values are Unix seconds, distance is meters.
struct LifeEventSegment: Codable, Equatable {
    enum Kind: String, Codable { case stay, transport }
    enum Anchor: String, Codable { case home, work, school, lodging, custom }
    let id: String
    let kind: Kind
    var start: Double
    var end: Double
    var placeID: String? = nil
    var placeName: String? = nil
    // Explicit boundaries supplied by callers that already know them.
    var anchor: Anchor? = nil
    // Optional source metadata. Matching a return only requires the stable ID.
    var confirmedPlace: Bool? = nil
    var activityName: String? = nil
    // Only true when the caller can establish that the activity is user-confirmed.
    var activityConfirmed: Bool? = nil
    // Explicit parking, transfer, waiting, etc. Never derived from duration alone.
    var auxiliary: Bool? = nil
    var mode: String? = nil
    var distanceMeters: Double? = nil
    var active: Bool? = nil
    var reliable: Bool? = nil
    var recordedActivityCategory: String? = nil
    var recordedActivityTypeID: UUID? = nil
    var photoAssetIDs: [String]? = nil
    var startCoordinate: LifeEventCoordinate? = nil
    var endCoordinate: LifeEventCoordinate? = nil
    // Stored handoffs explicitly tied to a stable stay. They are not GPS
    // samples and cannot validate movement or connect two transport records.
    var startStayBoundary: LifeEventCoordinate? = nil
    var endStayBoundary: LifeEventCoordinate? = nil
    var lastObservedTime: Double? = nil

    var isAnchor: Bool { kind == .stay && anchor != nil && placeID?.isEmpty == false }
    var duration: Double { end - start }
    var safeCategory: String? { recordedActivityCategory?.trimmingCharacters(in: .whitespacesAndNewlines).nonEmpty }
    var safePlace: String? { placeName?.trimmingCharacters(in: .whitespacesAndNewlines).nonEmpty }
    var safeActivity: String? {
        activityConfirmed == true ? activityName?.trimmingCharacters(in: .whitespacesAndNewlines).nonEmpty : nil
    }
}

private extension String {
    var nonEmpty: String? { isEmpty ? nil : self }
}

struct LifeEventPolicy {
    let observedGap: Double
    let minimumUnlabeledStay: Double
    let locationLinkedGap: Double
    let reconnectDistance: Double
    let stableStayHandoffGap: Double
    let shortStayGap: Double
    let gapFillingDistance: Double
    let walkingSpeedLimit: Double

    static let configKeys = [
        "TRANSPORT_ADJACENCY_TOLERANCE", "STAY_DURATION_THRESHOLD",
        "TRANSPORT_MERGE_GAP_TOLERANCE", "GAP_FILL_RECONNECT_DISTANCE",
        "TRANSPORT_MAX_GAP_THRESHOLD", "SHORT_GAP_THRESHOLD", "GAP_FILLING_MAX_DISTANCE", "WALKING_IMPOSSIBLE_SPEED"
    ]

    init(dictionary: [String: Any]) throws {
        func seconds(_ key: String) throws -> Double {
            guard let value = (dictionary[key] as? NSNumber)?.doubleValue,
                  value.isFinite, value > 0 else { throw Failure.missingConfig(key) }
            return value
        }
        // Use the existing movement continuity and stay-recognition thresholds.
        observedGap = try seconds("TRANSPORT_ADJACENCY_TOLERANCE")
        minimumUnlabeledStay = try seconds("STAY_DURATION_THRESHOLD")
        locationLinkedGap = try seconds("TRANSPORT_MERGE_GAP_TOLERANCE")
        reconnectDistance = try seconds("GAP_FILL_RECONNECT_DISTANCE")
        stableStayHandoffGap = try seconds("TRANSPORT_MAX_GAP_THRESHOLD")
        shortStayGap = try seconds("SHORT_GAP_THRESHOLD")
        gapFillingDistance = try seconds("GAP_FILLING_MAX_DISTANCE")
        walkingSpeedLimit = try seconds("WALKING_IMPOSSIBLE_SPEED") / 3.6
    }

    enum Failure: Error { case missingConfig(String) }
}

struct LifeEventGroupingCandidate: Sendable {
    let id: String
    let isTransport: Bool
    let start: Double
    let end: Double
}

struct LifeEventGroupingEdits: Codable, Equatable, Sendable {
    struct Group: Codable, Equatable, Sendable {
        let id: String
        let memberIDs: [String]
        var keepsAvailableMembers: Bool? = nil
    }

    enum Change: Sendable {
        case group(Set<String>)
        case split(members: [String], startingAt: Set<String>)
        case ungroup(Set<String>)
    }

    struct InvalidSelection: LocalizedError {
        let errorDescription: String?
        init(_ message: String) { errorDescription = Bundle.main.localizedString(forKey: message, value: message, table: nil) }
    }

    var groups: [Group] = []
    var ungroupedIDs: Set<String> = []

    mutating func apply(_ change: Change, timeline: [LifeEventGroupingCandidate]) throws {
        switch change {
        case .ungroup(let ids):
            for group in groups where group.keepsAvailableMembers == true && !ids.isDisjoint(with: group.memberIDs) {
                // Also respect the explicit ungroup if an unavailable source later comes back.
                ungroupedIDs.formUnion(group.memberIDs)
            }
            removeGroups(containing: ids)
            ungroupedIDs.formUnion(ids)
        case .split(let members, let startingAt):
            let memberSet = Set(members)
            let saved = groups.first { $0.keepsAvailableMembers == true && memberSet.isSubset(of: Set($0.memberIDs)) }
            let timelineIDs = timeline.map(\.id)
            let currentMembers = saved == nil
                ? timelineIDs.firstIndex(of: members.first ?? "").map { Array(timelineIDs.dropFirst($0).prefix(members.count)) }
                : timelineIDs.filter { memberSet.contains($0) }
            guard members.count >= 2, memberSet.count == members.count,
                  !startingAt.isEmpty, startingAt.isSubset(of: Set(members.dropFirst())),
                  currentMembers == members else {
                throw InvalidSelection("出行的记录有变化，请重新打开后选择拆分位置。")
            }
            var pieces: [[String]] = []
            var current: [String] = []
            for id in members {
                if startingAt.contains(id) {
                    pieces.append(current)
                    current = []
                }
                current.append(id)
            }
            pieces.append(current)
            replaceGroups(containing: memberSet, with: pieces, keepsAvailableMembers: saved?.keepsAvailableMembers)
        case .group(let selected):
            let matches = timeline.indices.filter { selected.contains(timeline[$0].id) }
            guard selected.count >= 2, matches.count == selected.count,
                  let first = matches.first, let last = matches.last else {
                throw InvalidSelection("请至少选择两条当天的记录。")
            }
            let members = timeline[first...last]
            guard members.allSatisfy({ $0.isTransport || selected.contains($0.id) }) else {
                throw InvalidSelection("请选上起止之间的所有足迹。中间的交通会自动纳入。")
            }
            guard members.allSatisfy({ $0.start.isFinite && $0.end.isFinite && $0.end > $0.start }) else {
                throw InvalidSelection("所选记录中有无效的起止时间。")
            }
            let ids = members.map(\.id)
            replaceGroups(containing: Set(ids), with: [ids])
        }
    }

    /// Editing an activity confirms its exact membership, not just a suggestion's label.
    /// Never overwrite a newer explicit grouping/split/ungroup with a stale edit sheet.
    mutating func preserveEditedEvent(id: String, members: [String], wasManual: Bool) throws -> String {
        let ids = Set(members)
        guard !members.isEmpty, ids.count == members.count, ungroupedIDs.isDisjoint(with: ids) else {
            throw InvalidSelection("这次出行已变更，请重新打开后编辑。")
        }
        let groupID = wasManual ? id : "edited:" + id
        if let index = groups.firstIndex(where: { $0.id == groupID }) {
            guard ids.isSubset(of: Set(groups[index].memberIDs)) else {
                throw InvalidSelection("这次出行已变更，请重新打开后编辑。")
            }
            groups[index].keepsAvailableMembers = true
        } else {
            guard !wasManual, !groups.contains(where: { !ids.isDisjoint(with: $0.memberIDs) }) else {
                throw InvalidSelection("这次出行已变更，请重新打开后编辑。")
            }
            groups.append(Group(id: groupID, memberIDs: members, keepsAvailableMembers: true))
        }
        return groupID
    }

    private mutating func removeGroups(containing ids: Set<String>) {
        groups.removeAll { group in group.memberIDs.contains { ids.contains($0) } }
    }

    private mutating func replaceGroups(containing ids: Set<String>, with pieces: [[String]],
                                        keepsAvailableMembers: Bool? = nil) {
        removeGroups(containing: ids)
        ungroupedIDs.subtract(ids)
        groups.append(contentsOf: pieces.map {
            Group(id: "manual:" + UUID().uuidString, memberIDs: $0, keepsAvailableMembers: keepsAvailableMembers)
        })
    }
}

struct LifeEventReport: Codable, Equatable {
    struct Event: Codable, Equatable {
        enum Kind: String, Codable { case anchorToAnchor, singleDestination, multipleDestinations, walkingOuting, cyclingOuting, outing }
        enum Confidence: String, Codable { case high, moderate }
        let id: String
        let kind: Kind
        let title: String
        let inferredActivityTypeID: UUID?
        let start: Double
        let end: Double
        let ongoing: Bool
        let memberIDs: [String]
        let originPlaceID: String?
        let endPlaceID: String?
        let destinationPlaceID: String?
        let destinationName: String?
        let primaryFootprintID: String?
        let isManualGroup: Bool?
        var correctionKey: String { isManualGroup == true ? id : (primaryFootprintID ?? id) }
        let footprintCount: Int
        let transportCount: Int
        let photoAssetIDs: [String]
        let elapsedSeconds: Double
        let movingSeconds: Double
        let stoppedSeconds: Double
        let unobservedSeconds: Double
        // No partial distance presented as total. Absent if any leg is missing distance.
        let distanceMeters: Double?
        let confidence: Confidence
        let evidence: [String]
    }
    struct Unassigned: Codable, Equatable {
        let id: String
        let reason: String
    }
    let events: [Event]
    let unassigned: [Unassigned]
}

struct LifeEventEngine {
    let policy: LifeEventPolicy

    static func outingTitle(_ name: String?, chinese: Bool) -> String {
        let generic = Bundle.main.localizedString(forKey: "出行",
                                                  value: chinese ? "出行" : "Outing", table: nil)
        guard let name else { return generic }
        let stem = chinese && name.hasPrefix("外出") ? String(name.dropFirst(2)) : name
        if stem.isEmpty || stem.caseInsensitiveCompare(generic) == .orderedSame { return generic }
        let format = Bundle.main.localizedString(forKey: "%@出行", value: chinese ? "%@出行" : "%@ Outing", table: nil)
        let parts = format.components(separatedBy: "%@")
        guard parts.count == 2 else { return stem }
        if stem.lowercased().hasPrefix(parts[0].lowercased()) && stem.lowercased().hasSuffix(parts[1].lowercased()) {
            return stem
        }
        return String(format: format, stem)
    }

    private static func categoryStem(_ category: String, chinese: Bool) -> String? {
        let suffix = chinese ? "活动" : " activity"
        var stem = category
        while stem.lowercased().hasSuffix(suffix) {
            stem = String(stem.dropLast(suffix.count)).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return stem.nonEmpty
    }

    private struct ActivityDuration {
        let name: String
        var seconds: Double
        var coveredUntil: Double
        let first: LifeEventSegment
        var longest: LifeEventSegment
    }

    /// All callers pass chronological rows. Take the union of intervals
    /// so an overlapping route or stay never inflates the activity totals.
    private func coveredSeconds(_ rows: [LifeEventSegment]) -> Double {
        var end = -Double.infinity
        var seconds = 0.0
        for row in rows where row.end > end {
            seconds += row.end - max(row.start, end)
            end = row.end
        }
        return seconds
    }

    private func rankedActivities(in stops: [LifeEventSegment], chinese: Bool) -> [ActivityDuration] {
        var byName: [String: ActivityDuration] = [:]
        for stop in stops where stop.auxiliary != true {
            guard let category = stop.safeCategory, let name = Self.categoryStem(category, chinese: chinese) else { continue }
            let key = name.folding(options: [.caseInsensitive, .widthInsensitive], locale: nil)
            if var entry = byName[key] {
                entry.seconds += max(0, stop.end - max(stop.start, entry.coveredUntil))
                entry.coveredUntil = max(entry.coveredUntil, stop.end)
                if stop.duration > entry.longest.duration { entry.longest = stop }
                byName[key] = entry
            } else {
                byName[key] = ActivityDuration(name: name, seconds: stop.duration, coveredUntil: stop.end, first: stop, longest: stop)
            }
        }
        // Ties prefer the first recorded type, not Dictionary iteration order.
        return byName.values.sorted {
            if $0.seconds != $1.seconds { return $0.seconds > $1.seconds }
            if $0.first.start != $1.first.start { return $0.first.start < $1.first.start }
            return $0.first.id < $1.first.id
        }
    }

    func recognize(_ input: [LifeEventSegment], chinese: Bool = true,
                   grouping: LifeEventGroupingEdits = .init()) -> LifeEventReport {
        typealias Event = LifeEventReport.Event
        let byID = Dictionary(grouping: input, by: \.id)
        var excluded: [String: String] = [:]
        var distinctRows: [LifeEventSegment] = []
        for group in byID.values {
            guard let row = group.first else { continue }
            if !group.allSatisfy({ $0 == row }) {
                excluded[row.id] = "conflictingDuplicateID"
                // Every conflicting occurrence is an explicit boundary.
                distinctRows.append(contentsOf: group)
            } else {
                distinctRows.append(row)
                if row.id.isEmpty || !row.start.isFinite || !row.end.isFinite || !row.duration.isFinite || row.end <= row.start {
                    excluded[row.id] = "invalidSource"
                } else if row.reliable == false {
                    excluded[row.id] = "unreliableSource"
                }
            }
        }
        var rows = distinctRows.sorted {
            let lhs = $0.start.isFinite ? $0.start : -.infinity
            let rhs = $1.start.isFinite ? $1.start : -.infinity
            return lhs == rhs ? $0.id < $1.id : lhs < rhs
        }

        func endpointsMeet(_ previous: LifeEventSegment, _ next: LifeEventSegment, within limit: Double? = nil) -> Bool {
            let end = next.kind == .stay ? previous.endStayBoundary ?? previous.endCoordinate : previous.endCoordinate
            let start = previous.kind == .stay ? next.startStayBoundary ?? next.startCoordinate : next.startCoordinate
            guard let end, let start else { return false }
            return end.isNear(start, meters: limit ?? policy.reconnectDistance)
        }
        // Manual groups use the original intervals. Ordinary recognition may
        // trim only a verified handoff in its derived snapshot.
        let manualSourceRows = grouping.groups.isEmpty ? nil : rows
        var projectedIDs = Set<String>()
        for i in rows.indices.dropFirst() {
            let left = rows[i - 1], right = rows[i]
            let overlap = left.end - right.start
            guard excluded[left.id] == nil, excluded[right.id] == nil,
                  left.kind != right.kind, overlap > 0, endpointsMeet(left, right) else { continue }
            if left.kind == .transport, left.endStayBoundary != nil, overlap <= policy.stableStayHandoffGap,
               let observedEnd = left.lastObservedTime, observedEnd > left.start, observedEnd <= right.start {
                // Proven empty tail: the last actual sample and stored
                // handoff both precede the stay. Keep the intervening time unknown.
                rows[i - 1].end = observedEnd
                projectedIDs.insert(left.id)
            } else if overlap > policy.observedGap {
                continue
            } else if left.kind == .transport, right.start > left.start {
                rows[i - 1].end = right.start
                projectedIDs.insert(left.id)
            } else if right.kind == .transport, left.end < right.end {
                rows[i].start = left.end
                projectedIDs.insert(right.id)
            }
        }

        // Remaining overlaps with no verified handoff are rejected by
        // automatic inference; an explicit manual group can still include them.
        let intervals = rows.filter {
            $0.start.isFinite && $0.end.isFinite && $0.end > $0.start
        }.sorted {
            if $0.start != $1.start { return $0.start < $1.start }
            if $0.end != $1.end { return $0.end < $1.end }
            return $0.id < $1.id
        }
        var furthest: LifeEventSegment? = nil
        for row in intervals {
            if let previous = furthest, previous.id != row.id, row.start < previous.end {
                if excluded[previous.id] == nil { excluded[previous.id] = "overlappingSources" }
                if excluded[row.id] == nil { excluded[row.id] = "overlappingSources" }
            }
            if row.end > (furthest?.end ?? -.infinity) { furthest = row }
        }

        var manualGroups: [Int: (indices: [Int], groupID: String)] = [:]
        var manualIndices = Set<Int>()
        var indexByID: [String: Int] = [:]
        for (index, row) in rows.enumerated() where excluded[row.id] == nil
            || excluded[row.id] == "unreliableSource" || excluded[row.id] == "overlappingSources" {
            indexByID[row.id] = index
        }
        for group in grouping.groups {
            let available = group.memberIDs.compactMap { indexByID[$0] }
            let keepsAvailable = group.keepsAvailableMembers == true
            let indices = keepsAvailable ? available.sorted() : available
            guard let first = indices.first, let last = indices.last, first <= last,
                  keepsAvailable || (indices.count == group.memberIDs.count && indices.elementsEqual(first...last)),
                  manualIndices.isDisjoint(with: indices)
            else { continue }
            manualGroups[first] = (indices, group.id)
            manualIndices.formUnion(indices)
        }

        // Match repeated place IDs, never display names. A return needs movement.
        var lastVisit: [String: (index: Int, leg: Int)] = [:]
        var returns: [(from: Int, to: Int)] = []
        var leg = 0
        for (index, row) in rows.enumerated() {
            guard excluded[row.id] == nil, !manualIndices.contains(index),
                  !grouping.ungroupedIDs.contains(row.id) else {
                lastVisit.removeAll(keepingCapacity: true)
                continue
            }
            if row.kind == .transport {
                leg += 1
            } else if let placeID = row.placeID?.nonEmpty {
                if let previous = lastVisit[placeID], previous.leg < leg {
                    returns.append((previous.index, index))
                }
                lastVisit[placeID] = (index, leg)
            }
        }
        // A → B → B → A is one outing. For crossing returns (A → B → A → B)
        // prefer the longer endpoint stay. Consecutive outings can share an endpoint.
        var outer: [(from: Int, to: Int)] = []
        for pair in returns.sorted(by: { $0.from < $1.from }) {
            if ((pair.from + 1)..<pair.to).contains(where: { rows[$0].isAnchor }) { continue }
            if let prior = outer.last, pair.from < prior.to {
                guard pair.to > prior.to,
                      max(rows[pair.from].duration, rows[pair.to].duration) >
                      max(rows[prior.from].duration, rows[prior.to].duration) else { continue }
                outer.removeLast()
            }
            outer.append(pair)
        }
        for (from, to) in outer {
            if rows[from].anchor == nil { rows[from].anchor = .custom }
            if rows[to].anchor == nil { rows[to].anchor = .custom }
        }

        var events: [Event] = []
        var origin: LifeEventSegment?
        var previous: LifeEventSegment?
        var members: [LifeEventSegment] = []
        var hasLocationLinkedGap = false
        var tentativeLink: (start: Int, hadLinkedGap: Bool)?

        func isLinkedAnchorEdge(_ previous: LifeEventSegment, _ next: LifeEventSegment) -> Bool {
            ((previous.isAnchor && next.kind == .transport) ||
             (next.isAnchor && previous.kind == .transport)) && endpointsMeet(previous, next)
        }
        func isStableStayHandoff(_ previous: LifeEventSegment, _ next: LifeEventSegment) -> Bool {
            if previous.kind == .stay && next.kind == .transport, next.startStayBoundary != nil {
                return endpointsMeet(previous, next)
            }
            if previous.kind == .transport && next.kind == .stay, previous.endStayBoundary != nil {
                return endpointsMeet(previous, next)
            }
            return false
        }

        func word(_ zh: String, _ en: String) -> String {
            Bundle.main.localizedString(forKey: zh, value: chinese ? zh : en, table: nil)
        }

        func outing(_ name: String? = nil) -> String {
            Self.outingTitle(name, chinese: chinese)
        }

        func close(at destination: LifeEventSegment?, rightBreak: String? = nil,
                   atEnd: Bool = false, manualGroupID: String? = nil) {
            defer {
                members.removeAll(keepingCapacity: true)
                hasLocationLinkedGap = false
                tentativeLink = nil
            }
            guard !members.isEmpty else { return }
            // Only the suffix after a weak link depends on a confirmed return.
            var destination = destination
            var rightBreak = rightBreak
            if let link = tentativeLink, destination == nil || origin?.placeID != destination?.placeID {
                rightBreak = rightBreak ?? "unconfirmedRoundTrip"
                for row in members[link.start...] { excluded[row.id] = rightBreak }
                members.removeSubrange(link.start...)
                hasLocationLinkedGap = link.hadLinkedGap
                destination = nil
            }
            let closed = origin != nil && destination != nil
            let originID = origin?.placeID
            let destinationID = destination?.placeID
            // A break ends the run, but cannot undo a stay between two observed legs.
            let outbound = members.firstIndex { $0.kind == .transport }
            let lastLeg = members.lastIndex { $0.kind == .transport }
            if let rightBreak, outbound == lastLeg {
                for row in members { excluded[row.id] = rightBreak }
                return
            }
            // A complete return also owns stops before the first or after the last
            // recorded leg. Open fragments still need transport on both sides.
            if manualGroupID == nil, !(closed && originID == destinationID),
               let outbound, let inbound = lastLeg {
                for index in members.indices where index < outbound || index > inbound {
                    excluded[members[index].id] = "unbracketedStay"
                }
                members.removeSubrange((inbound + 1)..<members.endIndex)
                members.removeFirst(outbound)
            }
            guard let first = members.first, let last = members.last else { return }
            let transports = members.filter { $0.kind == .transport }
            let stops = members.filter { $0.kind == .stay }
            let primary = stops.filter {
                $0.auxiliary != true && ($0.safeActivity != nil || $0.safeCategory != nil ||
                  ($0.duration >= policy.minimumUnlabeledStay && ($0.placeID?.isEmpty == false || $0.safePlace != nil)))
            }
            let active = atEnd && rightBreak == nil && destination == nil && last.active == true

            let stayIdentity: (LifeEventSegment) -> String = { row in
                if let id = row.placeID?.nonEmpty {
                    // Distinct recorded addresses sharing one matched POI are not
                    // automatically a single named destination.
                    return "id:" + id + "|" + (row.safePlace ?? "")
                }
                // Display names are not stable identifiers across different addresses.
                return "segment:" + row.id
            }
            let sites = Set(primary.map(stayIdentity))
            let activities = Set(primary.compactMap { $0.safeActivity })
            let multi = sites.count > 1 || activities.count > 1
            let allWalk = !transports.isEmpty && transports.allSatisfy { $0.mode == "slow" }
            let allBike = !transports.isEmpty && transports.allSatisfy { $0.mode == "bicycle" }
            var reasons = [manualGroupID != nil ? "userGroupedRecords" : "continuousObservedSegments"]
            if closed { reasons.append(originID == destinationID ? "sameConfirmedAnchor" : "differentConfirmedAnchors") }
            if active { reasons.append("liveSourceMarkedActive") }
            if !activities.isEmpty { reasons.append("userConfirmedActivity") }
            if hasLocationLinkedGap { reasons.append("linkedEndpointsAcrossGap") }
            if tentativeLink != nil && closed { reasons.append("shortMissingConnectionInConfirmedRoundTrip") }
            let normalizedHandoff = members.contains { projectedIDs.contains($0.id) }
            if normalizedHandoff { reasons.append("alignedTransportHandoff") }
            if multi { reasons.append("multiplePrimaryStopsOrActivities") }
            guard manualGroupID != nil || (!transports.isEmpty && (closed || !primary.isEmpty || (active && origin != nil))) else {
                let reason = transports.isEmpty ? "noMovementEvidence" : "missingAnchorOrPrimaryEvidence"
                for row in members { excluded[row.id] = reason }
                return
            }

            let anchorChange = closed && originID != destinationID
            let ranked = rankedActivities(in: stops, chinese: chinese)
            let leading = ranked.first
            let main = primary.first(where: { $0.safeActivity != nil }) ?? primary.first
            let kind: Event.Kind
            let title: String
            let mainID: String?
            var placeTitle: String?
            if let leading {
                kind = multi ? .multipleDestinations : .singleDestination
                title = outing(ranked.map(\.name).joined(separator: chinese ? "" : " & "))
                mainID = leading.longest.placeID
                placeTitle = leading.longest.safePlace
                reasons.append("leadingActivityByTotalStayDuration")
            } else if multi {
                kind = .multipleDestinations
                title = outing()
                mainID = nil
            } else if let main {
                kind = .singleDestination
                title = outing(main.safeActivity)
                mainID = main.placeID
                placeTitle = main.safePlace
            } else if anchorChange {
                kind = .anchorToAnchor
                title = word("地点间出行", "Outing Between Places"); mainID = destinationID
                placeTitle = destination?.safePlace
            } else if active {
                kind = .outing; title = word("出行中", "Outing in Progress"); mainID = nil
            } else if allWalk {
                kind = .walkingOuting; title = outing(word("步行", "Walking")); mainID = nil
                reasons.append("walkingLegsOnly")
            } else if allBike {
                kind = .cyclingOuting; title = outing(word("骑行", "Cycling")); mainID = nil
                reasons.append("bicycleLegsOnly")
            } else {
                kind = .outing; title = outing(); mainID = nil
            }
            let stopped = coveredSeconds(stops)
            let moving = max(0, coveredSeconds(members) - stopped)
            let eventEnd = members.reduce(first.end) { max($0, $1.end) }
            let elapsed = eventEnd - first.start
            let distances = transports.compactMap { row in
                row.distanceMeters.flatMap { $0.isFinite && $0 > 0 ? $0 : nil }
            }
            let distance = distances.reduce(0, +)
            let confidence: Event.Confidence = closed && !multi && !hasLocationLinkedGap && !normalizedHandoff
                && !activities.isEmpty ? .high : .moderate
            var seenPhotos = Set<String>()
            let photoIDs = stops.flatMap { $0.photoAssetIDs ?? [] }.filter {
                !$0.isEmpty && seenPhotos.insert($0).inserted
            }
            events.append(Event(id: manualGroupID ?? first.id, kind: kind, title: title,
                                inferredActivityTypeID: leading?.longest.recordedActivityTypeID,
                                start: first.start, end: eventEnd,
                                ongoing: active, memberIDs: members.map(\.id), originPlaceID: originID,
                                endPlaceID: destinationID, destinationPlaceID: mainID, destinationName: placeTitle,
                                primaryFootprintID: kind == .singleDestination ? (main?.id ?? leading?.first.id) : leading?.first.id,
                                isManualGroup: manualGroupID != nil ? true : nil,
                                footprintCount: stops.count, transportCount: transports.count, photoAssetIDs: photoIDs,
                                elapsedSeconds: elapsed, movingSeconds: moving, stoppedSeconds: stopped,
                                unobservedSeconds: max(0, elapsed - moving - stopped),
                                distanceMeters: !distances.isEmpty && distances.count == transports.count && distance.isFinite ? distance : nil,
                                confidence: confidence, evidence: reasons))
        }
        for (index, row) in rows.enumerated() {
            if let manual = manualGroups[index] {
                close(at: nil)
                origin = nil; previous = nil
                members = manual.indices.map { (manualSourceRows ?? rows)[$0] }
                for member in members { excluded[member.id] = nil }
                close(at: nil, manualGroupID: manual.groupID)
                continue
            }
            if manualIndices.contains(index) { continue }
            if grouping.ungroupedIDs.contains(row.id) {
                close(at: nil)
                origin = nil; previous = nil
                if excluded[row.id] == nil { excluded[row.id] = "userUngrouped" }
                continue
            }
            if excluded[row.id] != nil {
                close(at: nil, rightBreak: "adjacentInvalidSource")
                origin = nil; previous = nil
                continue
            }
            if let previous, row.start - previous.end > policy.observedGap {
                let gap = row.start - previous.end
                if isLinkedAnchorEdge(previous, row) {
                    // The event starts and ends at its observed members, not
                    // at the outside timestamps of a long anchor stay.
                    hasLocationLinkedGap = true
                } else if gap <= policy.stableStayHandoffGap && isStableStayHandoff(previous, row) {
                    // A persisted stay handoff is stronger than a nearby GPS fix.
                    hasLocationLinkedGap = true
                } else if previous.kind == .stay, row.kind == .stay,
                          gap <= policy.shortStayGap,
                          endpointsMeet(previous, row, within: min(policy.gapFillingDistance, gap * policy.walkingSpeedLimit)) {
                    // The two stays can be connected without inventing a route
                    // or counting this unobserved interval as transport.
                    hasLocationLinkedGap = true
                } else if gap <= policy.locationLinkedGap && endpointsMeet(previous, row) {
                    hasLocationLinkedGap = true
                } else if origin != nil, !members.isEmpty, gap <= policy.locationLinkedGap,
                          previous.kind == .stay || row.kind == .stay,
                          endpointsMeet(previous, row, within: min(policy.gapFillingDistance + policy.gapFillingDistance,
                                                                   gap * policy.walkingSpeedLimit)) {
                    // Wider proximity is only indirect evidence. Each end
                    // gets the existing gap-distance budget, and the
                    // activity must actually close at the original saved place.
                    tentativeLink = tentativeLink ?? (members.count, hasLocationLinkedGap)
                    hasLocationLinkedGap = true
                } else {
                    close(at: nil, rightBreak: "observationGap")
                    origin = nil
                }
            }
            if row.isAnchor {
                close(at: row)
                origin = row
                excluded[row.id] = "anchorBoundary"
            } else {
                members.append(row)
            }
            previous = row
        }
        close(at: nil, atEnd: true)
        return LifeEventReport(events: events, unassigned: excluded.keys.sorted().compactMap {
            id in excluded[id].map { LifeEventReport.Unassigned(id: id, reason: $0) }
        })
    }
}

/// Edits belong to a rendered event, not its Footprint or TransportRecord members.
struct LifeEventCorrection: Codable, Equatable, Sendable {
    let title: String?
    let activityID: UUID?

    init(title: String, activityID: UUID?) {
        self.title = title.trimmingCharacters(in: .whitespacesAndNewlines).nonEmpty
        self.activityID = activityID
    }

    var isAutomatic: Bool { title == nil && activityID == nil }
}

actor LifeEventCorrectionStore {
    static let shared = LifeEventCorrectionStore()
    private let key = "timelineLifeEventCorrections.v1"
    private var cache: [String: LifeEventCorrection]?
    private let groupingKey = "timelineLifeEventGrouping.v1"
    private var groupingCache: [Date: LifeEventGroupingEdits]?
    private let defaults: UserDefaults

    init(suiteName: String? = nil) {
        defaults = suiteName.flatMap { UserDefaults(suiteName: $0) } ?? .standard
    }

    func readGrouping() throws -> [Date: LifeEventGroupingEdits] {
        if let groupingCache { return groupingCache }
        let stored = try defaults.data(forKey: groupingKey).map {
            try JSONDecoder().decode([Date: LifeEventGroupingEdits].self, from: $0)
        } ?? [:]
        groupingCache = stored
        return stored
    }

    func updateGrouping(for date: Date, change: LifeEventGroupingEdits.Change,
                        timeline: [LifeEventGroupingCandidate] = []) throws {
        var all = try readGrouping()
        var day = all[date] ?? .init()
        try day.apply(change, timeline: timeline)
        all[date] = day
        defaults.set(try JSONEncoder().encode(all), forKey: groupingKey)
        groupingCache = all
    }

    func read() throws -> [String: LifeEventCorrection] {
        if let cache { return cache }
        let result: [String: LifeEventCorrection]
        if let data = defaults.data(forKey: key) {
            // Do not treat an unreadable store as empty and overwrite existing edits.
            result = try JSONDecoder().decode([String: LifeEventCorrection].self, from: data)
        } else {
            result = [:]
        }
        cache = result
        return result
    }

    @discardableResult
    func save(_ value: LifeEventCorrection, for id: String, on date: Date, eventID: String,
              members: [String], wasManual: Bool) throws -> (corrections: [String: LifeEventCorrection], groupID: String?) {
        var next = try read()
        var grouping: [Date: LifeEventGroupingEdits]?
        var groupID: String?
        if !value.isAutomatic {
            var all = try readGrouping()
            var day = all[date] ?? .init()
            groupID = try day.preserveEditedEvent(id: eventID, members: members, wasManual: wasManual)
            all[date] = day
            grouping = all
        }
        next[id] = nil
        next[groupID ?? id] = value.isAutomatic ? nil : value
        let encoder = JSONEncoder()
        let data = try encoder.encode(next)
        // Encode both before writing so a serialization failure leaves both stores intact.
        if let grouping {
            defaults.set(try encoder.encode(grouping), forKey: groupingKey)
            groupingCache = grouping
        }
        defaults.set(data, forKey: key)
        cache = next
        return (next, groupID)
    }
}
