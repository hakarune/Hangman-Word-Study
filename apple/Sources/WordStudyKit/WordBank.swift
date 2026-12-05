// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import Foundation

/// One word, with whatever is known about it.
public struct WordEntry: Hashable, Sendable {
    public let word: String
    public let definition: String
    public let category: String

    public init(word: String, definition: String = "", category: String = "") {
        self.word = word
        self.definition = definition
        self.category = category
    }
}

public enum WordBank {
    /// Letters in rough order of use, for padding out a small key set.
    static let filler = Array("etaoinshrdlcumwfgypbvkjxqz")

    /// The keys for a round: every letter the list uses, padded to `minimum`.
    ///
    /// A small custom list has few distinct letters, and with the guess count
    /// set high that left more guesses than letters to spend them on - the round
    /// could not be lost. Only Latin script is padded; a-z beside Cyrillic would
    /// be nonsense.
    public static func alphabet(for words: [String], minimum: Int = 0) -> [Character] {
        var letters = Set<Character>()
        for word in words {
            for ch in word.lowercased() where ch.isLetter {
                letters.insert(ch)
            }
        }
        if letters.isEmpty {
            letters = Set("abcdefghijklmnopqrstuvwxyz")
        }
        let latin = letters.allSatisfy { $0.isASCII && $0.isLetter }
        if latin {
            for ch in filler where letters.count < minimum {
                letters.insert(ch)
            }
        }
        return letters.sorted()
    }

    /// Rounds a floor up to whole rows, so the last one is not left part-filled.
    public static func minimumKeys(floor: Int, columns: Int) -> Int {
        let cols = max(1, columns)
        return ((floor + cols - 1) / cols) * cols
    }
}
