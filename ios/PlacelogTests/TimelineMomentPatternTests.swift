import XCTest
@testable import Placelog

final class TimelineMomentPatternTests: XCTestCase {
    private typealias Stay = TimelineMomentReader.Stay
    private let origin = UUID()
    private let gym = UUID()
    private let home = UUID()
    private let calendar: Calendar = {
        var result = Calendar(identifier: .gregorian)
        result.timeZone = TimeZone(secondsFromGMT: 0)!
        return result
    }()
    private var now: Date {
        calendar.date(from: DateComponents(year: 2026, month: 12, day: 15, hour: 17))!
    }

    private func visit(_ daysAgo: Int, _ destination: UUID?, offset: Double = 0,
                       activity: String? = nil, source: UUID? = nil) -> [Stay] {
        let clock = calendar.date(byAdding: .day, value: -daysAgo, to: now)!.addingTimeInterval(offset)
        let stop = Stay(footprintID: UUID(), placeID: source ?? origin, startTime: clock.addingTimeInterval(-1800),
                        endTime: clock.addingTimeInterval(1800), activity: activity)
        guard let destination else { return [stop] }
        let next = Stay(footprintID: UUID(), placeID: destination, startTime: clock.addingTimeInterval(2700),
                        endTime: clock.addingTimeInterval(5400), activity: nil)
        return [stop, next]
    }

    private func match(_ rows: [Stay], activity: String? = nil) async -> TimelineMomentReader.Match? {
        await TimelineMomentReader().pattern(rows: rows.sorted { $0.startTime < $1.startTime },
            names: [origin: "起点", home: "家", gym: "健身房"], origin: origin, activity: activity,
            now: now, calendar: calendar)
    }

    func testRecurringArrivalsIgnoreContinuedOvernightStaysButKeepRealMidnightArrivals() async {
        let today = calendar.startOfDay(for: now)
        let rows = (1...42).reversed().flatMap { daysAgo -> [Stay] in
            let midnight = calendar.date(byAdding: .day, value: -daysAgo, to: today)!
            let place = daysAgo.isMultiple(of: 7) ? gym : home
            return [
                Stay(footprintID: UUID(), placeID: home, startTime: midnight.addingTimeInterval(-3600),
                     endTime: midnight, activity: nil),
                Stay(footprintID: UUID(), placeID: place, startTime: midnight,
                     endTime: midnight.addingTimeInterval(1800), activity: nil)
            ]
        }
        let matches = await TimelineMomentReader().recurringArrivals(
            rows: rows, names: [home: "家", gym: "健身房"], today: today, day: today, calendar: calendar
        )
        XCTAssertFalse(matches.contains { $0.destination == home && $0.estimate == today })
        XCTAssertTrue(matches.contains { $0.destination == gym && $0.estimate == today })
    }

    func testWeeklyRoutineSurvivesDifferentWeekdays() async {
        let rows = (1...42).flatMap { visit($0, $0.isMultiple(of: 7) ? gym : home) }
        let result = await match(rows)
        XCTAssertEqual(result?.destination, gym)
        XCTAssertEqual(result?.count, 6)
    }

    func testWeeklyArrivalNeedsEvidenceFromCurrentOrigin() async {
        let differentStart = [7, 14, 21, 28].flatMap { visit($0, gym, source: home) }
        let unsupported = await match(differentStart)
        XCTAssertNil(unsupported)
        let supported = await match(differentStart + visit(35, gym))
        XCTAssertEqual(supported?.destination, gym)
        XCTAssertEqual(supported?.count, 5)
    }

    func testAlternatingWeeks() async {
        let rows = (1...8).flatMap { visit($0 * 7, $0.isMultiple(of: 2) ? gym : home) }
        let result = await match(rows)
        XCTAssertEqual(result?.destination, gym)
    }

    func testLateStayCannotMovePastSchoolArrivalsIntoFuture() async {
        let current = calendar.date(bySettingHour: 21, minute: 35, second: 0, of: now)!
        let rows = [32, 28, 34, 27, 26].enumerated().flatMap { index, minute -> [Stay] in
            let day = calendar.date(byAdding: .day, value: -(index + 1) * 7, to: current)!
            let arrival = calendar.date(bySettingHour: 21, minute: minute, second: 0, of: day)!
            let start = day.addingTimeInterval(-Double(120 + index * 3) * 60)
            return [
                Stay(footprintID: UUID(), placeID: origin, startTime: start,
                     endTime: arrival.addingTimeInterval(-1200), activity: "亲子"),
                Stay(footprintID: UUID(), placeID: gym, startTime: arrival,
                     endTime: arrival.addingTimeInterval(1800), activity: nil)
            ]
        }
        let result = await TimelineMomentReader().pattern(
            rows: rows.sorted { $0.startTime < $1.startTime }, names: [origin: "家", gym: "学校"],
            origin: origin, activity: "亲子", now: current,
            calendar: calendar)
        XCTAssertNil(result)
    }

