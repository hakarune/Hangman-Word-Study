// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RawRes;
import androidx.annotation.StringRes;

import java.io.File;

/**
 * One selectable word list: either a graded list bundled in the APK or, from
 * stage two onwards, a file the user created or imported.
 *
 * <p>The {@link #id} is what gets persisted in preferences, so it must stay stable
 * across releases even if the display name changes.
 */
public final class WordListSource {

    /** Chooses a different graded list for every round rather than a fixed one. */
    public static final String ID_RANDOM = "random";

    @NonNull public final String id;
    @StringRes public final int nameRes;
    /** Set for bundled lists; zero for user lists. */
    @RawRes public final int rawRes;
    /** Set for user lists; null for bundled ones. */
    @Nullable public final File file;
    /** User-supplied name, used when {@link #nameRes} is zero. */
    @Nullable public final String customName;

    static WordListSource bundled(@NonNull String id, @StringRes int nameRes,
                                  @RawRes int rawRes) {
        return new WordListSource(id, nameRes, rawRes, null, null);
    }

    static WordListSource userFile(@NonNull String id, @NonNull String name,
                                   @NonNull File file) {
        return new WordListSource(id, 0, 0, file, name);
    }

    private WordListSource(@NonNull String id, @StringRes int nameRes, @RawRes int rawRes,
                           @Nullable File file, @Nullable String customName) {
        this.id = id;
        this.nameRes = nameRes;
        this.rawRes = rawRes;
        this.file = file;
        this.customName = customName;
    }

    public boolean isBundled() {
        return file == null;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WordListSource && id.equals(((WordListSource) o).id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @NonNull
    @Override
    public String toString() {
        return "WordListSource[" + id + "]";
    }
}
