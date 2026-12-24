import XCTest
@testable import Sabr

final class PrayerTests: XCTestCase {
    private let makkah = City(name: "Makkah", countryCode: "SA", latitude: 21.4225, longitude: 39.8262, timeZone: "Asia/Riyadh")
    private let lahore = City(name: "Lahore", countryCode: "PK", latitude: 31.558, longitude: 74.35071, timeZone: "Asia/Karachi")
    private let london = City(name: "London", countryCode: "GB", latitude: 51.50853, longitude: -0.12574, timeZone: "Europe/London")
    private let tromso = City(name: "Tromsø", countryCode: "NO", latitude: 69.6489, longitude: 18.95508, timeZone: "Europe/Oslo")

    private func zone(_ city: City) throws -> TimeZone { try XCTUnwrap(TimeZone(identifier: city.timeZone)) }

    private func day(_ year: Int, _ month: Int, _ day: Int, hour: Int = 12, in city: City) throws -> Date {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try zone(city)
        return try XCTUnwrap(calendar.date(from: DateComponents(year: year, month: month, day: day, hour: hour)))
    }

    private func time(_ name: PrayerName, _ settings: PrayerSettings, _ date: Date) throws -> Date {
        let times = PrayerCalculator(settings: settings).times(on: date, in: try zone(settings.city))
        return try XCTUnwrap(times.first { $0.name == name }).at
    }

    func testTheQiblaMatchesWellKnownBearings() {
        XCTAssertEqual(PrayerCalculator(settings: PrayerSettings(city: london)).qiblaDegrees, 118.99, accuracy: 0.5)
    }

    /// The table was worked out by the Android app.
    func testTheTimesAreTheSameAsOnAndroid() throws {
        let expected: [(City, Int, Int, [Int])] = PrayerTable.rows(makkah: makkah, lahore: lahore, london: london)
        for (city, month, dayOfMonth, seconds) in expected {
            let date = try day(2026, month, dayOfMonth, in: city)
            let times = PrayerCalculator(settings: PrayerSettings(city: city)).times(on: date, in: try zone(city))
            XCTAssertEqual(times.map { Int($0.at.timeIntervalSince1970) }, seconds, "\(city.name) \(month)-\(dayOfMonth)")
        }
    }

    func testEveryDayOfTheYearHasSixOrderedTimesOnTheRightDate() throws {
        for city in [makkah, lahore, london] {
            let zone = try zone(city), start = try day(2026, 1, 1, in: city)
            var calendar = Calendar(identifier: .gregorian)
            calendar.timeZone = zone
            let calculator = PrayerCalculator(settings: PrayerSettings(city: city))
            for offset in 0..<365 {
                let date = try XCTUnwrap(calendar.date(byAdding: .day, value: offset, to: start))
                let times = calculator.times(on: date, in: zone)
                XCTAssertEqual(times.map(\.name), PrayerName.allCases)
                XCTAssertEqual(times.map(\.at), times.map(\.at).sorted())
                XCTAssertTrue(calendar.isDate(times[2].at, inSameDayAs: date))
            }
        }
    }

    func testHanafiAsrIsLaterAndTheMosqueAdjustmentMovesOnePrayer() throws {
        let date = try day(2026, 5, 1, in: lahore)
        var settings = PrayerSettings(city: lahore)
        XCTAssertEqual(settings.asrRule, .hanafi)
        let later = try time(.asr, settings, date), isha = try time(.isha, settings, date)
        settings[adjustment: .asr] = -3
        XCTAssertEqual(try time(.asr, settings, date), later.addingTimeInterval(-180))
        XCTAssertEqual(try time(.isha, settings, date), isha)
        settings[adjustment: .asr] = 0
        settings.asrRule = .standard
        XCTAssertLessThan(try time(.asr, settings, date), later)
    }

    func testUmmAlQuraIshaFollowsMaghribBy90MinutesAndBy120InRamadan() throws {
        for (month, dayOfMonth, minutes) in [(1, 10, 90.0), (3, 1, 120.0)] {
            let settings = PrayerSettings(city: makkah), date = try day(2026, month, dayOfMonth, in: makkah)
            let gap = try time(.isha, settings, date).timeIntervalSince(try time(.maghrib, settings, date))
            XCTAssertEqual(gap, minutes * 60)
        }
    }

    func testTheNextPrayerAfterIshaIsTomorrowsFajr() throws {
        let night = try day(2026, 5, 1, hour: 23, in: lahore)
        let next = PrayerCalculator(settings: PrayerSettings(city: lahore)).next(after: night, in: try zone(lahore))
        XCTAssertEqual(next?.name, .fajr)
        XCTAssertGreaterThan(try XCTUnwrap(next).at, night)
    }

    func testWhereTheSunDoesNotSetThereAreNoWrongTimesAndNoCrash() throws {
        let calculator = PrayerCalculator(settings: PrayerSettings(city: tromso))
        let date = try day(2026, 6, 21, in: tromso)
        let times = calculator.times(on: date, in: try zone(tromso))
        XCTAssertEqual(times.map(\.at), times.map(\.at).sorted())
        _ = calculator.next(after: date, in: try zone(tromso))
    }

    func testHijriDatesFollowUmmAlQura() {
        XCTAssertEqual(HijriDate(DateComponents(year: 2026, month: 2, day: 18)), HijriDate(year: 1447, month: 9, day: 1))
    }

    func testCitiesAreFoundHoweverTheyAreTyped() throws {
        let cities = CityDirectory(try Shared.text("prayer/cities.tsv"))
        XCTAssertGreaterThan(cities.count, 20_000)
        for query in ["karachi", "Karach", "کراچی", "كراتشي", " KARACHI "] {
            XCTAssertEqual(cities.search(query).first?.name, "Karachi", query)
        }
        XCTAssertTrue(cities.inTimeZone("Asia/Karachi").contains { $0.name == "Karachi" })
        XCTAssertTrue(cities.search("  ").isEmpty)
    }

    
    func testTheCompassIsCorrectedByTheWorldMagneticModel() throws {
        let file = String(decoding: try Shared.data("ios/Sabr/Resources/magnetism.cof"), as: UTF8.self)
        let model = try XCTUnwrap(Magnetism(file))
        for (latitude, longitude, year, expected) in MagnetismTable.rows {
            let found = model.declination(latitude: latitude, longitude: longitude, year: year)
            XCTAssertEqual(found, expected, accuracy: 0.05, "\(latitude), \(longitude)")
        }
    }
}
