import Foundation

/// How far a compass needle is from true north, by the World Magnetic Model of NOAA and the British
/// Geological Survey. The iPhone would tell this too, but only to apps that may see where the user is.
struct Magnetism {
    private struct Term { var g = 0.0, h = 0.0, gDrift = 0.0, hDrift = 0.0 }

    private static let degree = 12
    private var terms = Array(repeating: Array(repeating: Term(), count: degree + 1), count: degree + 1)
    private var epoch = 0.0

    /// `text` is the model's own file, a line for every term.
    init?(_ text: String) {
        let lines = text.split(separator: "\n").map { $0.split(separator: " ").map(String.init) }
        guard let epoch = lines.first?.first.flatMap(Double.init) else { return nil }
        self.epoch = epoch
        for line in lines.dropFirst() where line.count == 6 {
            guard let n = Int(line[0]), let m = Int(line[1]), n <= Self.degree, m <= n else { continue }
            let numbers = line.dropFirst(2).compactMap(Double.init)
            guard numbers.count == 4 else { return nil }
            terms[n][m] = Term(g: numbers[0], h: numbers[1], gDrift: numbers[2], hDrift: numbers[3])
        }
    }

    /// Degrees to add to a magnetic heading to get a true one.
    func declination(latitude: Double, longitude: Double, year: Double) -> Double {
        let radians = Double.pi / 180
        // The poles have no east and west.
        let geodetic = min(89.9, max(-89.9, latitude)) * radians
        let lambda = longitude * radians
        // From the earth's true, slightly flat shape to the sphere the model is written for.
        let a = 6378.137, b = 6356.7523142
        let curve = a * a / sqrt(pow(a * cos(geodetic), 2) + pow(b * sin(geodetic), 2))
        let across = curve * cos(geodetic)
        let up = curve * (b * b) / (a * a) * sin(geodetic)
        let radius = hypot(across, up)
        let phi = atan2(up, across)

        let (p, dp) = legendre(phi)
        var north = 0.0, east = 0.0, down = 0.0
        for n in 1...Self.degree {
            let reach = pow(6371.2 / radius, Double(n + 2))
            for m in 0...n {
                let term = terms[n][m], years = year - epoch
                let g = term.g + years * term.gDrift, h = term.h + years * term.hDrift
                let c = cos(Double(m) * lambda), s = sin(Double(m) * lambda)
                north -= reach * (g * c + h * s) * dp[n][m]
                east += reach * Double(m) * (g * s - h * c) * p[n][m] / cos(phi)
                down -= reach * Double(n + 1) * (g * c + h * s) * p[n][m]
            }
        }
        let tilt = phi - geodetic
        return atan2(east, north * cos(tilt) - down * sin(tilt)) / radians
    }

    /// Schmidt's half-normalised functions of the latitude, and how they change with it.
    private func legendre(_ phi: Double) -> ([[Double]], [[Double]]) {
        let empty = Array(repeating: Array(repeating: 0.0, count: Self.degree + 1), count: Self.degree + 1)
        var p = empty, dp = empty
        let x = sin(phi), z = cos(phi)
        p[0][0] = 1
        for n in 1...Self.degree {
            for m in 0...n {
                if n == m {
                    let k = n == 1 ? 1 : sqrt((2 * Double(n) - 1) / (2 * Double(n)))
                    p[n][m] = k * z * p[n - 1][m - 1]
                    dp[n][m] = k * (z * dp[n - 1][m - 1] - x * p[n - 1][m - 1])
                } else {
                    let whole = sqrt(Double(n * n - m * m))
                    let one = Double(2 * n - 1) / whole
                    let two = n - 2 >= m ? sqrt(Double((n - 1) * (n - 1) - m * m)) / whole : 0
                    p[n][m] = one * x * p[n - 1][m] - two * (n >= 2 ? p[n - 2][m] : 0)
                    dp[n][m] = one * (x * dp[n - 1][m] + z * p[n - 1][m]) - two * (n >= 2 ? dp[n - 2][m] : 0)
                }
            }
        }
        return (p, dp)
    }
}
