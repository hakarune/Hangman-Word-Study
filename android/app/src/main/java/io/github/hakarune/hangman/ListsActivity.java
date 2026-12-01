// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * Manage the user's own word lists: create, import, rename, export, delete.
 *
 * <p>Built-in lists are deliberately absent. They live in the APK and an update
 * replaces them wholesale, so letting anyone edit one would silently discard their
 * work at the next install. Editing a built-in instead offers to copy it into a new
 * list, which is the thing the user actually wanted and which survives updates.
 */
public class ListsActivity extends AppCompatActivity {

    private static final int REQUEST_IMPORT = 10;
    private static final int REQUEST_EXPORT = 11;

    private ListView listView;
    private TextView empty;
    private List<UserLists.Info> lists = new ArrayList<>();
    @Nullable private String pendingExportId;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Prefs.einkEnabled(this) ? R.style.Theme_HangmanEink : R.style.Theme_Hangman);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lists);
        SystemInsets.pad(findViewById(R.id.lists_root));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        listView = findViewById(R.id.lists);
        empty = findViewById(R.id.lists_empty);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int position, long id) {
                openList(lists.get(position));
            }
        });
        findViewById(R.id.new_list).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                promptNewList();
            }
        });
        findViewById(R.id.format_help).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFormatHelp();
            }
        });
        findViewById(R.id.import_list).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startImport();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        lists = UserLists.all(this);
        List<String> labels = new ArrayList<>();
        for (UserLists.Info i : lists) {
            labels.add(getResources().getQuantityString(
                    R.plurals.list_summary, i.size, i.name, i.size));
        }
        listView.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, labels));
        empty.setVisibility(lists.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openList(UserLists.Info info) {
        startActivity(new Intent(this, ListEditorActivity.class)
                .putExtra(ListEditorActivity.EXTRA_ID, info.id));
    }

    /** The file-format reference, kept where someone about to import will look. */
    private void showFormatHelp() {
        TextView body = new TextView(this);
        int pad = Math.round(getResources().getDisplayMetrics().density * 20);
        body.setPadding(pad, pad, pad, pad);
        body.setTextIsSelectable(true);
        body.setText(androidx.core.text.HtmlCompat.fromHtml(
                getString(R.string.format_help_body),
                androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(body);
        new AlertDialog.Builder(this)
                .setTitle(R.string.settings_format_help)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void promptNewList() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(R.string.list_name_hint);
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_new_list)
                .setView(input)
                .setPositiveButton(R.string.action_create, (d, w) -> {
                    String name = UserLists.sanitiseName(input.getText().toString());
                    try {
                        String id = UserLists.save(this, null, name,
                                new ArrayList<WordEntry>());
                        startActivity(new Intent(this, ListEditorActivity.class)
                                .putExtra(ListEditorActivity.EXTRA_ID, id));
                    } catch (Exception e) {
                        toast(getString(R.string.list_save_failed,
                                String.valueOf(e.getMessage())));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void startImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // .csv and .txt often resolve to octet-stream, so the filter has to be broad
        // or the user's own file is greyed out in the picker.
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"text/plain", "text/csv", "text/comma-separated-values",
                        "text/*", "application/octet-stream"});
        try {
            startActivityForResult(intent, REQUEST_IMPORT);
        } catch (android.content.ActivityNotFoundException e) {
            toast(getString(R.string.import_no_picker));
        }
    }

    /** Called by the editor's overflow; kept here so export owns one request code. */
    void startExport(UserLists.Info info) {
        pendingExportId = info.id;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, info.name + ".csv");
        try {
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (android.content.ActivityNotFoundException e) {
            toast(getString(R.string.import_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        try {
            if (requestCode == REQUEST_IMPORT) {
                String id = UserLists.importFrom(this, uri);
                List<WordEntry> words = UserLists.words(this, id);
                toast(getResources().getQuantityString(
                        R.plurals.wordlist_imported, words.size(), words.size()));
                refresh();
            } else if (requestCode == REQUEST_EXPORT && pendingExportId != null) {
                UserLists.exportTo(this, pendingExportId, uri);
                toast(getString(R.string.list_exported));
            }
        } catch (Exception e) {
            toast(getString(R.string.wordlist_import_failed, String.valueOf(e.getMessage())));
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
