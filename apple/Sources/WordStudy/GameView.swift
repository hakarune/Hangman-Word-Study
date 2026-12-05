// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import SwiftUI
import WordStudyKit

struct GameView: View {
    @EnvironmentObject private var store: Store

    private var theme: Theme { store.theme }
    private var ink: Color { Color(hex: theme.ink) }

    var body: some View {
        ZStack {
            Color(hex: theme.bg).ignoresSafeArea()
            VStack(spacing: 8) {
                SceneBackdrop(theme: theme) {
                    FigureView(errors: store.game?.errors ?? 0,
                               maxErrors: store.game?.maxErrors ?? 1,
                               lost: store.game?.lost ?? false,
                               ink: ink)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .overlay(alignment: .topLeading) { hintButton }
                .overlay(alignment: .topTrailing) { themeButton }

                if !store.clue.isEmpty {
                    Text(store.clue.uppercased())
                        .font(.caption).tracking(1.2)
                        .foregroundStyle(ink.opacity(0.85))
                        .multilineTextAlignment(.center)
                }
                Text(store.game?.display ?? "")
                    .font(.system(size: wordSize, weight: .bold, design: .rounded))
                    .tracking(3)
                    .foregroundStyle(ink)
                    .multilineTextAlignment(.center)
                    .minimumScaleFactor(0.5)

                if let game = store.game {
                    if game.isOver {
                        VStack(spacing: 6) {
                            Text(game.won ? "Correct" : game.word.uppercased())
                                .font(.headline).foregroundStyle(ink)
                            if let meaning = store.endingDefinition {
                                Text(meaning).font(.callout)
                                    .foregroundStyle(ink.opacity(0.9))
                                    .multilineTextAlignment(.center)
                            }
                            Button("New word") { store.newRound() }
                                .buttonStyle(KeyStyle(theme: theme, used: false))
                        }
                    } else {
                        Text("\(game.guessesLeft) guesses left")
                            .font(.subheadline).foregroundStyle(ink)
                        Text(game.wrong.map(String.init).joined(separator: " ").uppercased())
                            .font(.footnote).tracking(2)
                            .foregroundStyle(ink.opacity(0.7))
                    }
                }
                keyboard
            }
            .padding(padding)
        }
    }

    private var keyboard: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6),
                                 count: store.columns), spacing: 6) {
            ForEach(store.alphabet, id: \.self) { letter in
                Button(String(letter).uppercased()) { store.guess(letter) }
                    .buttonStyle(KeyStyle(theme: theme,
                                          used: store.game?.alreadyGuessed(letter) ?? false))
                    .accessibilityLabel("Guess \(String(letter))")
            }
        }
    }

    private var hintButton: some View {
        Group {
            if let game = store.game, !game.isOver {
                Button("Hint") { store.useHint() }
                    .buttonStyle(KeyStyle(theme: theme,
                                          used: store.hintsLeft == 0 || !game.hasHiddenLetter))
            }
        }
    }

    private var themeButton: some View {
        Button {
            store.cycleTheme()
        } label: {
            Image(systemName: "paintpalette")
        }
        .buttonStyle(KeyStyle(theme: theme, used: false))
        .accessibilityLabel("Next theme")
    }

    private var wordSize: CGFloat {
        #if os(tvOS)
        return 60
        #else
        return 34
        #endif
    }

    private var padding: CGFloat {
        #if os(tvOS)
        return 48
        #else
        return 10
        #endif
    }
}

/// The key look, shared by the grid and the buttons over the drawing.
struct KeyStyle: ButtonStyle {
    let theme: Theme
    let used: Bool

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(.body, design: .rounded).weight(.bold))
            .foregroundStyle(Color(hex: used ? theme.keyTextUsed : theme.keyText))
            .padding(.vertical, 10)
            .padding(.horizontal, 12)
            .frame(maxWidth: .infinity, minHeight: 44)
            .background(
                RoundedRectangle(cornerRadius: 8)
                    .fill(Color(hex: used ? theme.keyFillUsed : theme.keyFill))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 8)
                    .stroke(Color(hex: theme.keyStroke), lineWidth: 2)
            )
            .opacity(configuration.isPressed ? 0.7 : 1)
    }
}
