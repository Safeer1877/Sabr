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

    func testWhereTheSunDoesNotSetTheNearestPlaceWhereItDoesIsFollowed() throws {
        let zone = try zone(tromso), calculator = PrayerCalculator(settings: PrayerSettings(city: tromso))
        for month in 1...12 {
            for dayOfMonth in [1, 11, 21] {
                let times = calculator.times(on: try day(2026, month, dayOfMonth, in: tromso), in: zone)
                XCTAssertEqual(times.map(\.name), PrayerName.allCases, "\(month)-\(dayOfMonth)")
                XCTAssertEqual(times.map(\.at), times.map(\.at).sorted(), "\(month)-\(dayOfMonth)")
            }
        }
        XCTAssertTrue(calculator.isEstimated(on: try day(2026, 6, 21, in: tromso), in: zone))
        XCTAssertFalse(calculator.isEstimated(on: try day(2026, 3, 21, in: tromso), in: zone))
    }

    func testAPointOnTheMapBecomesTheCitySomeoneThereWouldName() throws {
        let cities = CityDirectory(try Shared.text("prayer/cities.tsv"))
        XCTAssertEqual(cities.nearest(latitude: 31.47, longitude: 74.41)?.name, "Lahore")
        XCTAssertEqual(cities.nearest(latitude: 51.50, longitude: -0.09)?.name, "London")
        XCTAssertEqual(cities.nearest(latitude: 21.42, longitude: 39.83)?.countryCode, "SA")
        XCTAssertNil(cities.nearest(latitude: -40, longitude: -110), "the middle of an ocean")
    }
}

/// The times on the board of the user's own mosque, and Jumu'ah.
final class MosqueTests: XCTestCase {
    private let zone = TimeZone(identifier: "Asia/Karachi") ?? .current
    private let friday = "2026-01-09"

    private var settings: PrayerSettings {
        var lahore = PrayerSettings(city: City(name: "Lahore", countryCode: "PK", latitude: 31.558, longitude: 74.35071, timeZone: "Asia/Karachi"))
        lahore.mosque[.dhuhr] = 13 * 60
        lahore.mosque[.asr] = 16 * 60 + 15
        lahore.mosque[.maghrib] = 5
        lahore.mosque.jumuah = MosqueTimes.usualJumuah
        return lahore
    }

    private func at(_ day: String, _ time: String = "12:00") throws -> Date { try XCTUnwrap(ISO8601DateFormatter().date(from: "\(day)T\(time):00+05:00")) }

    private func time(_ name: PrayerName, _ day: String, _ settings: PrayerSettings? = nil) throws -> PrayerTime {
        let times = PrayerCalculator(settings: settings ?? self.settings).times(on: try at(day), in: zone)
        return try XCTUnwrap(times.first { $0.name == name })
    }

    func testOnFridayTheDayWaitsForTheSermonAndOnOtherDaysForTheStartOfDhuhr() throws {
        let jumuah = try time(.dhuhr, friday), saturday = try time(.dhuhr, "2026-01-10")
        XCTAssertTrue(jumuah.isJumuah)
        XCTAssertEqual(jumuah.moment, try at(friday, "13:30"))
        XCTAssertEqual(jumuah.at, try at(friday, "12:11"))
        XCTAssertFalse(saturday.isJumuah)
        XCTAssertEqual(saturday.mosqueAt, try at("2026-01-10", "13:00"))
        XCTAssertEqual(saturday.moment, saturday.at)
        XCTAssertEqual(PrayerCalculator(settings: settings).next(after: try at(friday, "13:10"), in: zone)?.name, .dhuhr)
    }

    func testMaghribIsCountedFromSunsetAndATimeTheSeasonHasOvertakenIsNotShown() throws {
        let maghrib = try time(.maghrib, friday)
        XCTAssertEqual(maghrib.mosqueAt, maghrib.at.addingTimeInterval(300))
        XCTAssertNil(try time(.asr, "2026-06-19").mosqueAt, "Hanafi Asr in Lahore begins after five in June")
        var early = settings
        early.mosque.jumuah = 11 * 60
        XCTAssertNil(try time(.dhuhr, friday, early).mosqueAt)
    }

    func testWhatAnOlderSabrWroteIsStillRead() throws {
        var written = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(settings)) as? [String: Any])
        XCTAssertEqual(try JSONDecoder().decode(PrayerSettings.self, from: JSONSerialization.data(withJSONObject: written)), settings)
        written["mosque"] = nil
        let old = try JSONDecoder().decode(PrayerSettings.self, from: JSONSerialization.data(withJSONObject: written))
        XCTAssertTrue(old.mosque.isEmpty)
        XCTAssertEqual(old.city.name, "Lahore")
    }
}

/// Holds Sabr's times against ones that others worked out: the official calendars of Turkey, Malaysia and
/// Indonesia, and AlAdhan for 45 cities on every continent, through all seasons.
final class PrayerWorldTests: XCTestCase {
    func testTheTimesAgreeWithOfficialCalendarsAndAnIndependentSource() throws {
        let rows = String(decoding: try Shared.data("core/src/test/resources/prayer/world.tsv"), as: UTF8.self).cut("\n")
            .filter { !$0.isEmpty && !$0.hasPrefix("#") }.map { $0.cut("\t").map(String.init) }
        XCTAssertGreaterThan(rows.count, 240)
        for row in rows {
            let city = City(
                name: row[0], countryCode: row[1], latitude: try XCTUnwrap(Double(row[2])), longitude: try XCTUnwrap(Double(row[3])), timeZone: row[4]
            )
            let zone = try XCTUnwrap(TimeZone(identifier: row[4])), isOfficial = row[5] != "aladhan"
            var settings = PrayerSettings(city: city), calendar = Calendar(identifier: .gregorian)
            // It reckons with 12 degrees for France, which Sabr offers but does not choose by itself.
            if city.countryCode == "FR", !isOfficial { settings.method = .france }
            calendar.timeZone = zone
            let day = row[6].cut("-").compactMap { Int($0) }
            let noon = try XCTUnwrap(calendar.date(from: DateComponents(year: day[0], month: day[1], day: day[2], hour: 12)))
            for time in PrayerCalculator(settings: settings).times(on: noon, in: zone) {
                // That source takes the sun's height at the wrong hour for Asr. Dubai's own calendar moves sunrise by three minutes.
                if !isOfficial, time.name == .asr { continue }
                let clock = row[7 + time.name.rawValue].cut(":").compactMap { Int($0) }
                let ours = calendar.component(.hour, from: time.at) * 60 + calendar.component(.minute, from: time.at)
                // Which hour Morocco keeps is a matter of the phone's time zone list, and that has changed.
                let round = city.countryCode == "MA" ? 60 : 1_440
                let apart = abs(ours - clock[0] * 60 - clock[1]) % round, allowed = isOfficial ? 2 : settings.method == .dubai ? 3 : 1
                XCTAssertLessThanOrEqual(min(apart, round - apart), allowed, "\(city.name) \(row[6]) \(time.name)")
            }
        }
    }
}
