// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The catalogue of word lists, and the loading and importing of them.
 *
 * <p>Imported lists are <em>copied</em> into app-private storage rather than being
 * read back through a content URI each time. That avoids every persisted-permission
 * edge case, and means the game keeps working if the user later moves or deletes the
 * file they picked.
 */
public final class WordLists {

    private static final String TAG = "WordLists";
    private static final String CUSTOM_FILE = "wordlist.dat";
    private static final String PREF_NAME = "wordlist_name";

    /** Refuse absurd inputs rather than trying to load them into memory. */
    private static final long MAX_IMPORT_BYTES = 8L * 1024 * 1024;
    private static final int MIN_WORDS = 1;

    /** Loading "college" or "all" parses tens of thousands of lines, so hold a few. */
    private static final int CACHE_SIZE = 3;

    public static final String ID_ALL = "all";

    /**
     * The graded lists, easiest first. Order matters: it is the order shown in
     * settings, and the pool that {@link WordListSource#ID_RANDOM} draws from.
     */
    private static final WordListSource[] GRADED = {
            WordListSource.bundled("sight", R.string.list_sight, R.raw.wordlist_sight),
            WordListSource.bundled("beginner", R.string.list_beginner, R.raw.wordlist_beginner),
            WordListSource.bundled("elementary", R.string.list_elementary, R.raw.wordlist_elementary),
            WordListSource.bundled("middle", R.string.list_middle, R.raw.wordlist_middle),
            WordListSource.bundled("high", R.string.list_high, R.raw.wordlist_high),
            WordListSource.bundled("college", R.string.list_college, R.raw.wordlist_college),
    };

    /**
     * Themed lists. A category shown above the word is the only hint a traditional
     * hangman round gives, and without it twenty-six letters against six guesses is
     * mostly unwinnable - which is the wrong shape for something meant to teach.
     */
    private static final WordListSource[] CATEGORIES = {
            WordListSource.bundled("cat_animals", R.string.cat_animals, R.raw.category_animals),
            WordListSource.bundled("cat_body", R.string.cat_body, R.raw.category_body),
            WordListSource.bundled("cat_clothing", R.string.cat_clothing, R.raw.category_clothing),
            WordListSource.bundled("cat_colors", R.string.cat_colors, R.raw.category_colors),
            WordListSource.bundled("cat_food", R.string.cat_food, R.raw.category_food),
            WordListSource.bundled("cat_house", R.string.cat_house, R.raw.category_house),
            WordListSource.bundled("cat_jobs", R.string.cat_jobs, R.raw.category_jobs),
            WordListSource.bundled("cat_nature", R.string.cat_nature, R.raw.category_nature),
            WordListSource.bundled("cat_school", R.string.cat_school, R.raw.category_school),
            WordListSource.bundled("cat_space", R.string.cat_space, R.raw.category_space),
            WordListSource.bundled("cat_sports", R.string.cat_sports, R.raw.category_sports),
            WordListSource.bundled("cat_transport", R.string.cat_transport, R.raw.category_transport),
    };

    private static final WordListSource ALL =
            WordListSource.bundled(ID_ALL, R.string.list_all, R.raw.wordlist);

    private static final Random RANDOM = new Random();

