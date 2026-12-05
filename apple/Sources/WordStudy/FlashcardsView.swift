// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import SwiftUI
import WordStudyKit

struct FlashcardsView: View {
    @EnvironmentObject private var store: Store

    private var theme: Theme { store.theme }
    private var ink: Color { Color(hex: theme.ink) }

    var body: some View {
        ZStack {
            Color(hex: theme.bg).ignoresSafeArea()
            VStack(spacing: 10) {
                SceneBackdrop(theme: theme) {
                    if let card = store.cards.indices.contains(store.cardIndex)
                        ? store.cards[store.cardIndex] : nil {
                        VStack(spacing: 8) {
                            Text("\(store.cardIndex + 1) of \(store.cards.count)")
                                .font(.caption).foregroundStyle(ink.opacity(0.8))
                            Text(store.wordFirst ? card.word : store.back(of: card))
                                .font(.system(size: 30, weight: .bold, design: .rounded))
                                .foregroundStyle(ink)
                                .multilineTextAlignment(.center)
                                .minimumScaleFactor(0.4)
                            Text(store.cardFlipped
                                 ? (store.wordFirst ? store.back(of: card) : card.word)
                                 : "Tap Show")
                                .font(.callout)
                                .foregroundStyle(ink.opacity(0.9))
                                .multilineTextAlignment(.center)
                                .minimumScaleFactor(0.5)
                        }
                        .padding(6)
                    } else {
                        Text("No cards in this list.").foregroundStyle(ink)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                HStack(spacing: 6) {
                    Button("Previous") { store.moveCard(-1) }
                        .buttonStyle(KeyStyle(theme: theme, used: false))
                    Button("Next") { store.moveCard(1) }
                        .buttonStyle(KeyStyle(theme: theme, used: false))
                }
                HStack(spacing: 6) {
                    Button(store.cardFlipped ? "Hide" : "Show") {
                        store.cardFlipped.toggle()
                    }
                    .buttonStyle(KeyStyle(theme: theme, used: false))
                    Button(store.wordFirst ? "Word first" : "Meaning first") {
                        store.wordFirst.toggle()
                        store.cardFlipped = false
                    }
                    .buttonStyle(KeyStyle(theme: theme, used: false))
                }
            }
            .padding(10)
        }
        .onAppear { if store.cards.isEmpty { store.loadCards() } }
    }
}
