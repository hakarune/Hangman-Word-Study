// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune

import SwiftUI
import WordStudyKit

/// The themed frame, with whatever is being framed placed inside its window.
///
/// The window is given as fractions of the frame image, measured from the
/// artwork by the Android generator, so this is the same geometry the other two
/// platforms use. A theme with no frame simply shows its content.
struct SceneBackdrop<Content: View>: View {
    let theme: Theme
    @ViewBuilder var content: () -> Content

    /// How much of the box the frame takes, leaving room for the characters.
    private let frameFit: CGFloat = 0.86

    var body: some View {
        GeometryReader { geo in
            let size = geo.size
            ZStack {
                if let backdrop = theme.backdrop, let image = bundled(backdrop) {
                    image.resizable().scaledToFill().frame(width: size.width, height: size.height).clipped()
                }
                if let frame = theme.frame, let image = bundled(frame) {
                    image.resizable().scaledToFit().scaleEffect(frameFit)
                }
                content()
                    .frame(width: window(in: size).width, height: window(in: size).height)
                    .position(x: window(in: size).midX, y: window(in: size).midY)
                if let decor = theme.decorLeft, let image = bundled(decor) {
                    image.resizable().scaledToFit()
                        .frame(height: size.height * 0.5)
                        .position(x: decorX(size, leading: true), y: size.height * 0.75)
                }
                if let decor = theme.decorRight, let image = bundled(decor) {
                    image.resizable().scaledToFit()
                        .frame(height: size.height * 0.44)
                        .position(x: decorX(size, leading: false), y: size.height * 0.78)
                }
            }
        }
    }

    private func bundled(_ name: String) -> Image? {
        let stem = name.replacingOccurrences(of: ".webp", with: "")
        #if os(macOS)
        return nil
        #else
        guard let url = Bundle.main.url(forResource: stem, withExtension: "webp"),
              let data = try? Data(contentsOf: url),
              let ui = UIImage(data: data) else { return nil }
        return Image(uiImage: ui)
        #endif
    }

    private func decorX(_ size: CGSize, leading: Bool) -> CGFloat {
        let inset = size.width * 0.12
        return leading ? inset : size.width - inset
    }

    /// The frame's window in view coordinates, or the whole box without a frame.
    private func window(in size: CGSize) -> CGRect {
        guard theme.frame != nil, let insets = theme.frameInsets, insets.count == 4 else {
            return CGRect(origin: .zero, size: size)
        }
        // The frame is scaledToFit then scaled by frameFit; it is square in every
        // theme shipped so far, but measure rather than assume.
        let side = min(size.width, size.height) * frameFit
        let fx = (size.width - side) / 2
        let fy = (size.height - side) / 2
        let left = fx + side * insets[0]
        let top = fy + side * insets[1]
        let right = fx + side * (1 - insets[2])
        let bottom = fy + side * (1 - insets[3])
        return CGRect(x: left, y: top, width: max(1, right - left), height: max(1, bottom - top))
    }
}
