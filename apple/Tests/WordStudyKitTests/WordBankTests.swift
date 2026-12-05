// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import XCTest
@testable import WordStudyKit

final class WordBankTests: XCTestCase {
    func testSmallListIsPaddedUpToTheMinimum() {
        let words = ["said", "what", "this", "they", "me", "for", "of"]
        XCTAssertLessThan(WordBank.alphabet(for: words).count, 21)
        XCTAssertEqual(WordBank.alphabet(for: words, minimum: 21).count, 21)
    }

    func testPaddingKeepsEveryLetterTheListUses() {
        let words = ["cat", "dog"]
        let padded = WordBank.alphabet(for: words, minimum: 21)
        for ch in WordBank.alphabet(for: words) {
            XCTAssertTrue(padded.contains(ch), "padding dropped \(ch)")
        }
    }

    func testPaddingStopsAtTheAlphabet() {
        XCTAssertEqual(WordBank.alphabet(for: ["cat"], minimum: 40).count, 26)
    }

    func testBigEnoughListIsNotPadded() {
        let words = ["quickbrownfox", "jumpsoverthelazydg"]
        XCTAssertEqual(WordBank.alphabet(for: words, minimum: 21).count,
                       WordBank.alphabet(for: words).count)
    }

    func testNonLatinListsAreLeftAlone() {
        let words = ["слово", "дом"]
        XCTAssertEqual(WordBank.alphabet(for: words, minimum: 21).count,
                       WordBank.alphabet(for: words).count)
    }

    func testMinimumRoundsUpToWholeRows() {
        XCTAssertEqual(WordBank.minimumKeys(floor: 21, columns: 7), 21)
        XCTAssertEqual(WordBank.minimumKeys(floor: 21, columns: 9), 27)
        XCTAssertEqual(WordBank.minimumKeys(floor: 21, columns: 6), 24)
    }
}

final class ListParserTests: XCTestCase {
    func testPlainListSkipsBlanksAndComments() {
        let words = ListParser.words(fromPlain: "cat\n\n# a comment\ndog\n  bird  \n")
        XCTAssertEqual(words, ["cat", "dog", "bird"])
    }

    func testDefinitionsAreTabSeparated() {
        let defs = ListParser.definitions(from: "cat\tA small furry pet\ndog\tA friendly pet\n")
        XCTAssertEqual(defs["cat"], "A small furry pet")
        XCTAssertEqual(defs.count, 2)
    }

    func testHeaderDecidesWhatACommaMeans() {
        let csv = "word,category,definition\ncat,animals,A small furry pet\n"
        let entries = ListParser.entries(fromCSV: csv)
        XCTAssertEqual(entries.count, 1)
        XCTAssertEqual(entries[0].word, "cat")
        XCTAssertEqual(entries[0].category, "animals")
        XCTAssertEqual(entries[0].definition, "A small furry pet")
    }

    func testWithoutAHeaderACommaSplitsWordFromMeaning() {
        let entries = ListParser.entries(fromCSV: "cat,A small furry pet\ndog,A friendly pet\n")
        XCTAssertEqual(entries.count, 2)
        XCTAssertEqual(entries[0].word, "cat")
        XCTAssertEqual(entries[0].definition, "A small furry pet")
    }

    func testQuotedFieldsKeepTheirCommas() {
        let csv = "word,definition\nthis,\"Denoting a person, animal or thing nearby\"\n"
        let entries = ListParser.entries(fromCSV: csv)
        XCTAssertEqual(entries[0].definition, "Denoting a person, animal or thing nearby")
    }

    func testDoubledQuotesBecomeOne() {
        let entries = ListParser.entries(fromCSV: "word,definition\nsaid,\"He said \"\"hello\"\"\"\n")
        XCTAssertEqual(entries[0].definition, "He said \"hello\"")
    }

    func testRowsWithNoWordAreDropped() {
        let entries = ListParser.entries(fromCSV: "word,definition\n,orphan meaning\ncat,A pet\n")
        XCTAssertEqual(entries.count, 1)
        XCTAssertEqual(entries[0].word, "cat")
    }
}
