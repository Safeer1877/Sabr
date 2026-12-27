import SwiftUI

/// How the words of a hadith are written on a card, on the screen and in a picture alike.
enum CardText {
    static let ink = UIColor(red: 1, green: 0.98, blue: 0.94, alpha: 1)
    static let light = UIColor(red: 1, green: 0.867, blue: 0.659, alpha: 1)
    static let quiet: CGFloat = 0.8
    /// Longer ones are read whole when the card is opened.
    static let longest = 620

    /// Few words may be large.
    static func size(_ letters: Int) -> CGFloat {
        switch letters {
        case ...110: return 29
        case ...180: return 25
        case ...280: return 22
        case ...420: return 19
        default: return 17
        }
    }

    /// Letters with vowel signs need more air than Latin ones.
    static func line(_ text: String) -> CGFloat { text.isRightToLeft ? 1.85 : 1.42 }

    /// What was said, and what stands around it, in turn.
    static func pieces(_ text: String) -> [(text: Substring, isSaid: Bool)] {
        let said = Spoken.parts(text)
        guard !said.isEmpty else { return [(text[...], true)] }
        var pieces: [(Substring, Bool)] = [], from = text.startIndex
        for part in said {
            if part.lowerBound > from { pieces.append((text[from..<part.lowerBound], false)) }
            pieces.append((text[part], true))
            from = part.upperBound
        }
        if from < text.endIndex { pieces.append((text[from...], false)) }
        return pieces
    }

    /// What was said stands in full light; the names of those who passed it on are quieter.
    static func write(_ text: String, size: CGFloat, alignment: NSTextAlignment, hasShade: Bool = false) -> NSAttributedString {
        let whole = NSMutableAttributedString(), said = Typeface.font(size, weight: 700), around = Typeface.font(size, weight: 500)
        for piece in pieces(text) {
            whole.append(NSAttributedString(string: String(piece.text), attributes: [
                .font: piece.isSaid ? said : around, .foregroundColor: ink.withAlphaComponent(piece.isSaid ? 1 : quiet),
            ]))
        }
        let form = NSMutableParagraphStyle(), all = NSRange(location: 0, length: whole.length)
        form.alignment = alignment
        form.baseWritingDirection = text.isRightToLeft ? .rightToLeft : .leftToRight
        form.lineSpacing = max(0, size * line(text) - said.lineHeight)
        whole.addAttribute(.paragraphStyle, value: form, range: all)
        if hasShade { whole.addAttribute(.shadow, value: shade, range: all) }
        return whole
    }

    /// The words of the Qur'an, in the letters and with the room between the lines they have in the reader.
    static func write(ayah: String, size: CGFloat) -> NSAttributedString {
        let whole = NSMutableAttributedString(attributedString: Script(size: size, ink: Color(ink), alignment: .center).write(ayah))
        whole.addAttribute(.shadow, value: shade, range: NSRange(location: 0, length: whole.length))
        return whole
    }

    private static let shade: NSShadow = {
        let shade = NSShadow()
        shade.shadowColor = UIColor.black.withAlphaComponent(0.45)
        shade.shadowBlurRadius = 9
        shade.shadowOffset = CGSize(width: 0, height: 1)
        return shade
    }()
}
