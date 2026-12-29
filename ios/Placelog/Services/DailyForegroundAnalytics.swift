import Foundation
import Aptabase

enum DailyForegroundReportGate {
    static func dayKey(at date: Date, timeZone: TimeZone = .autoupdatingCurrent) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let day = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", day.year!, day.month!, day.day!)
    }

    static func nextCheckDelay(at date: Date, timeZone: TimeZone = .autoupdatingCurrent) -> TimeInterval {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let midnight = calendar.dateInterval(of: .day, for: date)?.end ?? date.addingTimeInterval(60)
        // Re-evaluate time-zone and clock changes at least every minute.
        return max(0.1, min(60, midnight.timeIntervalSince(date)))
    }
}

@MainActor
enum DailyForegroundAnalytics {
    #if DEBUG
    private static let key = "analytics.lastForegroundDay.debug"
    #else
    private static let key = "analytics.lastForegroundDay.release"
    #endif

    static func run() async {
        while !Task.isCancelled {
            let now = Date()
            let day = DailyForegroundReportGate.dayKey(at: now)
            if UserDefaults.standard.string(forKey: key) != day {
                Aptabase.shared.trackEvent("daily_heartbeat")
                // SDK retries transient failures with the original event;
                // avoid enqueuing a duplicate on subsequent foreground entries.
                UserDefaults.standard.set(day, forKey: key)
                Aptabase.shared.flush()
            }
            do {
                try await Task.sleep(for: .seconds(DailyForegroundReportGate.nextCheckDelay(at: now)))
            } catch { return }
        }
    }
}
