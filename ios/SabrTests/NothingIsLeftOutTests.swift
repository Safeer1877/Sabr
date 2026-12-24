import SwiftUI
import XCTest
@testable import Sabr

/// What Allah and His Messenger said is never left out for want of room.
@MainActor
final class NothingIsLeftOutTests: XCTestCase {
    func testAVerseAndItsMeaningKeepTheirHeight() throws {
        let quran = try XCTUnwrap(Books.quran)
        try keepsItsHeight(AyahRow(quran: quran, ayah: 262, meaning: String(repeating: "Neither drowsiness overtakes Him nor sleep. ", count: 6)) {})
    }

    func testAHadithKeepsItsHeight() throws {
        try keepsItsHeight(HadithWords(String(repeating: "How astonishing the believer's affair is! ", count: 6), style: .bodyLarge))
    }

    private func keepsItsHeight(_ view: some View) throws {
        let host = UIHostingController(rootView: view)
        let free = host.sizeThatFits(in: CGSize(width: 320, height: 10_000)).height
        XCTAssertGreaterThan(free, 100)
        XCTAssertEqual(host.sizeThatFits(in: CGSize(width: 320, height: 40)).height, free, accuracy: 1)
    }
}
