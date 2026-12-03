// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/** An immutable set of candidate words, with the picking logic over it. */
public final class WordBank {

    private final List<String> words;
    private final Map<String, String> meanings;
    private final Map<String, String> categories;
    private final Random random = new Random();

    WordBank(@NonNull List<String> words) {
        this(words, Collections.<String, String>emptyMap(),
                Collections.<String, String>emptyMap());
    }

    WordBank(@NonNull List<String> words, @NonNull Map<String, String> meanings) {
        this(words, meanings, Collections.<String, String>emptyMap());
    }

    /**
     * @param meanings definitions supplied by the list itself. A user list can carry
     *                 its own, which matters for subject vocabulary no general
     *                 dictionary would cover.
     */
    WordBank(@NonNull List<String> words, @NonNull Map<String, String> meanings,
             @NonNull Map<String, String> categories) {
        this.words = Collections.unmodifiableList(words);
        this.meanings = Collections.unmodifiableMap(meanings);
        this.categories = Collections.unmodifiableMap(categories);
    }

    /** The list's own category for a word, or null. Shown as the in-play hint. */
    @Nullable
    public String categoryOf(@Nullable String word) {
        return word == null ? null : categories.get(word.toLowerCase());
    }

    /** The list's own definition for a word, or null if it has none. */
    @Nullable
    public String definitionOf(@Nullable String word) {
        return word == null ? null : meanings.get(word.toLowerCase());
    }

    public String randomWord() {
        return words.get(random.nextInt(words.size()));
    }

    public int size() {
        return words.size();
    }

    public boolean isEmpty() {
        return words.isEmpty();
    }

    /**
     * A view of this bank containing only words of at most {@code maxLength}
     * letters, or this bank unchanged when {@code maxLength} is zero or negative.
     *
     * <p>Returns an empty bank rather than throwing when nothing matches; callers
     * must check, because picking from an empty bank would otherwise blow up inside
     * {@link Random#nextInt(int)}.
     */
    @NonNull
    public WordBank withMaxLength(int maxLength) {
        if (maxLength <= 0) {
            return this;
        }
        List<String> kept = new ArrayList<>();
        for (String w : words) {
            if (w.length() <= maxLength) {
                kept.add(w);
            }
        }
        return new WordBank(kept, meanings, categories);
    }

    /**
     * English letters in rough order of use, for padding out a small key set.
     * Frequency order rather than alphabetical so the spare keys are letters
     * somebody might actually try - a row of q, x and z is no decoy at all.
     */
    private static final String FILLER = "etaoinshrdlcumwfgypbvkjxqz";

    /**
     * The distinct guessable letters across the whole bank, sorted, padded out to
     * at least {@code minimum} keys.
     *
     * <p>Derived from the data rather than hardcoded to a-z so that an imported list
     * in another language gets keys for its own alphabet, accents included. That
     * alone left too few keys to play against: a small custom list of ten short
     * words contains about fifteen distinct letters, so at the higher guess
     * settings there were more guesses allowed than letters to spend them on and
     * losing was impossible. Padding with letters the bank does not use restores
     * the wrong answers a guessing game needs.
     *
     * <p>Only padded for Latin script. A Cyrillic or kana list gets exactly the
     * letters it uses, because a-z would be nonsense beside them and the right
     * filler for those scripts is not something to guess at.
     */
    @NonNull
    public List<Character> alphabet(int minimum) {
        Set<Character> letters = new TreeSet<>();
        for (String word : words) {
            for (int i = 0; i < word.length(); i++) {
                char c = word.charAt(i);
                if (Character.isLowerCase(c)) {
                    letters.add(c);
                }
            }
        }
        if (letters.isEmpty()) {
            // A bank of nothing but punctuation would leave an unusable keyboard.
            for (char c = 'a'; c <= 'z'; c++) {
                letters.add(c);
            }
        }
        boolean latin = true;
        for (char c : letters) {
            if (c < 'a' || c > 'z') {
                latin = false;
                break;
            }
        }
        if (latin) {
            for (int i = 0; i < FILLER.length() && letters.size() < minimum; i++) {
                letters.add(FILLER.charAt(i));
            }
        }
        return new ArrayList<>(letters);
    }

    /** The letters the bank actually uses, with no padding. */
    @NonNull
    public List<Character> alphabet() {
        return alphabet(0);
    }

    @Nullable
    public String firstWord() {
        return words.isEmpty() ? null : words.get(0);
    }
}
