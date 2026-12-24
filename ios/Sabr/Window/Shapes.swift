import Foundation

/// A solid, ready to draw: place and outward direction of every corner (6 numbers), and its triangles.
struct Mesh {
    var corners: [Float]
    var triangles: [UInt16]
}

/// The flat outline a solid is made from. Units are thousandths of a letter's height.
struct Shape {
    let bevel: Float, half: Float
    let left: Float, bottom: Float, right: Float, top: Float
    let contours: [Int]
    /// Each point's place, and the direction out of the shape there.
    let points: [SIMD4<Float>]
    let face: [UInt16]

    var width: Float { right - left }

    private static let edgeSteps = 9

    /// Sweeps a round edge along the outline, from the front face round to the back face.
    func solid() -> Mesh {
        struct Ring { let out: Float, forward: Float, side: Float }
        let angles = (0...Self.edgeSteps).map { Float($0) * .pi / 2 / Float(Self.edgeSteps) }
        let rings = angles.map { Ring(out: sin($0), forward: cos($0), side: 1) }
            + angles.reversed().map { Ring(out: sin($0), forward: -cos($0), side: -1) }
        var mesh = Mesh(corners: [], triangles: [])
        mesh.corners.reserveCapacity(rings.count * points.count * 6)
        for ring in rings {
            for point in points {
                mesh.corners += [
                    point.x + point.z * bevel * ring.out,
                    point.y + point.w * bevel * ring.out,
                    ring.side * (half - bevel) + ring.forward * bevel,
                    point.z * ring.out, point.w * ring.out, ring.forward,
                ]
            }
        }
        mesh.triangles = edges(rings: rings.count) + face + backFace(from: (rings.count - 1) * points.count)
        return mesh
    }

    /// Two triangles between every two points and the same two points one ring further.
    private func edges(rings: Int) -> [UInt16] {
        var triangles: [UInt16] = []
        for ring in 0..<(rings - 1) {
            var start = ring * points.count
            for length in contours {
                for point in 0..<length {
                    let here = start + point, next = start + (point + 1) % length
                    let further = here + points.count, nextFurther = next + points.count
                    triangles += [here, further, next, next, further, nextFurther].map { UInt16($0) }
                }
                start += length
            }
        }
        return triangles
    }

    /// The back face is seen from behind, so its triangles run the other way round.
    private func backFace(from back: Int) -> [UInt16] {
        let first = UInt16(back)
        var triangles: [UInt16] = []
        for at in stride(from: 0, to: face.count, by: 3) {
            triangles += [first + face[at], first + face[at + 2], first + face[at + 1]]
        }
        return triangles
    }
}

/// Reads the file that scripts/window/shapes.py writes for both apps.
enum Shapes {
    struct NotShapes: Error {}

    static func read(_ data: Data) throws -> [String: Shape] {
        var file = Reader(bytes: [UInt8](data))
        guard try file.text(4) == "SWS1" else { throw NotShapes() }
        var shapes: [String: Shape] = [:]
        for _ in 0..<(try file.short()) {
            let name = try file.text(Int(try file.byte()))
            shapes[name] = try file.shape()
        }
        return shapes
    }

    /// A round bead of radius one.
    static func bead() -> Mesh {
        let rings = 18, steps = 24
        var mesh = Mesh(corners: [], triangles: [])
        for ring in 0...rings {
            let down = Float(ring) * .pi / Float(rings)
            for step in 0...steps {
                let round = Float(step) * 2 * .pi / Float(steps)
                let place = [sin(down) * cos(round), cos(down), sin(down) * sin(round)]
                mesh.corners += place + place
            }
        }
        for ring in 0..<rings {
            for step in 0..<steps {
                let here = ring * (steps + 1) + step, below = here + steps + 1
                mesh.triangles += [here, here + 1, below, here + 1, below + 1, below].map { UInt16($0) }
            }
        }
        return mesh
    }

    private struct Reader {
        let bytes: [UInt8]
        var at = 0

        mutating func byte() throws -> UInt8 {
            guard at < bytes.count else { throw NotShapes() }
            defer { at += 1 }
            return bytes[at]
        }

        mutating func short() throws -> UInt16 { UInt16(try byte()) | UInt16(try byte()) << 8 }

        mutating func int() throws -> UInt32 { UInt32(try short()) | UInt32(try short()) << 16 }

        mutating func float() throws -> Float { Float(bitPattern: try int()) }

        mutating func text(_ length: Int) throws -> String {
            String(decoding: try (0..<length).map { _ in try byte() }, as: UTF8.self)
        }

        mutating func shape() throws -> Shape {
            let sizes = try (0..<6).map { _ in try float() }
            let contours = try (0..<Int(try short())).map { _ in Int(try short()) }
            let points = try (0..<contours.reduce(0, +)).map { _ -> SIMD4<Float> in
                let numbers = try (0..<4).map { _ in Float(Int16(bitPattern: try short())) }
                return SIMD4(numbers[0] / 10, numbers[1] / 10, numbers[2] / 10_000, numbers[3] / 10_000)
            }
            let face = try (0..<Int(try int())).map { _ in try short() }
            return Shape(
                bevel: sizes[0], half: sizes[1], left: sizes[2], bottom: sizes[3], right: sizes[4], top: sizes[5],
                contours: contours, points: points, face: face
            )
        }
    }
}