    func testStayStartOnlyChangesDeparture() async {
        let rows = (1...5).flatMap { visit($0 * 7, gym) }.sorted { $0.startTime < $1.startTime }
        let result = await match(rows)
        let arrival = now.addingTimeInterval(2700)
        XCTAssertEqual(result?.estimate, arrival)
        let reader = TimelineMomentReader()
        let early = await reader.departureRange(rows: rows, origin: origin, activity: nil, now: now,
            anchor: now.addingTimeInterval(-1800), arrival: arrival, calendar: calendar)
        XCTAssertEqual(early.first, now.addingTimeInterval(1800))
        let late = await reader.departureRange(rows: rows, origin: origin, activity: nil, now: now,
            anchor: now.addingTimeInterval(-600), arrival: arrival, calendar: calendar)
        XCTAssertTrue(late.isEmpty)
    }

    func testActivityExplainsDifferentDestinations() async {
        let rows = (1...8).flatMap { day in
            day.isMultiple(of: 2) ? visit(day * 7, gym, activity: "训练") : visit(day * 7, home)
        }
        let result = await match(rows, activity: "训练")
        XCTAssertEqual(result?.destination, gym)
        XCTAssertTrue(result?.label.contains("活动") == true)
    }

    func testOneDetourDoesNotVetoWeeklyHistory() async {
        let rows = (1...9).flatMap { visit($0 * 7, $0 == 2 ? home : gym) }
        let result = await match(rows)
        XCTAssertEqual(result?.destination, gym)
    }

    func testMissingStopsStillCountAndDuplicatesCannotAddVotes() async {
        let sparse = (1...8).flatMap { visit($0 * 7, [1, 4, 7].contains($0) ? gym : nil) }
        let result = await match(sparse)
        XCTAssertNil(result)
        let duplicates = await match(visit(7, gym) + visit(7, gym) + visit(14, gym))
        XCTAssertNil(duplicates)
    }

    func testRepeatedVisitsAcrossMidnightAreOrderedAndDeduplicated() async {
        let reader = TimelineMomentReader()
        let today = calendar.startOfDay(for: now)
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: today)!
        let names = [gym: "健身房", home: "家"]
        var rows: [Stay] = []
        for offset in (1...28).reversed() {
            let day = calendar.date(byAdding: .day, value: -offset, to: today)!
            for (hour, place) in [(8, gym), (18, gym), (20, home)] {
                let time = calendar.date(byAdding: .hour, value: hour, to: day)!
                rows.append(Stay(footprintID: UUID(), placeID: place, startTime: time,
                                 endTime: time.addingTimeInterval(1800), activity: nil))
            }
        }
        let rest = await reader.recurringArrivals(rows: rows, names: names, today: today, day: today, calendar: calendar)
        let next = await reader.recurringArrivals(rows: rows, names: names, today: today, day: tomorrow, calendar: calendar)
        let result = await reader.orderedForecasts(immediate: nil, later: next + rest,
                                                   now: now, origin: origin)
        XCTAssertEqual(result.map(\.destination), [gym, home, gym, gym, home])
        XCTAssertEqual(result.map { calendar.component(.hour, from: $0.estimate) }, [18, 20, 8, 18, 20])
        XCTAssertEqual(result.filter { $0.estimate >= tomorrow }.count, 3)
        XCTAssertTrue(result.allSatisfy { !$0.isNextStop })

        let atHome = await reader.orderedForecasts(immediate: nil, later: next + rest, now: now, origin: home)
        XCTAssertEqual(atHome.map(\.destination), [gym, gym, gym])
        let atGym = await reader.orderedForecasts(immediate: result.first, later: next + rest, now: now, origin: gym)
        XCTAssertEqual(atGym.map(\.destination), [home, home])
    }

    func testSameDayDuplicatesCannotCreateTomorrowRoutine() async {
        let today = calendar.startOfDay(for: now)
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: today)!
        let rows = (0..<6).flatMap { _ in visit(6, gym) }
        let result = await TimelineMomentReader().recurringArrivals(
            rows: rows, names: [gym: "健身房"], today: today, day: tomorrow, calendar: calendar)
        XCTAssertTrue(result.isEmpty)
    }
}
