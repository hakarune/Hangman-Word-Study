// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import Foundation

/// Everything the app reads off disk, in one place.
///
/// The bundle is injected rather than assumed so tests can supply their own, and
/// so the framework does not care whether it is inside the iOS app or the tvOS one.
public final class Library {
    private let bundle: Bundle
    private var definitionCache: [String: String]?

    public private(set) var lists: [ListInfo] = []
    public private(set) var themes: [Theme] = []

    public init(bundle: Bundle = .main) {
        self.bundle = bundle
        lists = decode("lists.json") ?? []
        themes = decode("themes.json") ?? []
    }

    private func decode<T: Decodable>(_ name: String) -> T? {
        guard let url = url(for: name), let data = try? Data(contentsOf: url) else {
            return nil
        }
        return try? JSONDecoder().decode(T.self, from: data)
    }

    private func url(for name: String) -> URL? {
        let parts = name.split(separator: ".")
        guard parts.count == 2 else { return bundle.url(forResource: name, withExtension: nil) }
        return bundle.url(forResource: String(parts[0]), withExtension: String(parts[1]))
    }

    public func info(for id: String) -> ListInfo? {
        lists.first { $0.id == id }
    }

    public func words(in id: String) -> [String] {
        guard let info = info(for: id), let url = url(for: info.file),
              let text = try? String(contentsOf: url, encoding: .utf8) else {
            return []
        }
        return ListParser.words(fromPlain: text)
    }

    /// Loaded once and kept: 36,000 lines parse in well under a second, and a
    /// round asks for a definition every time it ends.
    public func definition(of word: String) -> String? {
        if definitionCache == nil {
            if let url = url(for: "definitions.dat"),
               let text = try? String(contentsOf: url, encoding: .utf8) {
                definitionCache = ListParser.definitions(from: text)
            } else {
                definitionCache = [:]
            }
        }
        return definitionCache?[word.lowercased()]
    }

    public func entries(in ids: [String], custom: [String: [WordEntry]]) -> [WordEntry] {
        var out: [WordEntry] = []
        for id in ids {
            if let own = custom[id] {
                out.append(contentsOf: own)
            } else {
                out.append(contentsOf: words(in: id).map { WordEntry(word: $0) })
            }
        }
        return out
    }
}
