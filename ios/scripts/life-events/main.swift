import Foundation

struct FixtureCase: Codable {
    let name: String
    let rows: [LifeEventSegment]
    let expectedKinds: [LifeEventReport.Event.Kind]
    let expectedMembers: [[String]]
    var expectedTitles: [String]? = nil
    var expectedReasons: [String: String]? = nil
    var expectedDestination: String? = nil
    var expectedPhotos: [String]? = nil
    var expectedCounts: [Int]? = nil
    var expectedTypeIDs: [UUID?]? = nil
}

struct ExperimentError: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

func verify(_ condition: @autoclosure () -> Bool, _ message: String) throws {
    if !condition() { throw ExperimentError(message: message) }
}

func exampleCases() -> [FixtureCase] {
    typealias Row = LifeEventSegment
    func s(_ id: String, _ start: Double, _ end: Double, _ place: String? = nil, _ name: String? = nil, anchor: Row.Anchor? = nil, tag: String? = nil, confirmed: Bool = true, aux: Bool = false) -> Row {
        Row(id: id, kind: .stay, start: start * 60, end: end * 60,
            placeID: place, placeName: name, anchor: anchor, activityName: tag,
            activityConfirmed: confirmed, auxiliary: aux)
    }
    func t(_ id: String, _ start: Double, _ end: Double, _ mode: String = "slow", active: Bool = false, meters: Double? = 800) -> Row {
        Row(id: id, kind: .transport, start: start * 60, end: end * 60,
            mode: mode, distanceMeters: meters, active: active)
    }
    let home = s("home", 0, 30, "h", "家", anchor: .home)
    let back = s("back", 100, 130, "h", "家", anchor: .home)
    let familyID = UUID(uuidString: "00000000-0000-0000-0000-000000000001")!
    let customID = UUID(uuidString: "00000000-0000-0000-0000-000000000002")!
    var morning = [
        s("start", 0, 6, "start", "起点"), t("out1", 6, 23),
        s("visit1", 23, 48, "venue", "影院", tag: "亲子"), t("back1", 48, 77),
        s("midday", 77, 178, "h", "家")
    ]
    var afternoon = [
        t("out2", 178, 200), s("visit2", 200, 207, "venue", "影院"),
        t("back2", 207, 235), s("evening", 235, 254, "h", "家")
    ]
    for i in morning.indices where morning[i].kind == .stay { morning[i].confirmedPlace = true }
    for i in afternoon.indices where afternoon[i].kind == .stay { afternoon[i].confirmedPlace = true }
    let grocery = [
        home, t("drive", 30, 49, "car"), s("parking", 49, 71, "p", "停车场", aux: true),
        t("walk", 71, 73), s("shop", 73, 86, "shop", "超市", tag: "外出购物"),
        t("walkBack", 86, 89), t("driveBack", 89, 100, "car"), back
    ]
    return [
        FixtureCase(name: "workday and lunch (not one all-day event)", rows: [
            home, t("walk", 30, 35), t("rail", 35, 50, "subway"),
            s("workAM", 50, 200, "w", "公司", anchor: .work),
            t("lunchOut", 200, 203), s("lunch", 203, 225, "food", "餐厅", tag: "外出午餐"),
            t("lunchBack", 225, 228), s("workPM", 228, 400, "w", "公司", anchor: .work),
            t("backHome", 400, 430, "subway"), s("homePM", 430, 500, "h", "家", anchor: .home)
        ], expectedKinds: [.anchorToAnchor, .singleDestination, .anchorToAnchor],
        expectedMembers: [["walk", "rail"], ["lunchOut", "lunch", "lunchBack"], ["backHome"]],
        expectedTitles: ["地点间出行", "午餐出行", "地点间出行"]),
        FixtureCase(name: "shopping with longer auxiliary parking", rows: grocery,
                    expectedKinds: [.singleDestination], expectedMembers: [["drive", "parking", "walk", "shop", "walkBack", "driveBack"]], expectedTitles: ["购物出行"]),
        FixtureCase(name: "morning before a repeat visit", rows: morning,
                    expectedKinds: [.singleDestination], expectedMembers: [["out1", "visit1", "back1"]]),
        FixtureCase(name: "repeat destination preserves both outings", rows: morning + afternoon,
                    expectedKinds: [.singleDestination, .singleDestination],
                    expectedMembers: [["out1", "visit1", "back1"], ["out2", "visit2", "back2"]], expectedTitles: ["亲子出行", "出行"]),
        FixtureCase(name: "overnight stay followed by departure", rows: [
            s("overnight", 0, 440, "h", "家", tag: "宅"), t("departure", 440, 450, "bicycle")
        ], expectedKinds: [], expectedMembers: [], expectedReasons: ["overnight": "unbracketedStay"]),
        FixtureCase(name: "arrival without departure", rows: [
            t("arrival", 0, 10), s("stay", 10, 60, tag: "用餐")
        ], expectedKinds: [], expectedMembers: [], expectedReasons: ["stay": "unbracketedStay"]),
        FixtureCase(name: "retain complete outing between boundary stays", rows: [
            s("overnight", 0, 440, "h", "家", tag: "宅"), t("out", 440, 450),
            s("meal", 450, 480, tag: "用餐"), t("back", 480, 490), s("end", 490, 600, tag: "休息")
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "meal", "back"]],
        expectedTitles: ["用餐出行"], expectedCounts: [1, 2]),
        FixtureCase(name: "walking loop does not invent purpose", rows: [home, t("out", 30, 60), t("backWalk", 60, 100), back],
                    expectedKinds: [.walkingOuting], expectedMembers: [["out", "backWalk"]], expectedTitles: ["步行出行"]),
        FixtureCase(name: "cycling plus a break with unknown total distance", rows: [
            home, t("out", 30, 55, "bicycle"), s("break", 55, 64, aux: true), t("backBike", 64, 100, "bicycle", meters: nil), back
        ], expectedKinds: [.cyclingOuting], expectedMembers: [["out", "break", "backBike"]]),
        FixtureCase(name: "multiple unrelated stops", rows: [
            home, t("t1", 30, 35, "car"), s("hospital", 35, 50, "hospital", "医院"),
            t("t2", 50, 61, "car"), s("mall", 61, 80, "mall", "商场"), t("t3", 80, 100, "car"), back
        ], expectedKinds: [.multipleDestinations], expectedMembers: [["t1", "hospital", "t2", "mall", "t3"]], expectedTitles: ["出行"]),
        FixtureCase(name: "no anchor and inferred label stays neutral", rows: [
            t("out", 10, 30), s("park", 30, 40, "park", "翠湖", tag: "遛狗", confirmed: false), t("leave", 40, 60)
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "park", "leave"]],
        expectedTitles: ["出行"], expectedDestination: "翠湖", expectedCounts: [1, 2]),
        FixtureCase(name: "activity title plus a separate place, unique photos and separately counted travel", rows: [
            home, t("out", 30, 42),
            Row(id: "stop1", kind: .stay, start: 42 * 60, end: 64 * 60,
                placeID: "mall", placeName: "购物中心", recordedActivityCategory: "家庭", recordedActivityTypeID: familyID, photoAssetIDs: ["p1", "p2"]),
            Row(id: "stop2", kind: .stay, start: 64 * 60, end: 88 * 60,
                placeID: "mall", placeName: "购物中心", recordedActivityCategory: "家庭", recordedActivityTypeID: familyID, photoAssetIDs: ["p2", "p3"]),
            t("return", 88, 100), back
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "stop1", "stop2", "return"]],
        expectedTitles: ["家庭出行"], expectedDestination: "购物中心",
        expectedPhotos: ["p1", "p2", "p3"], expectedCounts: [2, 2], expectedTypeIDs: [familyID]),
        FixtureCase(name: "custom category supplies its type ID and the activity title", rows: [
            home, t("out", 30, 42),
            Row(id: "lesson", kind: .stay, start: 42 * 60, end: 88 * 60,
                placeID: "room", placeName: "文化馆", recordedActivityCategory: "陶艺课", recordedActivityTypeID: customID),
            t("return", 88, 100), back
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "lesson", "return"]],
        expectedTitles: ["陶艺课出行"], expectedDestination: "文化馆", expectedTypeIDs: [customID]),
        FixtureCase(name: "the same display name appears only once even across distinct type IDs and suffix styles", rows: [
            home, t("out", 30, 42),
            Row(id: "stop1", kind: .stay, start: 42 * 60, end: 65 * 60,
                placeID: "center", placeName: "中心", recordedActivityCategory: "购物", recordedActivityTypeID: familyID),
            Row(id: "stop2", kind: .stay, start: 65 * 60, end: 88 * 60,
                placeID: "center", placeName: "中心", recordedActivityCategory: "购物活动", recordedActivityTypeID: customID),
            t("return", 88, 100), back
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "stop1", "stop2", "return"]],
        expectedTitles: ["购物出行"], expectedTypeIDs: [familyID]),
        FixtureCase(name: "type totals beat a longer individual stop; auxiliary time does not count", rows: [
            home, t("out", 30, 33),
            Row(id: "shopA", kind: .stay, start: 33 * 60, end: 50 * 60,
                placeID: "store1", placeName: "书店", recordedActivityCategory: "亲子", recordedActivityTypeID: familyID),
            t("nextA", 50, 51),
            Row(id: "meal", kind: .stay, start: 51 * 60, end: 75 * 60,
                placeID: "restaurant", placeName: "餐厅", recordedActivityCategory: "美食", recordedActivityTypeID: customID),
            t("nextB", 75, 76),
            Row(id: "shopB", kind: .stay, start: 76 * 60, end: 94 * 60,
                placeID: "store2", placeName: "商场", recordedActivityCategory: "亲子", recordedActivityTypeID: familyID),
            t("nextC", 94, 95),
            Row(id: "parking", kind: .stay, start: 95 * 60, end: 109 * 60,
                placeID: "garage", placeName: "车库", auxiliary: true, recordedActivityCategory: "美食", recordedActivityTypeID: customID),
            t("return", 109, 110), s("back", 110, 130, "h", "家", anchor: .home)
        ], expectedKinds: [.multipleDestinations],
        expectedMembers: [["out", "shopA", "nextA", "meal", "nextB", "shopB", "nextC", "parking", "return"]],
        expectedTitles: ["亲子美食出行"], expectedDestination: "商场", expectedTypeIDs: [familyID]),
        FixtureCase(name: "recorded destination labels win even when two stops share a matched place", rows: [
            home, t("out", 30, 42),
            s("mall", 42, 75, "shared-poi", "商场"),
            s("restaurant", 75, 88, "shared-poi", "餐厅"),
            t("return", 88, 100), back
        ], expectedKinds: [.multipleDestinations], expectedMembers: [["out", "mall", "restaurant", "return"]], expectedTitles: ["出行"]),
        FixtureCase(name: "live outbound segment", rows: [home, t("now", 30, 42, active: true)],
                    expectedKinds: [.outing], expectedMembers: [["now"]], expectedTitles: ["出行中"]),
        FixtureCase(name: "cross-midnight confirmed hotel anchor", rows: [
            s("hotel", 1400, 1434, "hotel", "酒店", anchor: .lodging), t("out", 1434, 1442),
            s("tea", 1442, 1455, "tea", "茶室", tag: "喝茶"), t("return", 1455, 1460),
            s("hotelReturn", 1460, 1700, "hotel", "酒店", anchor: .lodging)
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "tea", "return"]], expectedTitles: ["喝茶出行"]),
        homeRoundTripFixture(nearDeparture: true),
        homeRoundTripFixture(nearDeparture: true, overlappingHandoff: true),
        homeRoundTripFixture(nearDeparture: false),
        homeRoundTripFixture(nearDeparture: true, stableStayBoundaries: true),
        savedPlaceRoundTripFixture(),
        savedPlaceRoundTripFixture(samePlace: false),
        savedPlaceRoundTripFixture(confirmed: false),
        FixtureCase(name: "a later gap preserves the bracketed outing", rows: [
            home, t("out", 30, 45), s("shop", 45, 60, "shop", "商店", tag: "采购"),
            t("return", 60, 80), s("later", 120, 135, "c", "咖啡店")
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "shop", "return"]]),
        FixtureCase(name: "later conflicting records preserve the bracketed outing", rows: [
            home, t("out", 30, 45), s("shop", 45, 60, "shop", "商店", tag: "采购"),
            t("return", 60, 80), t("conflict", 80, 110), s("later", 90, 120, "c", "咖啡店")
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "shop", "return"]]),
        FixtureCase(name: "nested visits stay inside the outer return", rows: [
            s("a1", 0, 10, "a", "起点"), t("out", 10, 20),
            s("b1", 20, 60, "b", "商场", tag: "购物"), t("walk", 60, 63),
            s("c", 63, 83, "c", "餐厅", tag: "美食"), t("walkBack", 83, 86),
            s("b2", 86, 100, "b", "商场", tag: "购物"), t("back", 100, 110),
            s("a2", 110, 120, "a", "起点")
        ], expectedKinds: [.multipleDestinations], expectedMembers: [["out", "b1", "walk", "c", "walkBack", "b2", "back"]]),
        FixtureCase(name: "a long break splits two supported outings inside a return", rows: [
            s("a1", 0, 10, "a", "起点"), t("out", 10, 20),
            s("b", 20, 60, "b", "商场", tag: "购物"), t("walk", 60, 63),
            t("ride", 130, 140), s("c", 140, 160, "c", "餐厅", tag: "美食"),
            t("back", 160, 170), s("a2", 170, 180, "a", "起点")
        ], expectedKinds: [.singleDestination, .singleDestination], expectedMembers: [["out", "b", "walk"], ["ride", "c", "back"]]),
        FixtureCase(name: "missing evidence degrades", rows: [home, t("out", 30, 35), s("isolated", 55, 66, "c", "咖啡店"), back],
                    expectedKinds: [], expectedMembers: [], expectedReasons: ["out": "observationGap"]),
        FixtureCase(name: "conflicting overlap does not truncate inputs", rows: [
            home, t("out", 30, 70), s("overlap", 60, 74, "bad", "店"), t("return", 74, 100), back
        ], expectedKinds: [], expectedMembers: [], expectedReasons: ["out": "overlappingSources", "overlap": "overlappingSources"]),
        FixtureCase(name: "manual split remains two source IDs", rows: [
            home, t("out", 30, 45), s("splitA", 45, 60, "shop", "商店", tag: "采购"),
            s("splitB", 60, 85, "shop", "商店", tag: "采购"), t("return", 85, 100), back
        ], expectedKinds: [.singleDestination], expectedMembers: [["out", "splitA", "splitB", "return"]], expectedTitles: ["采购出行"]),
        FixtureCase(name: "identical sync duplicate does not duplicate the event", rows: grocery + [grocery[4]],
                    expectedKinds: [.singleDestination], expectedMembers: [["drive", "parking", "walk", "shop", "walkBack", "driveBack"]]),
        FixtureCase(name: "conflicting sync duplicate with unequal intervals", rows: [
            home, t("out", 30, 45), s("dup", 45, 60, "shop", "店"), t("return", 60, 100), back, s("dup", 55, 88, "shop", "店")
        ], expectedKinds: [], expectedMembers: [], expectedReasons: ["dup": "conflictingDuplicateID", "return": "overlappingSources"]),
        FixtureCase(name: "single stay preserves raw display", rows: [s("standalone", 50, 150, "park", "翠湖", tag: "散步")],
                    expectedKinds: [], expectedMembers: [], expectedReasons: ["standalone": "noMovementEvidence"]),
        FixtureCase(name: "neutral among conflicting confirmed activities", rows: [
            home, t("out", 30, 45), s("tea", 45, 65, "c", "商场", tag: "喝茶"),
            s("shop", 65, 85, "c", "商场", tag: "购物"), t("return", 85, 100), back
        ], expectedKinds: [.multipleDestinations], expectedMembers: [["out", "tea", "shop", "return"]])
    ]
}

