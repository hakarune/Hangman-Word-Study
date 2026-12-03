// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.annotation.StyleRes;

/**
 * The themes the picker offers.
 *
 * <p>A theme is a palette, a typeface and a set of robot colours, all declared in
 * XML. Adding one is a style block and an entry here - no new artwork, because the
 * robot is tinted per part from the theme's own attributes.
 */
public enum Themes {

    SYSTEM("system", R.style.Theme_Hangman_System, R.string.theme_system),
    LIGHT("light", R.style.Theme_Hangman_MaterialLight, R.string.theme_light),
    DARK("dark", R.style.Theme_Hangman_MaterialDark, R.string.theme_dark),
    EINK("eink", R.style.Theme_HangmanEink, R.string.theme_eink),
    EINK_COLOUR("eink_colour", R.style.Theme_Hangman_EinkColour, R.string.theme_eink_colour),
    ZOO("zoo", R.style.Theme_Hangman_Zoo, R.string.theme_zoo),
    PANDA("panda", R.style.Theme_Hangman_Panda, R.string.theme_panda),
    SPACE("space", R.style.Theme_Hangman_Space, R.string.theme_space),
    KPOP("kpop", R.style.Theme_Hangman_KPop, R.string.theme_kpop),
    BLUE_DOG("blue_dog", R.style.Theme_Hangman_BlueDog, R.string.theme_blue_dog);

    @NonNull public final String id;
    @StyleRes public final int style;
    @StringRes public final int label;

    Themes(@NonNull String id, @StyleRes int style, @StringRes int label) {
        this.id = id;
        this.style = style;
        this.label = label;
    }

    /** True for the two e-ink themes, which also switch animations off. */
    public boolean isEink() {
        return this == EINK || this == EINK_COLOUR;
    }

    @NonNull
    public static Themes byId(String id) {
        if (id != null) {
            for (Themes t : values()) {
                if (t.id.equals(id)) {
                    return t;
                }
            }
        }
        return SYSTEM;
    }

    /**
     * The theme to apply, honouring the older e-ink switch.
     *
     * <p>Anyone who turned e-ink mode on before the picker existed should still get
     * it, rather than being silently moved back to the default on upgrade.
     */
    @NonNull
    public static Themes active(@NonNull Context context) {
        String chosen = Prefs.themeId(context);
        if (chosen == null) {
            return Prefs.einkEnabled(context) ? EINK : SYSTEM;
        }
        return byId(chosen);
    }

    @StyleRes
    public static int activeStyle(@NonNull Context context) {
        return active(context).style;
    }

    /**
     * Moves to the next theme and returns it, wrapping at the end.
     *
     * <p>For the button on the game and flash card screens. Cycling beats opening
     * settings when the point is to see what each one looks like, and on a TV it
     * is the difference between one press and a trip through a menu.
     */
    @NonNull
    public static Themes cycle(@NonNull Context context) {
        Themes[] all = values();
        Themes next = all[(active(context).ordinal() + 1) % all.length];
        Prefs.setThemeId(context, next.id);
        return next;
    }
}
