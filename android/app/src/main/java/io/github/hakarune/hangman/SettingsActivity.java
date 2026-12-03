// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Settings. Hosts a single {@link SettingsFragment}. */
public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Themes.activeStyle(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        SystemInsets.pad(findViewById(R.id.settings_container));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.settings_container, new SettingsFragment())
                    .commit();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public static class SettingsFragment extends PreferenceFragmentCompat
            implements SharedPreferences.OnSharedPreferenceChangeListener {

        /**
         * Applies a music change while the settings screen is still open.
         *
         * <p>Everything else here takes effect when the game is next drawn, but
         * music is already playing: turning it off and having it carry on until
         * you leave the screen reads as the switch not working.
         */
        @Override
        public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            if (Prefs.KEY_MUSIC.equals(key) || Prefs.KEY_MUSIC_VOLUME.equals(key)) {
                Music.resume(requireContext());
            }
        }

        @Override
        public void onResume() {
            super.onResume();
            SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
            if (prefs != null) {
                prefs.registerOnSharedPreferenceChangeListener(this);
            }
        }

        @Override
        public void onPause() {
            SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
            if (prefs != null) {
                prefs.unregisterOnSharedPreferenceChangeListener(this);
            }
            super.onPause();
        }

        @Override
        public void onCreatePreferences(@Nullable Bundle savedInstanceState,
                                        @Nullable String rootKey) {
            setPreferencesFromResource(R.xml.preferences, rootKey);

            // The difficulty entries are built at runtime rather than in XML, because
            // an imported list has to appear alongside the bundled ones.
            MultiSelectListPreference lists = findPreference(Prefs.KEY_LISTS);
            if (lists != null) {
                populateLists(lists);
            }
            // Speech is optional hardware. Rather than offer a switch that does
            // nothing, the whole group goes away when no engine is installed, and
            // says why instead of failing silently when the user looks for it.
            SwitchPreferenceCompat tts = findPreference("pref_tts");
            if (tts != null) {
                boolean available = Speech.isAvailable(requireContext());
                tts.setEnabled(available);
                if (!available) {
                    tts.setChecked(false);
                    tts.setSummary(R.string.settings_tts_unavailable);
                }
                SwitchPreferenceCompat auto = findPreference("pref_tts_auto");
                if (auto != null) {
                    auto.setEnabled(available);
                }
            }

            Preference manage = findPreference("pref_manage_lists");
            if (manage != null) {
                manage.setOnPreferenceClickListener(p -> {
                    startActivity(new Intent(requireContext(), ListsActivity.class));
                    return true;
                });
            }
        }

        /**
         * Entries are built at runtime: the user's own lists are not known until the
         * screen opens, and one of them may have been deleted since it was selected.
         */
        private void populateLists(MultiSelectListPreference pref) {
            List<WordListSource> sources = WordLists.all(requireContext());
            CharSequence[] labels = new CharSequence[sources.size()];
            CharSequence[] values = new CharSequence[sources.size()];
            Set<String> valid = new LinkedHashSet<>();
            for (int i = 0; i < sources.size(); i++) {
                labels[i] = WordLists.displayName(requireContext(), sources.get(i));
                values[i] = sources.get(i).id;
                valid.add(sources.get(i).id);
            }
            pref.setEntries(labels);
            pref.setEntryValues(values);

            Set<String> chosen = new LinkedHashSet<>(pref.getValues());
            chosen.retainAll(valid);
            if (chosen.isEmpty()) {
                chosen.add(WordLists.ID_ALL);
            }
            pref.setValues(chosen);
            pref.setSummaryProvider(p -> summarise(
                    ((MultiSelectListPreference) p).getValues()));
        }

        private CharSequence summarise(Set<String> ids) {
            if (ids.isEmpty()) {
                return getString(R.string.list_all);
            }
            List<String> names = new ArrayList<>();
            for (String id : ids) {
                names.add(WordLists.displayName(requireContext(),
                        WordLists.resolve(requireContext(), id)));
            }
            Collections.sort(names);
            return TextUtils.join(", ", names);
        }
    }
}