/// Anonymized timeline pattern: a late afternoon departure after a stale
/// home stay, a 7-minute venue recording gap, and a stop on the way home.
func homeRoundTripFixture(nearDeparture: Bool, overlappingHandoff: Bool = false, stableStayBoundaries: Bool = false) -> FixtureCase {
    let home = LifeEventCoordinate(latitude: 25.1, longitude: 100.1)
    let venue = LifeEventCoordinate(latitude: 25.2, longitude: 100.2)
    let transfer = LifeEventCoordinate(latitude: 25.12, longitude: 100.12)
    let elsewhere = LifeEventCoordinate(latitude: 25.21, longitude: 100.21)
    func seconds(_ hours: Int, _ minutes: Int) -> Double { Double(hours * 3600 + minutes * 60) }
    var rows = [
        LifeEventSegment(id: "homeAM", kind: .stay, start: seconds(8, 4), end: seconds(15, 41),
                         placeID: "home", placeName: "家", anchor: .home, startCoordinate: home, endCoordinate: home),
        LifeEventSegment(id: "outbound", kind: .transport, start: seconds(16, 54), end: seconds(17, 45) + (overlappingHandoff ? 20 : 0),
                         mode: "car", startCoordinate: home, endCoordinate: venue),
        LifeEventSegment(id: "gathering", kind: .stay, start: seconds(17, 45), end: seconds(21, 20),
                         placeID: "venue", placeName: "商场", recordedActivityCategory: "聚会", startCoordinate: venue, endCoordinate: venue),
        LifeEventSegment(id: "returnCar", kind: .transport, start: seconds(21, 27), end: seconds(22, 0),
                         mode: "car", startCoordinate: nearDeparture ? venue : elsewhere, endCoordinate: transfer),
        LifeEventSegment(id: "transfer", kind: .stay, start: seconds(22, 1), end: seconds(22, 13),
                         placeID: "transfer", placeName: "换乘点", startCoordinate: transfer, endCoordinate: transfer),
        LifeEventSegment(id: "returnBike", kind: .transport, start: seconds(22, 13), end: seconds(22, 20),
                         mode: "ebike", startCoordinate: transfer, endCoordinate: home),
        LifeEventSegment(id: "homePM", kind: .stay, start: seconds(22, 21), end: seconds(23, 59),
                         placeID: "home", placeName: "家", anchor: .home, startCoordinate: home, endCoordinate: home)
    ]
    if stableStayBoundaries {
        rows[1].startCoordinate = elsewhere
        rows[1].startStayBoundary = home
        rows[3].startCoordinate = elsewhere
        rows[3].startStayBoundary = venue
    }
    if nearDeparture {
        return FixtureCase(name: stableStayBoundaries
                           ? "home round trip honors stable stay boundaries when first GPS fixes are distant"
                           : overlappingHandoff
                           ? "home round trip tolerates a short observed transport overlap"
                           : "home round trip links both drives and both stays when endpoints agree", rows: rows,
                           expectedKinds: [.multipleDestinations], expectedMembers: [["outbound", "gathering", "returnCar", "transfer", "returnBike"]],
                           expectedTitles: ["聚会出行"], expectedReasons: ["homeAM": "anchorBoundary", "homePM": "anchorBoundary"],
                           expectedDestination: "商场", expectedCounts: [2, 3])
    }
    return FixtureCase(name: "same times with distant departure do not bridge", rows: rows,
                       expectedKinds: [.singleDestination], expectedMembers: [["returnCar", "transfer", "returnBike"]],
                       expectedReasons: ["outbound": "observationGap", "gathering": "observationGap"], expectedCounts: [1, 2])
}

