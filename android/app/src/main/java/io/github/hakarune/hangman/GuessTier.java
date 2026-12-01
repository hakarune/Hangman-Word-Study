// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;

import androidx.annotation.NonNull;

/**
 * How many wrong guesses a round allows, and therefore how much of the robot gets
 * built before you lose.
 *
 * <p>Six guesses against twenty-six letters means losing most rounds, which is the
 * wrong default for something meant to help people learn. The higher tiers exist so a
 * round can be forgiving without making the words easier - difficulty and patience are
 * separate dials here, and either can be set independently of the other.
 *
 * <p>Each value is the number of robot parts revealed at a total loss, so the tiers are
 * exactly the prefixes of {@code RobotView}'s reveal order.
 */
public enum GuessTier {
    /** Head, body, two arms, two legs. The traditional game. */
    CLASSIC(6),
    /** Adds hands and feet. */
    HANDS_FEET(10),
    /** Adds eyes. */
    EYES(12),
    /** Adds a mouth. */
    MOUTH(13),
    /** Adds a nose. */
    NOSE(14),
    /** Adds ears. The most forgiving. */
    EARS(16);

    public final int guesses;

    GuessTier(int guesses) {
        this.guesses = guesses;
    }

    /** The tier allowing exactly this many guesses, or the closest one above it. */
    @NonNull
    public static GuessTier forGuesses(int guesses) {
        GuessTier best = CLASSIC;
        for (GuessTier t : values()) {
            if (t.guesses <= guesses) {
                best = t;
            }
        }
        return best;
    }

    /**
     * The tier a word list gets when the player has not chosen one.
     *
     * <p>Easier lists are aimed at people who are still learning to read, so they get
     * the most forgiving setting; the hard lists assume someone who wants a real game.
     * This is only a default - {@link Prefs#guessTier} lets it be overridden for any
     * list, which is the point: practising hard words forgivingly is a legitimate way
     * to study.
     */
    @NonNull
    public static GuessTier defaultFor(@NonNull String wordListId) {
        switch (wordListId) {
            case "sight":
            case "beginner":
                return EARS;
            case "elementary":
                return NOSE;
            case "middle":
                return EYES;
            case "high":
                return HANDS_FEET;
            default:
                return CLASSIC;
        }
    }

    /** Resolves the active tier: the user's choice if set, otherwise the list default. */
    @NonNull
    public static GuessTier active(@NonNull Context context, @NonNull String wordListId) {
        String chosen = Prefs.guessTier(context);
        if (chosen != null) {
            try {
                return valueOf(chosen);
            } catch (IllegalArgumentException ignored) {
                // A tier from a future version the user has rolled back from.
            }
        }
        return defaultFor(wordListId);
    }
}
