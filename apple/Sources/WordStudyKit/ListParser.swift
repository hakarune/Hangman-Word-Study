// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import Foundation

/// Reads the shared `.dat` files and imported CSV.
public enum ListParser {

    /// One word per line, blank lines and `#` comments skipped.
    public static func words(fromPlain text: String) -> [String] {
        text.split(separator: "\n", omittingEmptySubsequences: true)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty && !$0.hasPrefix("#") }
    }

    /// `word<TAB>definition` per line - the format of definitions.dat.
    public static func definitions(from text: String) -> [String: String] {
        var out: [String: String] = [:]
        for line in text.split(separator: "\n") {
            guard let tab = line.firstIndex(of: "\t") else { continue }
            let word = String(line[line.startIndex..<tab])
            let meaning = String(line[line.index(after: tab)...])
            if !word.isEmpty && !meaning.isEmpty { out[word] = meaning }
        }
        return out
    }

    /// Splits one CSV row, honouring quotes and doubled quotes inside them.
    static func split(row: String) -> [String] {
        var out: [String] = []
        var current = ""
        var quoted = false
        var i = row.startIndex
        while i < row.endIndex {
            let c = row[i]
            if c == "\"" {
                let next = row.index(after: i)
                if quoted, next < row.endIndex, row[next] == "\"" {
                    current.append("\"")
                    i = next
                } else {
                    quoted.toggle()
                }
            } else if c == "," && !quoted {
                out.append(current)
                current = ""
            } else {
                current.append(c)
            }
            i = row.index(after: i)
        }
        out.append(current)
        return out.map { $0.trimmingCharacters(in: .whitespaces) }
    }

    /// Imported lists.
    ///
    /// A header row is what settles what a comma means. Without one, a line with
    /// a comma is taken as a word and its meaning, which is the common case -
    /// the same rule the Android and web importers follow.
    public static func entries(fromCSV text: String) -> [WordEntry] {
        let lines = text.split(whereSeparator: \.isNewline)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty && !$0.hasPrefix("#") }
        guard let first = lines.first else { return [] }

        let head = split(row: first).map { $0.lowercased() }
        let known: Set<String> = ["word", "definition", "category", "meaning", "hint"]
        let hasHeader = head.contains { known.contains($0) }
        let columns = hasHeader ? head : ["word", "definition"]
        let rows = hasHeader ? Array(lines.dropFirst()) : lines

        var out: [WordEntry] = []
        for row in rows {
            let cells = split(row: row)
            var word = "", definition = "", category = ""
            for (i, column) in columns.enumerated() {
                let value = i < cells.count ? cells[i] : ""
                switch column {
                case "word": word = value
                case "category": category = value
                case "definition", "meaning", "hint": definition = value
                default: break
                }
            }
            if !word.isEmpty {
                out.append(WordEntry(word: word, definition: definition, category: category))
            }
        }
        return out
    }
}
