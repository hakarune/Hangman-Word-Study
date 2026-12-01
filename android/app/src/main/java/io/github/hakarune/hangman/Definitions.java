// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Short definitions, shown once a round is over.
 *
 * <p>Knowing the word was "aardvark" teaches nothing if you have never met one.
 * Showing what it meant after the fact is what separates a guessing game from
 * something you learn from, and showing it only afterwards keeps it from being a
 * giveaway during play.
 *
 * <p>Glosses come from Princeton WordNet; see CREDITS.md. Only words the app can
 * actually show are included, so the file is a few hundred kilobytes rather than
 * the sixteen megabytes WordNet ships as.
 */
public final class Definitions {

    private static final String TAG = "Definitions";

    /** Guarded by the class monitor; read freely once published. */
    private static volatile Map<String, String> cache;

    private Definitions() {
    }

    /**
     * The definition of {@code word}, or null when there isn't one.
     *
     * <p>The first call parses ~6,000 lines, so call it off the main thread.
     */
    @Nullable
    public static String of(Context context, @Nullable String word) {
        if (word == null || word.isEmpty()) {
            return null;
        }
        Map<String, String> map = cache;
        if (map == null) {
            synchronized (Definitions.class) {
                map = cache;
                if (map == null) {
                    map = load(context.getApplicationContext());
                    cache = map;
                }
            }
        }
        return map.get(word.toLowerCase());
    }

    private static Map<String, String> load(Context context) {
        Map<String, String> map = new HashMap<>(8192);
        try (InputStream in = context.getResources().openRawResource(R.raw.definitions)) {
            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(in, Charset.forName("UTF-8")));
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0 && tab < line.length() - 1) {
                    map.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
        } catch (IOException e) {
            // Ships inside the APK, so this should be unreachable. A missing
            // definition is cosmetic, so carry on with an empty map.
            Log.e(TAG, "Could not read definitions", e);
            return Collections.emptyMap();
        }
        return map;
    }
}
