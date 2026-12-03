// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Typed access to the app's settings. */
public final class Prefs {

    // Everything goes through the default shared preferences file, which is where
    // androidx.preference writes. A second store would be invisible to the
    // settings screen.

    public static final String KEY_DIFFICULTY = "pref_difficulty";
    /** Multi-select: any mix of graded lists, themes and the user's own. */
    public static final String KEY_LISTS = "pref_lists";
    public static final String KEY_SHOW_CATEGORY = "pref_show_category";
    public static final String KEY_SHOW_DEFINITION = "pref_show_definition";
    public static final String KEY_LIMIT_LENGTH = "pref_limit_length";
    public static final String KEY_MAX_LENGTH = "pref_max_length";
    public static final String KEY_EINK = "pref_eink";
    public static final String KEY_THEME = "pref_theme";
    public static final String KEY_GUESS_TIER = "pref_guess_tier";
    public static final String KEY_CARD_WORD_FIRST = "pref_card_word_first";
    public static final String KEY_MUSIC = "pref_music";
    public static final String KEY_MUSIC_VOLUME = "pref_music_volume";

    /** Sentinel meaning "whatever the chosen word list suggests". */
    public static final String TIER_AUTO = "auto";

    public static final int DEFAULT_MAX_LENGTH = 8;

    /**
     * Vendors whose Android devices have e-ink displays.
     *
     * <p>Android exposes no configuration qualifier for e-ink, so this heuristic only
     * picks the <em>default</em> for the toggle. The user can always override it, which
     * matters because this list will never be complete.
     */
    private static final String[] EINK_VENDORS = {
            "onyx", "boox", "tolino", "pocketbook", "bigme", "meebook",
            "barnesandnoble", "nook", "supernote", "dasung", "likebook",
            "remarkable", "boyue", "hanvon", "inkbook",
    };

    private Prefs() {
    }

    public static SharedPreferences get(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(
                context.getApplicationContext());
    }

    @Nullable
    public static String difficultyId(Context context) {
        return get(context).getString(KEY_DIFFICULTY, WordLists.ID_ALL);
    }

    /** True when the user has never chosen, so the default should apply. */
    private static boolean unset(Context context) {
        Set<String> raw = get(context).getStringSet(KEY_LISTS, null);
        return (raw == null || raw.isEmpty())
                && get(context).getString(KEY_DIFFICULTY, null) == null;
    }

    /**
     * Every source selected for study. A student revising two subjects can pick both
     * and get one combined pool.
     *
     * <p>Falls back to the old single-difficulty preference so an upgrade keeps
     * whatever the player had chosen, and to the full dictionary if neither is set.
     */
    @NonNull
    public static Set<String> selectedSources(Context context) {
        if (unset(context)) {
            return defaultSources();
        }
        Set<String> raw = get(context).getStringSet(KEY_LISTS, null);
        if (raw != null && !raw.isEmpty()) {
            return new LinkedHashSet<>(raw);
        }
        Set<String> single = new LinkedHashSet<>();
        single.add(difficultyId(context));
        return single;
    }

    /**
     * What a first run selects.
     *
     * <p>Not the full dictionary: it carries no categories, so the clue line is blank
     * and the speaker has nothing to read. The themed lists show what the app is for
     * on the first round - a category above the word and a definition at the end.
     */
    @NonNull
    public static Set<String> defaultSources() {
        return new LinkedHashSet<>(java.util.Arrays.asList(
                "cat_animals", "cat_food", "cat_colors", "cat_body", "cat_school",
                "cat_nature", "cat_clothing", "cat_jobs", "cat_transport",
                "cat_sports", "cat_space", "cat_house", "cat_countries"));
    }

    public static void setSelectedSources(Context context, Set<String> ids) {
        get(context).edit().putStringSet(KEY_LISTS, new LinkedHashSet<>(ids)).apply();
    }

    /** Drops a source from the selection, for when its list is deleted. */
    public static void forgetSource(Context context, String sourceId) {
        Set<String> current = get(context).getStringSet(KEY_LISTS, null);
        if (current == null || !current.contains(sourceId)) {
            return;
        }
        Set<String> next = new LinkedHashSet<>(current);
        next.remove(sourceId);
        get(context).edit().putStringSet(KEY_LISTS, next).apply();
    }