func savedPlaceRoundTripFixture(samePlace: Bool = true, confirmed: Bool = true) -> FixtureCase {
    let fixture = homeRoundTripFixture(nearDeparture: true, stableStayBoundaries: true)
    var rows = fixture.rows
    rows[0].anchor = nil
    rows[6].anchor = nil
    rows[0].confirmedPlace = confirmed
    rows[6].confirmedPlace = confirmed
    rows[0].placeName = "工作室"
    rows[6].placeName = "工作室"
    rows[0].placeID = "studio"
    rows[6].placeID = samePlace ? "studio" : "other-studio"
    // A saved place that only appears once is still a stop, not a boundary.
    rows[2].confirmedPlace = true
    if samePlace {
        return FixtureCase(name: confirmed ? "saved studio round trip" : "ordinary matched place also bounds a round trip", rows: rows,
                           expectedKinds: fixture.expectedKinds, expectedMembers: fixture.expectedMembers,
                           expectedTitles: ["聚会出行"], expectedReasons: fixture.expectedReasons,
                           expectedDestination: "商场", expectedCounts: [2, 3])
    }
    return FixtureCase(name: "identically named distinct places are not one boundary",
                       rows: rows, expectedKinds: [.multipleDestinations],
                       expectedMembers: [["outbound", "gathering", "returnCar", "transfer", "returnBike"]],
                       expectedTitles: ["聚会出行"], expectedReasons: ["homeAM": "observationGap", "homePM": "unbracketedStay"])
}

