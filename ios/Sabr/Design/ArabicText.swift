import SwiftUI
import UIKit

/// Longer Arabic in the hand of the mushaf, always from right to left. iPhone's own text view sets it,
/// because only that lets the lines stand as close as they do in a printed page, and knows which ayah a
/// finger is on.
struct ArabicText: UIViewRepresentable {
    let text: NSAttributedString
    /// Gets the ayah that was tapped.
    var onTap: ((Int) -> Void)?

    func makeUIView(context: Context) -> UITextView {
        let view = UITextView(usingTextLayoutManager: false)
        view.isEditable = false
        view.isSelectable = false
        view.isScrollEnabled = false
        view.backgroundColor = .clear
        view.clipsToBounds = false
        view.adjustsFontForContentSizeCategory = false
        view.textContainer.lineFragmentPadding = 0
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        view.accessibilityLanguage = "ar"
        view.addGestureRecognizer(UITapGestureRecognizer(target: context.coordinator, action: #selector(Hand.tapped)))
        return view
    }

    func updateUIView(_ view: UITextView, context: Context) {
        context.coordinator.onTap = onTap
        view.isUserInteractionEnabled = onTap != nil
        guard !view.attributedText.isEqual(to: text) else { return }
        view.attributedText = text
        // The signs above the first line reach higher than the line itself.
        let size = (text.length > 0 ? text.attribute(.font, at: 0, effectiveRange: nil) as? UIFont : nil)?.pointSize ?? 25
        view.textContainerInset = UIEdgeInsets(top: size * 0.35, left: 0, bottom: size * 0.1, right: 0)
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UITextView, context: Context) -> CGSize? {
        guard let width = proposal.width, width > 0, width.isFinite else { return nil }
        return CGSize(width: width, height: uiView.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude)).height.rounded(.up))
    }

    func makeCoordinator() -> Hand { Hand() }

    final class Hand: NSObject {
        var onTap: ((Int) -> Void)?

        @objc func tapped(_ tap: UITapGestureRecognizer) {
            guard let view = tap.view as? UITextView, view.textStorage.length > 0 else { return }
            var place = tap.location(in: view)
            place.y -= view.textContainerInset.top
            let index = view.layoutManager.characterIndex(
                for: place, in: view.textContainer, fractionOfDistanceBetweenInsertionPoints: nil
            )
            if let ayah = view.textStorage.attribute(.ayah, at: min(index, view.textStorage.length - 1), effectiveRange: nil) as? Int {
                onTap?(ayah)
            }
        }
    }
}

extension NSAttributedString.Key {
    static let ayah = NSAttributedString.Key("app.sabr.ayah")
}

/// How the Arabic is set.
struct Script {
    /// As close as the lines can stand without the signs of one touching those of the next.
    private static let lineHeight: CGFloat = 1.95

    let size: CGFloat
    let ink: Color
    var alignment = NSTextAlignment.right

    var attributes: [NSAttributedString.Key: Any] {
        let paragraph = NSMutableParagraphStyle()
        paragraph.baseWritingDirection = .rightToLeft
        paragraph.alignment = alignment
        paragraph.minimumLineHeight = size * Self.lineHeight
        paragraph.maximumLineHeight = size * Self.lineHeight
        return [.font: Typeface.quran(size), .foregroundColor: UIColor(ink), .paragraphStyle: paragraph]
    }

    func write(_ text: String) -> NSAttributedString { NSAttributedString(string: text.keepingMarks, attributes: attributes) }

    /// Ayahs that follow each other as on a printed page, each with its sign, and the one that is being recited in light.
    func write(_ ayahs: [(number: Int, inSura: Int, words: String)], recited: Int, light: Color) -> NSAttributedString {
        let whole = NSMutableAttributedString()
        for ayah in ayahs {
            let start = whole.length
            whole.append(write(ayah.words + "\u{00A0}"))
            let sign = NSTextAttachment()
            sign.image = AyahSign.image(ayah.inSura, size: size, ink: ink)
            sign.bounds = CGRect(x: 0, y: -size * 0.36, width: size * 1.2, height: size * 1.2)
            whole.append(NSAttributedString(attachment: sign))
            whole.append(NSAttributedString(string: " "))
            let range = NSRange(location: start, length: whole.length - start)
            whole.addAttributes(attributes, range: range)
            whole.addAttribute(.ayah, value: ayah.number, range: range)
            if ayah.number == recited {
                whole.addAttribute(.backgroundColor, value: UIColor(light).withAlphaComponent(0.3), range: NSRange(location: start, length: range.length - 1))
            }
        }
        return whole
    }
}

/// The sign at the end of an ayah: a flower of eight petals around its number.
enum AyahSign {
    private static let kept = NSCache<NSString, UIImage>()

    static func image(_ number: Int, size: CGFloat, ink: Color) -> UIImage {
        let colour = UIColor(ink), side = size * 1.2
        let key = "\(number)/\(size)/\(colour)" as NSString
        if let ready = kept.object(forKey: key) { return ready }
        let made = UIGraphicsImageRenderer(size: CGSize(width: side, height: side)).image { page in
            let context = page.cgContext
            context.translateBy(x: side / 2, y: side / 2)
            context.setStrokeColor(colour.withAlphaComponent(0.75).cgColor)
            context.setLineWidth(max(0.8, size * 0.035))
            for turn in 0..<2 {
                context.saveGState()
                context.rotate(by: CGFloat(turn) * .pi / 4)
                let half = side * 0.31
                context.addPath(UIBezierPath(roundedRect: CGRect(x: -half, y: -half, width: half * 2, height: half * 2), cornerRadius: side * 0.06).cgPath)
                context.strokePath()
                context.restoreGState()
            }
            let digits = String(number).unicodeScalars.map { String(Unicode.Scalar($0.value - 0x30 + 0x660) ?? "٠") }.joined()
            let words = NSAttributedString(string: digits, attributes: [
                .font: Typeface.font(side * (number > 99 ? 0.27 : 0.34), weight: 600), .foregroundColor: colour,
            ])
            let area = words.size()
            words.draw(at: CGPoint(x: -area.width / 2, y: -area.height / 2))
        }
        kept.setObject(made, forKey: key)
        return made
    }
}
