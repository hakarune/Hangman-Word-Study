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
}

/// One entry of lists.json.
public struct ListInfo: Codable, Identifiable, Hashable, Sendable {
    public let id: String
    public let file: String
    public let label: String
    public let count: Int
    public let kind: String
}