func verifyGrouping(_ engine: LifeEventEngine) throws {
    let base = LifeEventCoordinate(latitude: 25, longitude: 100)
    let shop = LifeEventCoordinate(latitude: 25, longitude: 100.01)
    let nearby = LifeEventCoordinate(latitude: 25.0015, longitude: 100.01)
    let far = LifeEventCoordinate(latitude: 25.006, longitude: 100.01)
    let rows = [
        LifeEventSegment(id: "home1", kind: .stay, start: 0, end: 1000,
                         placeID: "base", placeName: "起点", confirmedPlace: true, startCoordinate: base, endCoordinate: base),
        LifeEventSegment(id: "out", kind: .transport, start: 1000, end: 1800,
                         mode: "slow", startCoordinate: base, endCoordinate: shop),
        LifeEventSegment(id: "shop", kind: .stay, start: 1800, end: 2350,
                         placeName: "商店", recordedActivityCategory: "购物", startCoordinate: shop, endCoordinate: shop),
        LifeEventSegment(id: "meet", kind: .stay, start: 2428, end: 9000,
                         placeName: "聚会地点", recordedActivityCategory: "家庭", startCoordinate: nearby, endCoordinate: nearby),
        LifeEventSegment(id: "back", kind: .transport, start: 9000, end: 9800,
                         mode: "slow", startCoordinate: nearby, endCoordinate: base),
        LifeEventSegment(id: "home2", kind: .stay, start: 9800, end: 15000,
                         placeID: "base", placeName: "起点", confirmedPlace: true, startCoordinate: base, endCoordinate: base)
    ]
    let expected = ["out", "shop", "meet", "back"]
    let report = engine.recognize(rows)
    try verify(report.events.first?.memberIDs == expected && report.events.first?.title == "家庭购物出行" && report.events.first?.unobservedSeconds == 78
               && report.events.first?.transportCount == 2, "short nearby stays reconnect without inventing transport")
    var distantRows = rows
    distantRows[3].startCoordinate = far
    distantRows[3].endCoordinate = far
    try verify(engine.recognize(distantRows).events.isEmpty, "distant stops still split")
    var lateDeparture = rows
    lateDeparture[4].start += 1302
    lateDeparture[4].end += 1302
    lateDeparture[5].start += 1302
    lateDeparture[4].startStayBoundary = nearby
    lateDeparture[4].startCoordinate = far
    try verify(engine.recognize(lateDeparture).events.first?.memberIDs == expected, "longer gap with confirmed stay connection")
    var missingHandoff = lateDeparture
    missingHandoff[4].startStayBoundary = nil
    try verify(engine.recognize(missingHandoff).events.isEmpty, "longer gap still breaks without a stored stay handoff")
    var tooLate = lateDeparture
    tooLate[4].start += 600
    tooLate[4].end += 600
    tooLate[5].start += 600
    try verify(engine.recognize(tooLate).events.isEmpty, "long stable handoffs still have an upper limit")
    let candidates = rows.map { LifeEventGroupingCandidate(id: $0.id, isTransport: $0.kind == .transport,
                                                           start: $0.start, end: $0.end) }
    var edits = LifeEventGroupingEdits()
    try edits.apply(.ungroup(Set(expected)), timeline: candidates)
    let ungrouped = engine.recognize(rows, grouping: edits)
    try verify(ungrouped.events.isEmpty && expected.allSatisfy { id in
        ungrouped.unassigned.contains { $0.id == id && $0.reason == "userUngrouped" }
    }, "un-grouped sources stay visible as raw rows")
    let ungroupedSnapshot = edits
    do {
        try edits.apply(.group(["out", "meet"]), timeline: candidates)
        throw ExperimentError(message: "selection may not silently include a skipped footprint")
    } catch is LifeEventGroupingEdits.InvalidSelection {
        try verify(edits == ungroupedSnapshot, "selection rejection leaves edits intact")
    }
    try edits.apply(.group(["out", "shop", "meet", "back"]), timeline: candidates)
    let decoded = try JSONDecoder().decode(LifeEventGroupingEdits.self, from: JSONEncoder().encode(edits))
    let forced = engine.recognize(distantRows, grouping: decoded)
    try verify(forced.events.first?.memberIDs == expected && forced.events.first?.isManualGroup == true
               && forced.events.first?.correctionKey == decoded.groups.first?.id, "explicit manual group survives a discontinuity")
    try edits.apply(.ungroup(Set(expected)), timeline: candidates)
    try edits.apply(.group(["meet", "home2"]), timeline: candidates)
    let withTransport = engine.recognize(rows, grouping: edits)
    try verify(withTransport.events.first?.memberIDs == ["meet", "back", "home2"], "unselected internal transport is included")
    var split = LifeEventGroupingEdits()
    try split.apply(.split(members: expected, startingAt: ["shop", "back"]), timeline: candidates)
    let persistedSplit = try JSONDecoder().decode(LifeEventGroupingEdits.self, from: JSONEncoder().encode(split))
    let separated = engine.recognize(rows, grouping: persistedSplit)
    try verify(separated.events.map(\.memberIDs) == [["out"], ["shop", "meet"], ["back"]]
               && separated.events.allSatisfy { $0.isManualGroup == true },
               "multiple splits remain activities, including one-record pieces")
    try split.apply(.ungroup(["shop", "meet"]), timeline: candidates)
    try verify(engine.recognize(rows, grouping: split).events.map(\.memberIDs) == [["out"], ["back"]],
               "undoing one piece leaves the other split activities intact")
    print("PASS verified handoffs, nearby stops, group/ungroup, multi-split and one-record activities")
}

