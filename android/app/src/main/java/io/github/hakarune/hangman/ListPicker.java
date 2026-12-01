// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;

import androidx.annotation.NonNull;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A multi-choice dialog for picking which word lists to study.
 *
 * <p>Choosing what you are practising is the most frequent decision in the app, and
 * burying it in Settings made it the slowest. This puts the same preference one tap
 * from the game and from the flash cards.
 */
final class ListPicker {

    interface OnChosen {
        void onListsChosen();
    }

    private ListPicker() {
    }

    static void show(@NonNull final Activity activity, @NonNull final OnChosen callback) {
        final List<WordListSource> sources = WordLists.all(activity);
        final CharSequence[] labels = new CharSequence[sources.size()];
        final boolean[] checked = new boolean[sources.size()];
        Set<String> selected = Prefs.selectedSources(activity);
        for (int i = 0; i < sources.size(); i++) {
            labels[i] = WordLists.displayName(activity, sources.get(i));
            checked[i] = selected.contains(sources.get(i).id);
        }

        new AlertDialog.Builder(activity)
                .setTitle(R.string.settings_lists)
                .setMultiChoiceItems(labels, checked,
                        (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.action_save, (DialogInterface d, int w) -> {
                    Set<String> chosen = new LinkedHashSet<>();
                    for (int i = 0; i < sources.size(); i++) {
                        if (checked[i]) {
                            chosen.add(sources.get(i).id);
                        }
                    }
                    // Selecting nothing would leave no words to draw from, so an
                    // empty choice falls back rather than breaking the next round.
                    if (chosen.isEmpty()) {
                        chosen.add(WordLists.ID_ALL);
                    }
                    Prefs.setSelectedSources(activity, chosen);
                    callback.onListsChosen();
                })
                .show();
    }
}
