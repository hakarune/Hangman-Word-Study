// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import SwiftUI

/// The gallows and figure, revealed in stages.
///
/// Drawn rather than ported from the Android robot: those parts are
/// VectorDrawable XML and the artwork is being redrawn anyway. Strokes take the
/// theme's ink colour, so every theme gets it without new assets.
struct FigureView: View {
    let errors: Int
    let maxErrors: Int
    let lost: Bool
    let ink: Color

    /// Drawn in a 120x160 space and scaled, so the proportions hold anywhere.
    private static let strokes: [[CGPoint]] = [
        [CGPoint(x: 10, y: 150), CGPoint(x: 70, y: 150)],
        [CGPoint(x: 30, y: 150), CGPoint(x: 30, y: 14)],
        [CGPoint(x: 30, y: 14), CGPoint(x: 82, y: 14)],
        [CGPoint(x: 82, y: 14), CGPoint(x: 82, y: 32)],
        [],                                                   // the head, a circle
        [CGPoint(x: 82, y: 60), CGPoint(x: 82, y: 104)],
        [CGPoint(x: 82, y: 72), CGPoint(x: 64, y: 90)],
        [CGPoint(x: 82, y: 72), CGPoint(x: 100, y: 90)],
        [CGPoint(x: 82, y: 104), CGPoint(x: 66, y: 132)],
        [CGPoint(x: 82, y: 104), CGPoint(x: 98, y: 132)],
        [CGPoint(x: 64, y: 90), CGPoint(x: 58, y: 96)],
        [CGPoint(x: 100, y: 90), CGPoint(x: 106, y: 96)],
        [CGPoint(x: 66, y: 132), CGPoint(x: 58, y: 136)],
        [CGPoint(x: 98, y: 132), CGPoint(x: 106, y: 136)],
    ]

    private var shown: Int {
        guard maxErrors > 0 else { return 0 }
        let fraction = Double(errors) / Double(maxErrors)
        return min(Self.strokes.count, Int((fraction * Double(Self.strokes.count)).rounded()))
    }

    var body: some View {
        GeometryReader { geo in
            let scale = min(geo.size.width / 120, geo.size.height / 160)
            let dx = (geo.size.width - 120 * scale) / 2
            let dy = (geo.size.height - 160 * scale) / 2
            let place = { (p: CGPoint) in
                CGPoint(x: dx + p.x * scale, y: dy + p.y * scale)
            }
            ZStack {
                Path { path in
                    for (i, stroke) in Self.strokes.enumerated() where i < shown {
                        guard stroke.count == 2 else { continue }
                        path.move(to: place(stroke[0]))
                        path.addLine(to: place(stroke[1]))
                    }
                }
                .stroke(ink, style: StrokeStyle(lineWidth: max(2, 3 * scale),
                                                lineCap: .round, lineJoin: .round))
                if shown > 4 {
                    Circle()
                        .stroke(ink, lineWidth: max(2, 3 * scale))
                        .frame(width: 28 * scale, height: 28 * scale)
                        .position(place(CGPoint(x: 82, y: 46)))
                }
                if lost {
                    Text("×  ×")
                        .font(.system(size: 13 * scale, weight: .bold))
                        .foregroundStyle(ink)
                        .position(place(CGPoint(x: 82, y: 43)))
                }
            }
        }
        .accessibilityLabel("Hangman figure, \(errors) of \(maxErrors) wrong guesses")
    }
}
