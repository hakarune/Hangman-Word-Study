// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import SwiftUI
import WordStudyKit

struct SettingsView: View {
    @EnvironmentObject private var store: Store

    var body: some View {
        NavigationStack {
            Form {
                Section("Word lists") {
                    ForEach(store.library.lists) { info in
                        Button {
                            toggle(info.id)
                        } label: {
                            HStack {
                                Text("\(info.label)  (\(info.count))")
                                Spacer()
                                if store.selected.contains(info.id) {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                }

                Section("Game") {
                    Picker("Guesses", selection: $store.guesses) {
                        ForEach([6, 10, 12, 14, 16], id: \.self) { Text("\($0)") }
                    }
                    Toggle("Show a clue while playing", isOn: $store.showClue)
                }

                Section("Flash cards") {
                    Toggle("Word first", isOn: $store.wordFirst)
                    Toggle("Shuffle", isOn: $store.shuffleCards)
                }

                Section("Theme") {
                    Picker("Theme", selection: $store.themeID) {
                        ForEach(store.library.themes) { Text($0.label).tag($0.id) }
                    }
                }

                Section("About") {
                    Text("Word Study. Free software under the GPL-3.0-or-later.")
                        .font(.footnote)
                    Text("\(store.library.lists.count) built-in lists.")
                        .font(.footnote)
                }
            }
            .navigationTitle("Settings")
        }
    }

    private func toggle(_ id: String) {
        var ids = store.selected
        if let i = ids.firstIndex(of: id) {
            guard ids.count > 1 else { return }   // never leave nothing selected
            ids.remove(at: i)
        } else {
            ids.append(id)
        }
        store.selected = ids
        store.load()
        store.cards = []
    }
}
