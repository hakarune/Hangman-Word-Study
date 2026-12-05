// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import Foundation

/// The rules, with no interface in sight.
///
/// Deliberately a port of the web and Android versions rather than a binding to
/// either: the rules are a hundred lines, and a shared runtime would cost more
/// to carry across three platforms than it saves.
public struct Game {
    public let word: String
    public let maxErrors: Int
    public private(set) var guessed: Set<Character> = []
    public private(set) var wrong: [Character] = []

    public init(word: String, maxErrors: Int) {
        self.word = word.lowercased()
        self.maxErrors = max(1, maxErrors)
    }

    /// Letters that can actually be guessed at - which includes kana and Cyrillic.
    public var targetLetters: Set<Character> {
        Set(word.filter { $0.isLetter })
    }

    public var errors: Int { wrong.count }
    public var guessesLeft: Int { max(0, maxErrors - errors) }
    public var won: Bool { targetLetters.isSubset(of: guessed) }
    public var lost: Bool { errors >= maxErrors }
    public var isOver: Bool { won || lost }
    public var hasHiddenLetter: Bool { !targetLetters.isSubset(of: guessed) }

    public func alreadyGuessed(_ letter: Character) -> Bool { guessed.contains(letter) }

    /// Plays a letter. Repeats and anything after the end are ignored and cost nothing.
    @discardableResult
    public mutating func guess(_ letter: Character) -> Bool {
        let lower = Character(letter.lowercased())
        guard !isOver, !guessed.contains(lower) else { return false }
        guessed.insert(lower)
        let hit = targetLetters.contains(lower)
        if !hit { wrong.append(lower) }
        return hit
    }

    /// Reveals a hidden letter without costing a guess.
    @discardableResult
    public mutating func revealLetter() -> Character? {
        for ch in word where ch.isLetter && !guessed.contains(ch) {
            guessed.insert(ch)
            return ch
        }
        return nil
    }

    /// The word as shown: hidden letters as underscores, punctuation left visible.
    public var display: String {
        word.map { ch -> String in
            !ch.isLetter ? String(ch) : (guessed.contains(ch) ? String(ch) : "_")
        }.joined(separator: " ")
    }
}