func verifyOverlappingActivities(_ engine: LifeEventEngine) throws {
    // Synthetic coordinates and relative seconds mirror the shape of a
    // recorded return loop with an empty transport tail and two missed links.
    let base = LifeEventCoordinate(latitude: 25, longitude: 100)
    let stop = LifeEventCoordinate(latitude: 25.01470, longitude: 100)
    let returnFix = LifeEventCoordinate(latitude: 25.00960, longitude: 100)
    let shortStop = LifeEventCoordinate(latitude: 25.00445, longitude: 100)
    let rows = [
        LifeEventSegment(id: "base1", kind: .stay, start: -2000, end: 0, placeID: "base",
                         anchor: .custom, startCoordinate: base, endCoordinate: base),
        LifeEventSegment(id: "out", kind: .transport, start: 0, end: 393, mode: "ebike",
                         startCoordinate: base, endCoordinate: stop),
        LifeEventSegment(id: "main", kind: .stay, start: 362, end: 1128, placeName: "活动地点",
                         recordedActivityCategory: "亲子", startCoordinate: stop, endCoordinate: stop),
        LifeEventSegment(id: "back", kind: .transport, start: 1653, end: 2373, mode: "ebike",
                         startCoordinate: returnFix, endCoordinate: shortStop, endStayBoundary: shortStop, lastObservedTime: 2046),
        LifeEventSegment(id: "short", kind: .stay, start: 2133, end: 2248,
                         placeName: "短停", startCoordinate: shortStop, endCoordinate: shortStop),
        LifeEventSegment(id: "base2", kind: .stay, start: 2373, end: 4000, placeID: "base",
                         anchor: .custom, startCoordinate: base, endCoordinate: base)
    ]
    let memberIDs = ["out", "main", "back", "short"]
    let automatic = engine.recognize(rows).events
    try verify(automatic.count == 1 && automatic.first?.memberIDs == memberIDs, "automatic overlap resolution closes a supported loop")
    try verify(automatic.first?.stoppedSeconds == 881 && automatic.first?.movingSeconds == 755
               && automatic.first?.unobservedSeconds == 612, "automatic summary does not invent the return route's empty tail")
    var otherEndpoint = rows
    otherEndpoint[5].placeID = "elsewhere"
    try verify(engine.recognize(otherEndpoint).events.isEmpty, "weak handoffs do not create a false closed activity")
    var genuineOverlap = rows
    genuineOverlap[3].lastObservedTime = 2250
    try verify(engine.recognize(genuineOverlap).events.isEmpty, "active overlapping samples are not treated as an empty tail")
    let timeline = rows.map {
        LifeEventGroupingCandidate(id: $0.id, isTransport: $0.kind == .transport, start: $0.start, end: $0.end)
    }
    var grouping = LifeEventGroupingEdits()
    try grouping.apply(.group(Set(memberIDs)), timeline: timeline)
    let manual = engine.recognize(genuineOverlap, grouping: grouping).events
    try verify(manual.count == 1 && manual.first?.memberIDs == memberIDs && manual.first?.isManualGroup == true,
               "explicit selection can group records even when the actual intervals overlap")
    try verify(manual.first?.elapsedSeconds == 2373 && manual.first?.stoppedSeconds == 881
               && manual.first?.movingSeconds == 967 && manual.first?.unobservedSeconds == 525,
               "manual union accounts for nested stays and latest end without double counting")
    try grouping.apply(.split(members: memberIDs, startingAt: ["back"]), timeline: timeline)
    try verify(engine.recognize(genuineOverlap, grouping: grouping).events.map(\.memberIDs)
               == [["out", "main"], ["back", "short"]], "splitting a manually grouped overlap remains supported")
    print("PASS automatic trajectory handoffs and manual overlapping selections")
}

