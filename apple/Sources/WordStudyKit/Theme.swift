// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import Foundation

/// A theme, decoded from themes.json - which is generated from the Android
/// theme XML, so one palette serves all three platforms.
public struct Theme: Codable, Identifiable, Hashable, Sendable {
    public let id: String
    public let label: String
    public let bg: String
    public let ink: String
    public let bar: String
    public let barIcon: String
    public let keyFill: String
    public let keyFillUsed: String
    public let keyStroke: String
    public let keyText: String
    public let keyTextUsed: String
    public let accent: String
    public let frame: String?
    public let decorLeft: String?
    public let decorRight: String?
    public let backdrop: String?
    public let frameInsets: [Double]?

    public init(id: String, label: String, bg: String, ink: String, bar: String,
                barIcon: String, keyFill: String, keyFillUsed: String,
                keyStroke: String, keyText: String, keyTextUsed: String,
                accent: String, frame: String? = nil, decorLeft: String? = nil,
                decorRight: String? = nil, backdrop: String? = nil,
                frameInsets: [Double]? = nil) {
        self.id = id; self.label = label; self.bg = bg; self.ink = ink
        self.bar = bar; self.barIcon = barIcon; self.keyFill = keyFill
        self.keyFillUsed = keyFillUsed; self.keyStroke = keyStroke
        self.keyText = keyText; self.keyTextUsed = keyTextUsed
        self.accent = accent; self.frame = frame; self.decorLeft = decorLeft
        self.decorRight = decorRight; self.backdrop = backdrop
        self.frameInsets = frameInsets
    }

    /// Used only when the bundle has no themes.json to read - the app should
    /// still run rather than come up with no colours at all.
    public static let fallback = Theme(
        id: "light", label: "Light", bg: "#FFFBF5", ink: "#1A1A1A",
        bar: "#90CAF9", barIcon: "#1A1A1A", keyFill: "#FFFFFF",
        keyFillUsed: "#E4E0D8", keyStroke: "#4A5B6A", keyText: "#1A1A1A",
        keyTextUsed: "#9A958B", accent: "#4A5B6A")
}

/// One entry of lists.json.
public struct ListInfo: Codable, Identifiable, Hashable, Sendable {
    public let id: String
    public let file: String
    public let label: String
    public let count: Int
    public let kind: String
}
