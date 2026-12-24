import Foundation

/// Small 4 by 4 matrices, stored column by column as graphics chips expect them.
struct Matrix: Equatable {
    var x: SIMD4<Float>, y: SIMD4<Float>, z: SIMD4<Float>, w: SIMD4<Float>

    static func * (a: Matrix, b: Matrix) -> Matrix {
        Matrix(x: a.applied(to: b.x), y: a.applied(to: b.y), z: a.applied(to: b.z), w: a.applied(to: b.w))
    }

    func applied(to v: SIMD4<Float>) -> SIMD4<Float> {
        let left = x * v.x + y * v.y
        let right = z * v.z + w * v.w
        return left + right
    }

    static func chain(_ steps: Matrix...) -> Matrix {
        steps.dropFirst().reduce(steps[0]) { $0 * $1 }
    }

    static func move(_ x: Float, _ y: Float, _ z: Float = 0) -> Matrix {
        var matrix = scale(1)
        matrix.w = SIMD4(x, y, z, 1)
        return matrix
    }

    static func scale(_ size: Float) -> Matrix { scale(size, size, size) }

    static func scale(_ x: Float, _ y: Float, _ z: Float) -> Matrix {
        Matrix(x: SIMD4(x, 0, 0, 0), y: SIMD4(0, y, 0, 0), z: SIMD4(0, 0, z, 0), w: SIMD4(0, 0, 0, 1))
    }

    static func turnX(_ angle: Float) -> Matrix {
        let c = cos(angle), s = sin(angle)
        return Matrix(x: SIMD4(1, 0, 0, 0), y: SIMD4(0, c, s, 0), z: SIMD4(0, -s, c, 0), w: SIMD4(0, 0, 0, 1))
    }

    static func turnY(_ angle: Float) -> Matrix {
        let c = cos(angle), s = sin(angle)
        return Matrix(x: SIMD4(c, 0, -s, 0), y: SIMD4(0, 1, 0, 0), z: SIMD4(s, 0, c, 0), w: SIMD4(0, 0, 0, 1))
    }

    static func turnZ(_ angle: Float) -> Matrix {
        let c = cos(angle), s = sin(angle)
        return Matrix(x: SIMD4(c, s, 0, 0), y: SIMD4(-s, c, 0, 0), z: SIMD4(0, 0, 1, 0), w: SIMD4(0, 0, 0, 1))
    }
}