func main() async throws {
    let args = Array(CommandLine.arguments.dropFirst())
    guard args.count >= 2 else {
        throw ExperimentError(message: "Usage: run.sh --fixtures | --demo | --example-input | --input snapshots.json [--en]")
    }
    let configData = try Data(contentsOf: URL(fileURLWithPath: args[0]))
    guard let plist = try PropertyListSerialization.propertyList(from: configData, format: nil) as? [String: Any] else {
        throw ExperimentError(message: "Missing configuration dictionary")
    }
    let engine = LifeEventEngine(policy: try LifeEventPolicy(dictionary: plist))
    let encoder = JSONEncoder()
    encoder.outputFormatting = [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes]
    let mode = args[1]
    switch mode {
    case "--fixtures":
        try verifyGrouping(engine)
        try verifyOverlappingActivities(engine)
        let cases = exampleCases()
        for fixture in cases {
            let report = engine.recognize(fixture.rows)
            try verify(report.events.map(\.kind) == fixture.expectedKinds, fixture.name + ": event kinds")
            try verify(report.events.map(\.memberIDs) == fixture.expectedMembers, fixture.name + ": event membership")
            if let titles = fixture.expectedTitles {
                try verify(report.events.map(\.title) == titles, fixture.name + ": event titles")
            }
            if let typeIDs = fixture.expectedTypeIDs {
                try verify(report.events.map(\.inferredActivityTypeID) == typeIDs, fixture.name + ": type IDs for marker style")
            }
            if let place = fixture.expectedDestination {
                try verify(report.events.first?.destinationName == place, fixture.name + ": separate place name")
            }
            if let photos = fixture.expectedPhotos {
                try verify(report.events.first?.photoAssetIDs == photos, fixture.name + ": stable deduplicated photos")
            }
            if let counts = fixture.expectedCounts, let event = report.events.first {
                try verify([event.footprintCount, event.transportCount] == counts, fixture.name + ": separate footprint and transport counts")
            }
            for event in report.events {
                try verify(event.footprintCount + event.transportCount == event.memberIDs.count, fixture.name + ": source types accounted for")
            }
            for (id, reason) in fixture.expectedReasons ?? [:] {
                try verify(report.unassigned.contains { $0.id == id && $0.reason == reason }, fixture.name + ": reason for " + id)
            }
            let ids = report.events.flatMap(\.memberIDs) + report.unassigned.map(\.id)
            try verify(Set(ids).count == ids.count && Set(ids) == Set(fixture.rows.map(\.id)), fixture.name + ": every source accounted for exactly once")
            if fixture.name.hasPrefix("home round trip"), let event = report.events.first {
                try verify(event.elapsedSeconds == (5 * 60 + 26) * 60, "do not count the stale home gap or home stays")
                try verify(event.unobservedSeconds == 8 * 60, "internal gaps are not invented movement or stay")
                if fixture.name.contains("overlap") {
                    try verify(event.evidence.contains("alignedTransportHandoff"), "reported overlap repair")
                    try verify(fixture.rows[1].end - fixture.rows[2].start == 20, "the original interval was not truncated")
                }
            }
            if fixture.name.hasPrefix("cycling") { try verify(report.events.first?.distanceMeters == nil, "unknown total distance") }
            if fixture.name.hasPrefix("live") { try verify(report.events.first?.ongoing == true, "live flag") }
            if fixture.name.hasPrefix("cross-midnight") { try verify((report.events.first?.start ?? 0) < 86400 && (report.events.first?.end ?? 0) > 86400, "midnight boundary") }
            try verify(report == engine.recognize(fixture.rows.reversed()), fixture.name + ": order invariance")
            for event in report.events {
                try verify(abs(event.elapsedSeconds - event.movingSeconds - event.stoppedSeconds - event.unobservedSeconds) < 0.0001, fixture.name + ": accounted time")
            }
            print("PASS " + fixture.name)
        }
        var history: [LifeEventSegment] = []
        let pattern = Array(exampleCases()[1].rows)
        for day in 0..<365 {
            for row in pattern {
                history.append(LifeEventSegment(id: "\(day):\(row.id)", kind: row.kind,
                    start: row.start + Double(day) * 86400, end: row.end + Double(day) * 86400,
                    placeID: row.placeID, placeName: row.placeName, anchor: row.anchor, activityName: row.activityName,
                    activityConfirmed: row.activityConfirmed, auxiliary: row.auxiliary, mode: row.mode, distanceMeters: row.distanceMeters))
            }
        }
        let annual = engine.recognize(history)
        try verify(annual.events.count == 365 && annual == engine.recognize(history),
                   "reproducible one-year batch")
        print("PASS one-year batch (\(history.count) synthetic segments, \(annual.events.count) events)")
        let grocery = cases[1].rows
        let sameDestination = grocery.map { row in
            row.id == "drive" ? LifeEventSegment(id: "shortened-drive", kind: row.kind,
                start: row.start, end: row.end, mode: row.mode, distanceMeters: row.distanceMeters) : row
        }
        let original = engine.recognize(grocery).events[0]
        let recalculated = engine.recognize(sameDestination).events[0]
        try verify(original.id != recalculated.id && original.correctionKey == recalculated.correctionKey,
                   "edits remain keyed to the same primary stop after the first transport changes")
        let correction = LifeEventCorrection(title: "  超市采购 ", activityID: UUID())
        let encoded = try JSONEncoder().encode([original.correctionKey: correction])
        let decoded = try JSONDecoder().decode([String: LifeEventCorrection].self, from: encoded)
        try verify(decoded[recalculated.correctionKey] == correction && correction.title == "超市采购",
                   "title and activity selection round-trip without changing source rows")
        try verify(LifeEventCorrection(title: "  ", activityID: nil).isAutomatic, "empty correction restores automatic presentation")
        print("PASS stable edit identity and correction round-trip")
        let suite = "placelog.life-events.fixture." + UUID().uuidString
        defer { UserDefaults(suiteName: suite)?.removePersistentDomain(forName: suite) }
        let date = Date(timeIntervalSince1970: 0)
        let store = LifeEventCorrectionStore(suiteName: suite)
        let pinned = try await store.save(correction, for: original.correctionKey, on: date,
                                          eventID: original.id, members: original.memberIDs, wasManual: false)
        let reopened = LifeEventCorrectionStore(suiteName: suite)
        let persisted = try await reopened.readGrouping()[date] ?? .init()
        let persistedCorrections = try await reopened.read()
        let changed = grocery.filter { $0.id != "drive" } + [
            LifeEventSegment(id: "new", kind: .stay, start: 80 * 60, end: 81 * 60)
        ]
        try verify(!engine.recognize(changed).events.contains {
            $0.memberIDs == original.memberIDs.filter { $0 != "drive" }
        }, "test refresh actually breaks original inference")
        let pinnedReport = engine.recognize(changed, grouping: persisted)
        guard let kept = pinnedReport.events.first(where: { $0.id == pinned.groupID }) else {
            throw ExperimentError(message: "edited event disappeared after store reload")
        }
        try verify(kept.memberIDs == original.memberIDs.filter { $0 != "drive" },
                   "keep surviving members without absorbing new records")
        try verify(persistedCorrections[kept.correctionKey] == correction,
                   "keep title and type on the persisted group")
        try verify(engine.recognize(grocery, grouping: persisted).events.first(where: { $0.id == kept.id })?.memberIDs == original.memberIDs,
                   "restored source member rejoins existing group")
        let reset = try await reopened.save(LifeEventCorrection(title: "", activityID: nil), for: kept.id,
                                            on: date, eventID: kept.id, members: kept.memberIDs, wasManual: true)
        let afterReset = try await reopened.readGrouping()[date]
        try verify(reset.corrections[kept.id] == nil && afterReset == persisted,
                   "restoring automatic title does not ungroup")
        let changedTimeline = changed.sorted { $0.start < $1.start }.map {
            LifeEventGroupingCandidate(id: $0.id, isTransport: $0.kind == .transport, start: $0.start, end: $0.end)
        }
        var splitPinned = persisted
        try splitPinned.apply(.split(members: kept.memberIDs, startingAt: ["shop"]), timeline: changedTimeline)
        try verify(engine.recognize(changed, grouping: splitPinned).events
            .filter { $0.isManualGroup == true }.map(\.memberIDs) ==
            [["parking", "walk"], ["shop", "walkBack", "driveBack"]],
            "pinned event can still be split explicitly")
        try await reopened.updateGrouping(for: date, change: .ungroup(Set(kept.memberIDs)))
        let afterUngroup = try await reopened.readGrouping()[date] ?? .init()
        try verify(Set(original.memberIDs).isSubset(of: afterUngroup.ungroupedIDs),
                   "ungroup suppresses temporarily unavailable members too")
        try verify(!engine.recognize(changed, grouping: afterUngroup).events.contains { $0.id == kept.id },
                   "explicit ungroup wins over the edit")
        do {
            _ = try await reopened.save(correction, for: kept.id, on: date, eventID: kept.id,
                                         members: kept.memberIDs, wasManual: true)
            throw ExperimentError(message: "stale edit recreated an explicitly ungrouped activity")
        } catch is LifeEventGroupingEdits.InvalidSelection {}
        print("PASS edited activity survives reload and source changes; explicit split and ungroup still work")

        print("\(cases.count + 3) fixture tests passed; synthetic evidence only.")
    case "--example-input":
        FileHandle.standardOutput.write(try encoder.encode(exampleCases()[1].rows))
        print()
    case "--demo":
        struct Demo: Codable { let fixture: String; let result: LifeEventReport }
        let reports = exampleCases().map { Demo(fixture: $0.name, result: engine.recognize($0.rows, chinese: !args.contains("--en"))) }
        FileHandle.standardOutput.write(try encoder.encode(reports))
        print()
    case "--input":
        guard args.count >= 3 else { throw ExperimentError(message: "--input requires a local JSON file") }
        let data = try Data(contentsOf: URL(fileURLWithPath: args[2]))
        let rows = try JSONDecoder().decode([LifeEventSegment].self, from: data)
        FileHandle.standardOutput.write(try encoder.encode(engine.recognize(rows, chinese: !args.contains("--en"))))
        print()
    default: throw ExperimentError(message: "Unknown option: " + mode)
    }
}
do { try await main() }
catch {
    FileHandle.standardError.write(Data((error.localizedDescription + "\n").utf8))
    exit(1)
}
