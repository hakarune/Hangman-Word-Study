// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Keeps content clear of the status bar, the navigation bar and the camera cutout.
 *
 * <p>From Android 15 the system draws apps edge to edge and no longer insets them,
 * so an app that ignores window insets has its top row of controls sitting under the
 * status bar and, on a phone with a centred punch-hole, under the camera. Handling it
 * is not optional at {@code targetSdk 35} and above.
 *
 * <p>Cutout insets are included rather than only system bars: a centred camera
 * intrudes into the content area even where the status bar does not, and a hole
 * punched through a button is worse than a margin.
 */
final class SystemInsets {

    private SystemInsets() {
    }

    /**
     * Pads {@code view} by whatever the system is covering, preserving the padding
     * already set in the layout.
     */
    static void pad(final View view) {
        final int left = view.getPaddingLeft();
        final int top = view.getPaddingTop();
        final int right = view.getPaddingRight();
        final int bottom = view.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(left + bars.left, top + bars.top,
                    right + bars.right, bottom + bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);
    }
}
