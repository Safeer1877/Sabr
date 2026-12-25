import XCTest
@testable import Sabr

/// The files both apps share, read from the repository itself.
enum Shared {
    static func data(_ path: String) throws -> Data {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        return try Data(contentsOf: root.appendingPathComponent(path))
    }

    static func asset(_ path: String) throws -> Data { try data("app/src/main/assets/" + path) }

    static func text(_ path: String) throws -> String { String(decoding: try asset(path), as: UTF8.self) }
}

final class LightTests: XCTestCase {
    func testTextCanBeReadOnEveryPartOfTheSkyInEveryLight() {
        for light in Light.allCases {
            let c = light.colors
            let skies = [c.skyTop, c.skyMiddle, c.skyBottom].flatMap { [$0, blend($0, c.cloudOne), blend($0, c.cloudTwo)] }
            for (name, text) in [("ink", c.ink), ("soft ink", c.inkSoft), ("alarm", c.alarm)] {
                skies.forEach { readable("\(light) \(name)", text, $0) }
            }
        }
    }

    func testTextCanBeReadOnTheGroundAndOnButtonsInEveryLight() {
        for light in Light.allCases {
            let c = light.colors
            readable("\(light) ground", c.groundInk, c.ground)
            readable("\(light) alarm on ground", c.alarm, c.ground)
            readable("\(light) button", c.onInk, c.ink)
        }
    }

    func testTheLightFollowsTheLastPrayerThatHasBegun() {
        func at(_ hour: Int) -> Date { Date(timeIntervalSince1970: Double(hour) * 3_600) }
        let times = PrayerName.allCases.map { PrayerTime(name: $0, at: at(5 + $0.rawValue * 3)) }
        XCTAssertNil(Light.of(times, now: at(4)))
        let expected: [Int: Light] = [5: .fajr, 9: .duha, 12: .duha, 14: .asr, 17: .maghrib, 23: .isha]
        for (hour, light) in expected { XCTAssertEqual(Light.of(times, now: at(hour)), light) }
    }

    func testWithoutACityTheClockDecidesAndTheNightBelongsToIsha() {
        let expected: [Int: Light] = [2: .isha, 5: .fajr, 12: .duha, 16: .asr, 18: .maghrib, 23: .isha]
        for (hour, light) in expected { XCTAssertEqual(Light.of(hour: hour), light) }
    }

    func testTheColoursAreTheSameAsOnAndroid() throws {
        let kotlin = String(
            decoding: try Shared.data("core/src/main/kotlin/app/sabr/core/window/Light.kt"), as: UTF8.self
        )
        let theirs = colours(in: kotlin, assignedWith: " = ")
        let swift = String(decoding: try Shared.data("ios/Sabr/Window/Light.swift"), as: UTF8.self)
        XCTAssertEqual(theirs.count, Light.allCases.count * 17)
        XCTAssertEqual(theirs, colours(in: swift, assignedWith: ": "))
    }

    private func colours(in source: String, assignedWith sign: String) -> [String] {
        source.components(separatedBy: CharacterSet(charactersIn: ",\n")).compactMap { part in
            let sides = part.trimmingCharacters(in: .whitespaces).components(separatedBy: sign + "0x")
            return sides.count == 2 ? sides[0] + sides[1] : nil
        }
    }

    private func readable(_ what: String, _ text: Int, _ behind: Int) {
        let lights = [luminance(text), luminance(behind)].sorted()
        let contrast = (lights[1] + 0.05) / (lights[0] + 0.05)
        XCTAssertGreaterThanOrEqual(contrast, 4.5, what)
    }

    private func blend(_ one: Int, _ other: Int) -> Int {
        [16, 8, 0].reduce(0) { $0 + (((one >> $1 & 0xFF) + (other >> $1 & 0xFF)) / 2) << $1 }
    }

    private func luminance(_ colour: Int) -> Double {
        [(16, 0.2126), (8, 0.7152), (0, 0.0722)].reduce(0) { sum, part in
            let value = Double(colour >> part.0 & 0xFF) / 255
            return sum + part.1 * (value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4))
        }
    }
}

final class WindowMotionTests: XCTestCase {
    private let width: Float = 400, height: Float = 860, frame: Float = 1 / 60

    private func motion() throws -> WindowMotion {
        WindowMotion(shapes: try Shapes.read(try Shared.asset("window/shapes.bin")))
    }

    /// Ten seconds, which is longer than anything should take to settle.
    private func run(_ motion: WindowMotion, _ scene: Scene) {
        for index in 0..<600 {
            _ = motion.step(scene, width: width, height: height, seconds: frame, now: Double(index) / 60)
        }
    }

    func testEveryDigitTheAppCanShowIsInTheShapesFile() throws {
        let shapes = try Shapes.read(try Shared.asset("window/shapes.bin"))
        for digit in "0123456789:٠١٢٣٤٥٦٧٨٩۴۵۶۷" { XCTAssertNotNil(shapes[String(digit)], "No shape for \(digit)") }
        for name in ["sabr", "moon", "needle", "arch0", "arch1", "arch2", "foot", "pane", "roof", "ring", "flame"] { XCTAssertNotNil(shapes[name], name) }
        for (name, shape) in shapes {
            let mesh = shape.solid()
            XCTAssertGreaterThan(shape.width, 0, name)
            XCTAssertEqual(mesh.triangles.count % 3, 0, name)
            XCTAssertLessThan(Int(mesh.triangles.max() ?? 0), mesh.corners.count / 6, name)
        }
    }

