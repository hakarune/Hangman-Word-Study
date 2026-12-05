// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import Foundation
import SwiftUI
import WordStudyKit

/// Everything the screens share: what is loaded, what is chosen, what is in play.
@MainActor
final class Store: ObservableObject {
    let library = Library()

    @AppStorage("themeID") var themeID: String = "light"
    @AppStorage("guesses") var guesses: Int = 16
    @AppStorage("showClue") var showClue: Bool = true
    @AppStorage("wordFirst") var wordFirst: Bool = true
    @AppStorage("shuffleCards") var shuffleCards: Bool = true
    @AppStorage("selectedLists") private var selectedRaw: String = "sight"

    @Published var game: Game?
    @Published var entry: WordEntry?
    @Published var alphabet: [Character] = []
    @Published var hintsLeft = 1
    @Published var endingDefinition: String?

    @Published var cards: [WordEntry] = []
    @Published var cardIndex = 0
    @Published var cardFlipped = false

    /// Stored as one string because @AppStorage carries no array of String.
    var selected: [String] {
        get { selectedRaw.split(separator: "|").map(String.init).filter { !$0.isEmpty } }
        set { selectedRaw = newValue.joined(separator: "|") }
    }

    var theme: Theme {
        library.themes.first { $0.id == themeID } ?? library.themes.first
            ?? Theme(id: "light", label: "Light", bg: "#FFFBF5", ink: "#1A1A1A",
                     bar: "#90CAF9", barIcon: "#1A1A1A", keyFill: "#FFFFFF",
                     keyFillUsed: "#E4E0D8", keyStroke: "#4A5B6A", keyText: "#1A1A1A",
                     keyTextUsed: "#9A958B", accent: "#4A5B6A", frame: nil,
                     decorLeft: nil, decorRight: nil, backdrop: nil, frameInsets: nil)
    }

    func cycleTheme() {
        guard !library.themes.isEmpty else { return }
        let i = library.themes.firstIndex { $0.id == themeID } ?? -1
        themeID = library.themes[(i + 1) % library.themes.count].id
    }

    private var bank: [WordEntry] = []

    /// The number of key columns the grid uses, which decides how far the key
    /// set is padded so the last row is never left part-filled.
    var columns: Int {
        #if os(tvOS)
        return 9
        #else
        return 7
        #endif
    }

    func load() {
        var ids = selected
        if ids.isEmpty { ids = ["sight"]; selected = ids }
        bank = library.entries(in: ids, custom: [:]).filter {
            !$0.word.trimmingCharacters(in: .whitespaces).isEmpty
        }
        let minimum = WordBank.minimumKeys(floor: 21, columns: columns)
        alphabet = WordBank.alphabet(for: bank.map(\.word), minimum: minimum)
        newRound()
    }

    func newRound() {
        guard let pick = bank.randomElement() else { return }
        entry = pick
        game = Game(word: pick.word, maxErrors: guesses)
        hintsLeft = 1
        endingDefinition = nil
    }

    var clue: String {
        guard showClue, let entry, let game, !game.isOver else { return "" }
        if !entry.category.isEmpty { return entry.category }
        if !entry.definition.isEmpty { return entry.definition }
        return library.definition(of: entry.word) ?? ""
    }

    func guess(_ letter: Character) {
        guard var g = game, !g.isOver else { return }
        g.guess(letter)
        game = g
        if g.isOver { endingDefinition = meaning(of: g.word) }
    }

    func useHint() {
        guard hintsLeft > 0, var g = game, !g.isOver, g.hasHiddenLetter else { return }
        g.revealLetter()
        hintsLeft -= 1
        game = g
        if g.isOver { endingDefinition = meaning(of: g.word) }
    }

    func meaning(of word: String) -> String? {
        if let entry, entry.word == word, !entry.definition.isEmpty { return entry.definition }
        return library.definition(of: word)
    }

    // MARK: flash cards

    func loadCards() {
        var ids = selected
        if ids.isEmpty { ids = ["sight"] }
        cards = library.entries(in: ids, custom: [:])
        if shuffleCards { cards.shuffle() }
        cardIndex = 0
        cardFlipped = false
    }

    func moveCard(_ delta: Int) {
        guard !cards.isEmpty else { return }
        cardIndex = (cardIndex + delta + cards.count) % cards.count
        cardFlipped = false
    }

    func back(of card: WordEntry) -> String {
        if !card.definition.isEmpty { return card.definition }
        if !card.category.isEmpty { return card.category }
        return library.definition(of: card.word) ?? "No meaning recorded"
    }
}

extension Color {
    /// Decodes the "#RRGGBB" strings the generated palette uses.
    init(hex: String) {
        let cleaned = hex.hasPrefix("#") ? String(hex.dropFirst()) : hex
        var value: UInt64 = 0
        Scanner(string: cleaned).scanHexInt64(&value)
        let r = Double((value >> 16) & 0xFF) / 255
        let g = Double((value >> 8) & 0xFF) / 255
        let b = Double(value & 0xFF) / 255
        self.init(.sRGB, red: r, green: g, blue: b, opacity: 1)
    }
}
