// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import XCTest
@testable import WordStudyKit

final class GameTests: XCTestCase {
    func testCorrectGuessCostsNothingAndWrongCostsALife() {
        var g = Game(word: "cat", maxErrors: 6)
        XCTAssertTrue(g.guess("c"))
        XCTAssertEqual(g.errors, 0)
        XCTAssertFalse(g.guess("z"))
        XCTAssertEqual(g.errors, 1)
        XCTAssertEqual(g.guessesLeft, 5)
    }

    func testRepeatingAGuessIsFree() {
        var g = Game(word: "cat", maxErrors: 6)
        g.guess("z"); g.guess("z"); g.guess("z")
        XCTAssertEqual(g.errors, 1)
    }

    func testRoundIsWonWhenEveryLetterIsFound() {
        var g = Game(word: "cat", maxErrors: 6)
        for c in "cat" { g.guess(c) }
        XCTAssertTrue(g.won)
        XCTAssertTrue(g.isOver)
    }

    func testRoundIsLostAtTheErrorLimit() {
        var g = Game(word: "cat", maxErrors: 2)
        g.guess("x"); g.guess("y")
        XCTAssertTrue(g.lost)
        XCTAssertEqual(g.guessesLeft, 0)
    }

    func testHintRevealsALetterAndCostsNothing() {
        var g = Game(word: "cat", maxErrors: 6)
        XCTAssertEqual(g.revealLetter(), "c")
        XCTAssertEqual(g.errors, 0)
        XCTAssertEqual(g.display, "c _ _")
    }

    func testPunctuationShowsThroughAndIsNeverGuessable() {
        var g = Game(word: "bird's", maxErrors: 6)
        XCTAssertEqual(g.display, "_ _ _ _ ' _")
        for c in "birds" { g.guess(c) }
        XCTAssertTrue(g.won)
    }

    func testNonLatinLettersAreGuessable() {
        var g = Game(word: "дом", maxErrors: 6)
        for c in "дом" { g.guess(c) }
        XCTAssertTrue(g.won)
    }
}
