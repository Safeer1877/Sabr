import SwiftUI

/// The small drawings of the needs, from the app's own file, in a box of 24 by 24.
enum Signs {
    static let box: CGFloat = 24

    private static let all: [String: Path] = bundledText("signs.tsv").split(separator: "\n").reduce(into: [:]) { found, line in
        let fields = line.split(separator: "\t")
        if fields.count == 2, !line.hasPrefix("#") { found[String(fields[0])] = path(fields[1]) }
    }

    static func of(_ key: String) -> Path? { all[key] }

    /// Reads lines (M, L), curves (C) and the end of a round (Z), which is all that the file uses.
    static func path(_ text: Substring) -> Path {
        var path = Path(), rest = text
        while let command = rest.popFirst() {
            let numbers = rest.prefix { !$0.isLetter }.split(separator: " ").compactMap { Double($0) }
            rest = rest.drop { !$0.isLetter }
            let points = stride(from: 0, to: numbers.count - 1, by: 2).map { CGPoint(x: numbers[$0], y: numbers[$0 + 1]) }
            switch command {
            case "M": points.first.map { path.move(to: $0) }
            case "L": points.forEach { path.addLine(to: $0) }
            case "C":
                for at in stride(from: 0, to: points.count - 2, by: 3) {
                    path.addCurve(to: points[at + 2], control1: points[at], control2: points[at + 1])
                }
            default: path.closeSubpath()
            }
        }
        return path
    }
}

struct SignView: View {
    let key: String
    var size: CGFloat = 24
    let color: Color

    var body: some View {
        Canvas { context, area in context.sign(key, area.width, CGPoint(x: area.width / 2, y: area.height / 2), color) }
            .frame(width: size, height: size)
            .accessibilityHidden(true)
    }
}

extension GraphicsContext {
    /// Draws a sign over the whole of `size` around the middle.
    func sign(_ key: String, _ size: CGFloat, _ centre: CGPoint, _ color: Color) {
        guard let sign = Signs.of(key) else { return }
        var here = self
        here.translateBy(x: centre.x - size / 2, y: centre.y - size / 2)
        here.scaleBy(x: size / Signs.box, y: size / Signs.box)
        here.stroke(sign, with: .color(color), style: StrokeStyle(lineWidth: 1.6, lineCap: .round, lineJoin: .round))
    }
}
