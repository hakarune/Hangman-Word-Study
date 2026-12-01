// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import androidx.annotation.NonNull;

/** One row of a word list: the word, and whatever else the list knows about it. */
public final class WordEntry {

    @NonNull public final String word;
    /** What it means. Empty when the list does not say. */
    @NonNull public final String definition;
    /** What kind of thing it is, shown as the in-play hint. Empty when unset. */
    @NonNull public final String category;

    public WordEntry(@NonNull String word, @NonNull String definition,
                     @NonNull String category) {
        this.word = word;
        this.definition = definition;
        this.category = category;
    }

    public WordEntry(@NonNull String word) {
        this(word, "", "");
    }

    /** A copy with any field the other entry fills in and this one leaves blank. */
    @NonNull
    WordEntry mergedWith(@NonNull WordEntry other) {
        return new WordEntry(word,
                definition.isEmpty() ? other.definition : definition,
                category.isEmpty() ? other.category : category);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof WordEntry)) {
            return false;
        }
        WordEntry e = (WordEntry) o;
        return word.equals(e.word) && definition.equals(e.definition)
                && category.equals(e.category);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * word.hashCode() + definition.hashCode()) + category.hashCode();
    }

    @NonNull
    @Override
    public String toString() {
        return "WordEntry[" + word + "]";
    }
}