    func testEverySubjectComesToRestSoThatNothingIsDrawnWhileNothingMoves() throws {
        let subjects: [Subject] = [.places, .nothing, .number("6:59"), .word, .arches, .needle(turn: 0.2, isFacing: false)]
        for subject in subjects {
            let motion = try motion()
            run(motion, Scene(subject: subject, day: "23", stars: 23, layers: [true, false]))
            XCTAssertFalse(motion.isMoving, "\(subject) never rests")
        }
    }

    func testEveryPlaceHasAnObjectOfItsOwn() throws {
        let motion = try motion()
        let expected = ["2", "moon", nil, "flame", nil]
        for (place, name) in expected.enumerated() {
            var scene = Scene(subject: .places, day: "23", stars: 23, layers: [true])
            scene.sun = nil
            scene.place = ScenePlace(page: Float(place), isRightToLeft: false, scroll: 0, stage: 460, top: 0, horizon: 700)
            run(motion, scene)
            let shapes = motion.step(scene, width: width, height: height, seconds: frame, now: 11).solids.map(\.shape)
            XCTAssertFalse(shapes.isEmpty, "Nothing in place \(place)")
            if let name { XCTAssertTrue(shapes.contains(name), "\(shapes) in place \(place)") }
            XCTAssertEqual(shapes.contains("flame"), place == 3, "The flame belongs to the hadiths alone")
        }
    }

    func testAChangeStartsTheDrawingAgainAndItRestsAgain() throws {
        let first = Scene(day: "9", stars: 9)
        let changes: [(inout Scene) -> Void] = [
            { $0.light = .asr }, { $0.day = "10" }, { $0.isOn = false }, { $0.spins = 1 },
            { $0.isLookOpen = true }, { $0.subject = .nothing }, { $0.held = 0.5 },
        ]
        for (index, change) in changes.enumerated() {
            let motion = try motion()
            run(motion, first)
            var scene = first
            change(&scene)
            _ = motion.step(scene, width: width, height: height, seconds: frame, now: 0)
            XCTAssertTrue(motion.isMoving, "Change \(index) does not move")
            run(motion, scene)
            XCTAssertFalse(motion.isMoving, "Change \(index) never rests")
        }
    }

    func testTheStringOfBeadsStaysInTheRoomThatAPageLeavesForIt() throws {
        for room in [Float(180), 220, 300] {
            let motion = try motion()
            var scene = Scene(subject: .places, beads: "12", beadsLit: 12, beadSteps: 12)
            scene.place = ScenePlace(page: 4, stage: room, top: 34, horizon: 700)
            run(motion, scene)
            let solids = motion.step(scene, width: width, height: height, seconds: frame, now: 10).solids
            let tops = solids.filter { $0.shape == "bead" }.map { bead -> Float in
                let middle = bead.model.applied(to: SIMD4(0, 0, 0, 1)), edge = bead.model.applied(to: SIMD4(1, 0, 0, 1))
                return middle.y - abs(edge.x - middle.x)
            }
            XCTAssertEqual(tops.count, 33)
            XCTAssertGreaterThanOrEqual(tops.min() ?? 0, scene.place.top, "The beads reach out of a room of \(room)")
        }
    }

    func testBreathingKeepsMovingButNotWhereTheUserAskedForLessMotion() throws {
        let breath = Scene(light: .isha, subject: .breath(since: 0))
        let moving = try motion()
        run(moving, breath)
        XCTAssertTrue(moving.isMoving)
        let still = try motion()
        var calm = breath
        calm.moves = false
        _ = still.step(calm, width: width, height: height, seconds: frame, now: 0)
        XCTAssertFalse(still.isMoving)
    }

    func testOneFrameIsEnoughForAnyChangeWhereMotionIsOff() throws {
        let motion = try motion()
        var scene = Scene(moves: false, day: "9")
        _ = motion.step(scene, width: width, height: height, seconds: frame, now: 0)
        scene.light = .ward
        scene.day = "10"
        scene.subject = .number("0:42")
        _ = motion.step(scene, width: width, height: height, seconds: frame, now: 0)
        XCTAssertFalse(motion.isMoving)
    }

    func testTheNumberHangsInTheMiddleOfTheWindow() throws {
        let motion = try motion()
        let scene = Scene(day: "128", stars: 128)
        run(motion, scene)
        let pose = motion.step(scene, width: width, height: height, seconds: frame, now: 10)
        XCTAssertEqual(pose.solids.map(\.shape), ["1", "2", "8"])
        let shapes = try Shapes.read(try Shared.asset("window/shapes.bin"))
        let places = pose.solids.flatMap { placed -> [Float] in
            guard let shape = shapes[placed.shape] else { return [] }
            return [shape.left, shape.right].map { placed.model.applied(to: SIMD4($0, 360, 0, 1)).x }
        }
        let middle = ((places.min() ?? 0) + (places.max() ?? 0)) / 2
        XCTAssertEqual(middle, width / 2, accuracy: 6)
    }

    func testTheBreathIsFourSecondsInOneHeldAndSixOut() {
        let expected: [Double: Breathing.Step] = [
            0: .breatheIn, 3.9: .breatheIn, 4.5: .hold, 5.1: .breatheOut, 10.9: .breatheOut, 11.1: .breatheIn,
        ]
        for (seconds, step) in expected { XCTAssertEqual(Breathing.step(seconds), step) }
    }

    func testDigitsRollOnlyWhereTheyChanged() {
        var wheels = Wheels()
        wheels.show("119", rolls: true)
        XCTAssertTrue(wheels.isResting)
        wheels.show("120", rolls: true)
        XCTAssertEqual(wheels.all.map { $0.progress < 1 }, [false, true, true])
        for _ in 0..<200 { wheels.step(frame) }
        XCTAssertTrue(wheels.isResting)
        XCTAssertEqual(String(wheels.all.map(\.shown)), "120")
    }
}