    /** Access is confined to synchronized blocks on {@link WordLists}.class. */
    private static final Map<String, List<String>> CACHE =
            new LinkedHashMap<String, List<String>>(CACHE_SIZE + 1, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<String>> eldest) {
                    return size() > CACHE_SIZE;
                }
            };

    private WordLists() {
    }

    // ---- catalogue ------------------------------------------------------------

    /** Every selectable source, in display order. */
    @NonNull
    public static List<WordListSource> all(Context context) {
        List<WordListSource> out = new ArrayList<>(Arrays.asList(GRADED));
        out.add(ALL);
        out.addAll(Arrays.asList(CATEGORIES));
        for (UserLists.Info info : UserLists.all(context)) {
            out.add(WordListSource.userFile(info.sourceId(), info.name,
                    new File(context.getApplicationContext().getFilesDir(),
                            "lists/" + info.id + ".tsv")));
        }
        return out;
    }

    /**
     * Loads several sources into one pool, so a student revising two subjects can
     * study them together without merging the files by hand.
     *
     * <p>Definitions ride along with the words: a user list that carries them should
     * still show them when it is combined with others.
     */
    @NonNull
    public static WordBank loadCombined(Context context, @NonNull Set<String> ids) {
        Context app = context.getApplicationContext();
        List<String> words = new ArrayList<>();
        Map<String, String> meanings = new HashMap<>();
        Map<String, String> categories = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (String id : ids) {
            WordListSource source = resolve(app, id);
            if (UserLists.isUserList(source.id)) {
                for (WordEntry e : UserLists.words(app, source.id)) {
                    if (seen.add(e.word)) {
                        words.add(e.word);
                        if (!e.definition.isEmpty()) {
                            meanings.put(e.word, e.definition);
                        }
                        if (!e.category.isEmpty()) {
                            categories.put(e.word, e.category);
                        }
                    }
                }
            } else {
                // A built-in theme is itself the category, so every word in it gets
                // the list's own name as its hint.
                String themeName = isCategory(source.id)
                        ? displayName(app, source) : null;
                for (String w : read(app, source)) {
                    if (seen.add(w)) {
                        words.add(w);
                        if (themeName != null) {
                            categories.put(w, themeName);
                        }
                    }
                }
            }
        }
        if (words.isEmpty()) {
            return load(app, ALL);
        }
        return new WordBank(words, meanings, categories);
    }

    /**
     * The selection as full entries rather than bare words, for flash cards.
     *
     * <p>Built-in lists have no definitions of their own, so each word carries the
     * list name as its category and the bundled dictionary fills in the meaning at
     * display time.
     */
    @NonNull
    public static List<WordEntry> entriesFor(Context context, @NonNull Set<String> ids) {
        Context app = context.getApplicationContext();
        List<WordEntry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : ids) {
            WordListSource source = resolve(app, id);
            if (UserLists.isUserList(source.id)) {
                for (WordEntry e : UserLists.words(app, source.id)) {
                    if (seen.add(e.word)) {
                        out.add(e);
                    }
                }
            } else {
                String theme = isCategory(source.id) ? displayName(app, source) : "";
                for (String w : read(app, source)) {
                    if (seen.add(w)) {
                        out.add(new WordEntry(w, "", theme));
                    }
                }
            }
        }
        return out;
    }

    /**
     * True when this source is a theme rather than a difficulty, and so has a name
     * worth showing the player while they guess.
     */
    public static boolean isCategory(@Nullable String id) {
        return id != null && id.startsWith("cat_");
    }

    /** The graded lists only, which is what "surprise me" draws from. */
    @NonNull
    public static List<WordListSource> graded() {
        return Collections.unmodifiableList(Arrays.asList(GRADED));
    }

    /**
     * Resolves a persisted id, falling back to the full list when the id names
     * something that no longer exists - a deleted import, or a list from a future
     * version the user has rolled back from.
     */
    @NonNull
    public static WordListSource resolve(Context context, @Nullable String id) {
        if (WordListSource.ID_RANDOM.equals(id)) {
            return GRADED[RANDOM.nextInt(GRADED.length)];
        }
        if (id != null) {
            for (WordListSource s : all(context)) {
                if (s.id.equals(id)) {
                    return s;
                }
            }
        }
        return ALL;
    }

    @NonNull
    public static String displayName(Context context, @NonNull WordListSource source) {
        return source.nameRes != 0
                ? context.getString(source.nameRes)
                : String.valueOf(source.customName);
    }

    // ---- loading --------------------------------------------------------------

    /**
     * Loads a source. Does real I/O and parses up to 40,000 lines, so it must not be
     * called on the main thread; {@link MainActivity} runs it on a background executor.
     */
    @NonNull
    public static WordBank load(Context context, @NonNull WordListSource source) {
        Context app = context.getApplicationContext();
        synchronized (WordLists.class) {
            List<String> cached = CACHE.get(source.id);
            if (cached != null) {
                return new WordBank(cached);
            }
        }
        List<String> words = read(app, source);
        if (words.isEmpty()) {
            Log.w(TAG, "Empty word list for " + source + "; falling back to the full list");
            words = read(app, ALL);
        }
        synchronized (WordLists.class) {
            CACHE.put(source.id, words);
        }
        return new WordBank(words);
    }

    private static List<String> read(Context app, WordListSource source) {
        if (source.file != null) {
            try (InputStream in = new FileInputStream(source.file)) {
                return parse(in);
            } catch (IOException e) {
                Log.e(TAG, "Could not read " + source.file, e);
                return Collections.emptyList();
            }
        }
        try (InputStream in = app.getResources().openRawResource(source.rawRes)) {
            return parse(in);
        } catch (IOException e) {
            // Bundled lists ship inside the APK, so this should be unreachable.
            Log.e(TAG, "Could not read bundled list " + source.id, e);
            return Collections.emptyList();
        }
    }

    /**
     * One entry per line.
     *
     * <p>Deliberately line-based rather than whitespace-based: the bundled list
     * contains multi-word entries such as "bird's eye", which a {@code Scanner.next()}
     * implementation would split into two separate words.
     */
    static List<String> parse(InputStream in) throws IOException {
        List<String> out = new ArrayList<>();
        BufferedReader reader =
                new BufferedReader(new InputStreamReader(in, Charset.forName("UTF-8")));
        String line;
        while ((line = reader.readLine()) != null) {
            String word = line.trim().toLowerCase();
            if (!word.isEmpty() && word.charAt(0) != '#') {
                out.add(word);
            }
        }
        return out;
    }

    // ---- import / reset -------------------------------------------------------

    /**
     * Copies the document at {@code uri} into app-private storage and makes it
     * available as a selectable list.
     *
     * @return the number of words imported
     * @throws IOException if the document cannot be read, is too large, or holds no words
     */
    public static int importFrom(Context context, Uri uri) throws IOException {
        Context app = context.getApplicationContext();
        File destination = customFile(app);
        File staging = new File(app.getFilesDir(), CUSTOM_FILE + ".tmp");

        try {
            long copied = 0;
            try (InputStream in = app.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(staging)) {
                if (in == null) {
                    throw new IOException("Could not open the selected file");
                }
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    copied += read;
                    if (copied > MAX_IMPORT_BYTES) {
                        throw new IOException("File is larger than 8 MB");
                    }
                    out.write(buffer, 0, read);
                }
            }

            // Validate before replacing the active list, so a bad file leaves the
            // previous one intact.
            int count;
            try (InputStream in = new FileInputStream(staging)) {
                count = parse(in).size();
            }
            if (count < MIN_WORDS) {
                throw new IOException("No words found in the selected file");
            }

            if (destination.exists() && !destination.delete()) {
                throw new IOException("Could not replace the existing word list");
            }
            if (!staging.renameTo(destination)) {
                throw new IOException("Could not save the imported word list");
            }

            Prefs.get(app).edit().putString(PREF_NAME, displayNameOf(app, uri)).apply();
            invalidate();
            return count;
        } finally {
            if (staging.exists() && !staging.delete()) {
                Log.w(TAG, "Could not clean up " + staging);
            }
        }
    }

    /** Removes the imported list, reverting to the lists bundled in the APK. */
    public static void clearCustom(Context context) {
        Context app = context.getApplicationContext();
        File custom = customFile(app);
        if (custom.exists() && !custom.delete()) {
            Log.w(TAG, "Could not delete " + custom);
        }
        Prefs.get(app).edit().remove(PREF_NAME).apply();
        invalidate();
    }

    public static boolean hasCustom(Context context) {
        return customFile(context.getApplicationContext()).exists();
    }

    /** Display name of the imported list, or null when none is installed. */
    @Nullable
    public static String customName(Context context) {
        return Prefs.get(context).getString(PREF_NAME, null);
    }

    private static void invalidate() {
        synchronized (WordLists.class) {
            CACHE.clear();
        }
    }

    private static File customFile(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), CUSTOM_FILE);
    }

    private static String displayNameOf(Context context, Uri uri) {
        ContentResolver resolver = context.getContentResolver();
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getString(0);
            }
        } catch (RuntimeException e) {
            // Some providers reject the projection; the name is cosmetic either way.
            Log.w(TAG, "Could not read the display name of " + uri, e);
        }
        String path = uri.getLastPathSegment();
        return path != null ? path : CUSTOM_FILE;
    }
}
