// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

/** Add, edit and remove the words in one user list. */
public class ListEditorActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "list_id";
    private static final int REQUEST_EXPORT = 20;

    private String id;
    private String name;
    private final List<WordEntry> words = new ArrayList<>();
    private ListView listView;
    private EditText input;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Prefs.einkEnabled(this) ? R.style.Theme_HangmanEink : R.style.Theme_Hangman);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list_editor);
        SystemInsets.pad(findViewById(R.id.editor_root));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        id = getIntent().getStringExtra(EXTRA_ID);
        UserLists.Info info = UserLists.find(this, id);
        if (info == null) {
            finish();
            return;
        }
        name = info.name;
        setTitle(name);
        words.addAll(UserLists.words(this, id));

        listView = findViewById(R.id.words);
        input = findViewById(R.id.word_input);
        findViewById(R.id.add_word).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addTyped();
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int position, long rowId) {
                editAt(position);
            }
        });
        refresh();
    }

    private void refresh() {
        List<String> labels = new ArrayList<>();
        for (WordEntry e : words) {
            StringBuilder b = new StringBuilder(e.word);
            if (!e.category.isEmpty()) {
                b.append("  (").append(e.category).append(')');
            }
            if (!e.definition.isEmpty()) {
                b.append(" — ").append(e.definition);
            }
            labels.add(b.toString());
        }
        listView.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, labels));
        findViewById(R.id.words_empty).setVisibility(words.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /**
     * Accepts the same shapes the file importer does, so pasting a comma-separated
     * line or a "word, definition" pair into the box behaves the way the user expects
     * rather than becoming one absurd word.
     */
    private void addTyped() {
        List<WordEntry> parsed = ListParser.parse(input.getText().toString());
        if (parsed.isEmpty()) {
            return;
        }
        for (WordEntry fresh : parsed) {
            int at = indexOf(fresh.word);
            if (at < 0) {
                words.add(fresh);
            } else {
                words.set(at, words.get(at).mergedWith(fresh));
            }
        }
        input.setText("");
        persist();
        refresh();
    }

    private int indexOf(String word) {
        for (int i = 0; i < words.size(); i++) {
            if (words.get(i).word.equals(word)) {
                return i;
            }
        }
        return -1;
    }

    private void editAt(final int position) {
        if (position < 0 || position >= words.size()) {
            return;
        }
        final WordEntry entry = words.get(position);
        View form = getLayoutInflater().inflate(R.layout.dialog_edit_word, null);
        final EditText cat = form.findViewById(R.id.edit_category);
        final EditText def = form.findViewById(R.id.edit_definition);
        cat.setText(entry.category);
        def.setText(entry.definition);
        new AlertDialog.Builder(this)
                .setTitle(entry.word)
                .setView(form)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    words.set(position, new WordEntry(entry.word,
                            def.getText().toString().replace("\n", " ").trim(),
                            cat.getText().toString().replace("\n", " ").trim()));
                    persist();
                    refresh();
                })
                .setNeutralButton(R.string.action_delete_word, (d, w) -> {
                    words.remove(position);
                    persist();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void persist() {
        try {
            UserLists.save(this, id, name, words);
        } catch (Exception e) {
            toast(getString(R.string.list_save_failed, String.valueOf(e.getMessage())));
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_list_editor, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == android.R.id.home) {
            finish();
            return true;
        }
        if (itemId == R.id.action_rename_list) {
            promptRename();
            return true;
        }
        if (itemId == R.id.action_export_list) {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_TITLE, name + ".csv");
            try {
                startActivityForResult(intent, REQUEST_EXPORT);
            } catch (android.content.ActivityNotFoundException e) {
                toast(getString(R.string.import_no_picker));
            }
            return true;
        }
        if (itemId == R.id.action_delete_list) {
            confirmDelete();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void promptRename() {
        final EditText field = new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setText(name);
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_rename_list)
                .setView(field)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    name = UserLists.sanitiseName(field.getText().toString());
                    setTitle(name);
                    persist();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * Deleting a list destroys work that only exists here, so it asks twice: once for
     * the intent, and once with the list's name typed back. Nothing else in the app
     * is irreversible, and this is.
     */
    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete_list_title, name))
                .setMessage(getResources().getQuantityString(
                        R.plurals.delete_list_message, words.size(), words.size()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.action_continue, (d, w) -> confirmDeleteTyped())
                .show();
    }

    private void confirmDeleteTyped() {
        final EditText field = new EditText(this);
        field.setHint(name);
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_list_confirm_title)
                .setMessage(getString(R.string.delete_list_confirm_message, name))
                .setView(field)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.action_delete_list, (d, w) -> {
                    if (!field.getText().toString().trim().equalsIgnoreCase(name)) {
                        toast(getString(R.string.delete_list_mismatch));
                        return;
                    }
                    if (UserLists.delete(this, id)) {
                        Prefs.forgetSource(this, "user:" + id);
                        finish();
                    } else {
                        toast(getString(R.string.list_save_failed, ""));
                    }
                })
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EXPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            try {
                UserLists.exportTo(this, id, data.getData());
                toast(getString(R.string.list_exported));
            } catch (Exception e) {
                toast(getString(R.string.wordlist_import_failed,
                        String.valueOf(e.getMessage())));
            }
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