    /** Whether the background loop plays. On by default; it is a game. */
    public static boolean musicEnabled(Context context) {
        return get(context).getBoolean(KEY_MUSIC, true);
    }

    public static void setMusicEnabled(Context context, boolean on) {
        get(context).edit().putBoolean(KEY_MUSIC, on).apply();
    }

    /** Music level, 0-100. Low by default: it plays under speech, not over it. */
    public static int musicVolume(Context context) {
        return get(context).getInt(KEY_MUSIC_VOLUME, 35);
    }

    public static boolean showCategory(Context context) {
        return get(context).getBoolean(KEY_SHOW_CATEGORY, true);
    }

    public static boolean showDefinition(Context context) {
        return get(context).getBoolean(KEY_SHOW_DEFINITION, true);
    }

    /** Maximum word length, or 0 when the user has not capped it. */
    public static int maxWordLength(Context context) {
        SharedPreferences p = get(context);
        return p.getBoolean(KEY_LIMIT_LENGTH, false)
                ? p.getInt(KEY_MAX_LENGTH, DEFAULT_MAX_LENGTH)
                : 0;
    }

    /** The user's chosen {@link GuessTier} name, or null to follow the word list. */
    @Nullable
    public static String guessTier(Context context) {
        String v = get(context).getString(KEY_GUESS_TIER, TIER_AUTO);
        return TIER_AUTO.equals(v) ? null : v;
    }

    /**
     * Whether to offer speech at all.
     *
     * <p>Defaults off on e-ink: those devices usually have no speaker worth using and
     * often no engine either, so the button would be dead weight on exactly the
     * hardware with the least screen space to spare. It can still be switched on.
     */
    public static boolean ttsEnabled(Context context) {
        return get(context).getBoolean("pref_tts", !isLikelyEinkDevice());
    }

    /** True when the active theme is one of the e-ink ones. */
    public static boolean einkTheme(Context context) {
        return Themes.active(context).isEink();
    }

    /** Read automatically at each turn, rather than only when asked. */
    public static boolean ttsAuto(Context context) {
        return ttsEnabled(context) && get(context).getBoolean("pref_tts_auto", false);
    }

    /** Flash cards: word on the front, or its meaning on the front. */
    public static boolean flashcardWordFirst(Context context) {
        return get(context).getBoolean(KEY_CARD_WORD_FIRST, true);
    }

    public static void setFlashcardWordFirst(Context context, boolean wordFirst) {
        get(context).edit().putBoolean(KEY_CARD_WORD_FIRST, wordFirst).apply();
    }

    public static boolean flashcardShuffle(Context context) {
        return get(context).getBoolean("pref_card_shuffle", true);
    }

    public static boolean hintsEnabled(Context context) {
        return get(context).getBoolean("pref_hints", true);
    }

    /**
     * Whether to draw the gallows behind the robot. Defaults to the classic tier only,
     * which is the setting an adult picks; the forgiving tiers are aimed at children
     * and get the robot on its own.
     */
    public static boolean gallowsMode(Context context, GuessTier tier) {
        String v = get(context).getString("pref_gallows", "auto");
        if ("always".equals(v)) {
            return true;
        }
        if ("never".equals(v)) {
            return false;
        }
        return tier == GuessTier.CLASSIC;
    }

    /** The chosen theme id, or null when the user has never picked one. */
    @Nullable
    public static void setThemeId(Context context, String id) {
        get(context).edit().putString(KEY_THEME, id).apply();
    }

    public static String themeId(Context context) {
        return get(context).getString(KEY_THEME, null);
    }

    public static boolean einkEnabled(Context context) {
        return get(context).getBoolean(KEY_EINK, isLikelyEinkDevice());
    }

    public static boolean isLikelyEinkDevice() {
        String haystack = (Build.MANUFACTURER + ' ' + Build.BRAND + ' ' + Build.MODEL)
                .toLowerCase(Locale.US);
        for (String vendor : EINK_VENDORS) {
            if (haystack.contains(vendor)) {
                return true;
            }
        }
        return false;
    }
}
