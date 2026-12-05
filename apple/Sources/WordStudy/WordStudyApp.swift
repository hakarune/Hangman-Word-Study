// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import SwiftUI

@main
struct WordStudyApp: App {
    @StateObject private var store = Store()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
        }
    }
}

struct RootView: View {
    @EnvironmentObject private var store: Store

    var body: some View {
        TabView {
            GameView()
                .tabItem { Label("Play", systemImage: "gamecontroller") }
            FlashcardsView()
                .tabItem { Label("Cards", systemImage: "rectangle.on.rectangle") }
            SettingsView()
                .tabItem { Label("Settings", systemImage: "gearshape") }
        }
        .background(Color(hex: store.theme.bg).ignoresSafeArea())
        .tint(Color(hex: store.theme.accent))
        .task { store.load() }
    }
}
