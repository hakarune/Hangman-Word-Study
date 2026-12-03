// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.os.Bundle;
import android.widget.Toast;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Flash cards over the same lists the game uses.
 *
 * <p>Hangman drills spelling; this drills recall, which is the other half of what a
 * study aid is for. It reads the same selection and the same {@link WordEntry} data,
 * so a list written once works in both.
 *
 * <p>Every control is a focusable button rather than a swipe, because the app has to
 * work from a TV remote and an e-reader's page keys.
 */
public class FlashcardActivity extends AppCompatActivity {

    private static final String STATE_INDEX = "index";
    private static final String STATE_FLIPPED = "flipped";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView frontView;
    private TextView backView;
    private TextView progressView;
    private Button flipButton;
    private Button directionButton;
    private Button speakButton;

    private List<WordEntry> cards = new ArrayList<>();
    private int index;
    private boolean flipped;
    @Nullable private Speech speech;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Themes.activeStyle(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flashcard);
        SystemInsets.pad(findViewById(R.id.flashcard_root));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        frontView = findViewById(R.id.card_front);
        backView = findViewById(R.id.card_back);
        progressView = findViewById(R.id.card_progress);
        flipButton = findViewById(R.id.card_flip);
        speakButton = findViewById(R.id.card_speak);
        directionButton = findViewById(R.id.card_direction);

        // Lay the card out inside the theme's frame. The window depends on which
        // artwork the theme loaded, so it arrives from the view rather than being
        // known here; posting the change keeps it out of the layout pass that
        // produced it.
        final View content = findViewById(R.id.card_content);
        SceneView scene = findViewById(R.id.card_scene);
        scene.setOnWindowChanged(window -> {
            final int left = window.left, top = window.top;
            final int right = scene.getWidth() - window.right;
            final int bottom = scene.getHeight() - window.bottom;
            content.post(() -> {
                ViewGroup.MarginLayoutParams lp =
                        (ViewGroup.MarginLayoutParams) content.getLayoutParams();
                lp.setMargins(left, top, right, bottom);
                content.setLayoutParams(lp);
            });
        });

        if (savedInstanceState != null) {
            index = savedInstanceState.getInt(STATE_INDEX, 0);
            flipped = savedInstanceState.getBoolean(STATE_FLIPPED, false);
        }

        flipButton.setOnClickListener(v -> {
            flipped = !flipped;
            render();
        });
        directionButton.setOnClickListener(v -> {
            Prefs.setFlashcardWordFirst(this, !Prefs.flashcardWordFirst(this));
            flipped = false;
            render();
        });
        findViewById(R.id.card_next).setOnClickListener(v -> move(1));
        findViewById(R.id.card_prev).setOnClickListener(v -> move(-1));
        speakButton.setOnClickListener(v -> speakCurrent());

        if (Prefs.ttsEnabled(this)) {
            speech = new Speech(this, available ->
                    speakButton.setVisibility(available ? View.VISIBLE : View.GONE));
        } else {
            speakButton.setVisibility(View.GONE);
        }
        load();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_INDEX, index);
        out.putBoolean(STATE_FLIPPED, flipped);
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        if (speech != null) {
            speech.release();
        }
        super.onDestroy();
    }

    private void load() {
        progressView.setText(R.string.loading);
        final Set<String> sources = Prefs.selectedSources(this);
        io.execute(() -> {
            final List<WordEntry> loaded = WordLists.entriesFor(FlashcardActivity.this, sources);
            main.post(() -> {
                if (isFinishing()) {
                    return;
                }
                cards = loaded;
                if (Prefs.flashcardShuffle(FlashcardActivity.this)) {
                    Collections.shuffle(cards);
                }
                if (index >= cards.size()) {
                    index = 0;
                }
                render();
            });
        });
    }

    private void move(int delta) {
        if (cards.isEmpty()) {
            return;
        }
        // Wrapping keeps a long drill going without anyone hunting for a reset.
        index = (index + delta + cards.size()) % cards.size();
        flipped = false;
        render();
        if (Prefs.ttsAuto(this)) {
            speakCurrent();
        }
    }

    private void render() {
        if (cards.isEmpty()) {
            frontView.setText(R.string.flashcards_empty);
            backView.setText("");
            progressView.setText("");
            flipButton.setEnabled(false);
            directionButton.setEnabled(false);
            return;
        }
        flipButton.setEnabled(true);
        directionButton.setEnabled(true);
        WordEntry card = cards.get(index);
        boolean wordFirst = Prefs.flashcardWordFirst(this);
        directionButton.setText(wordFirst
                ? R.string.card_direction_word : R.string.card_direction_meaning);
        String front = wordFirst ? card.word : backOf(card);
        String back = wordFirst ? backOf(card) : card.word;

        frontView.setText(front);
        backView.setText(flipped ? back : getString(R.string.card_tap_to_flip));
        flipButton.setText(flipped ? R.string.card_hide : R.string.card_show);
        progressView.setText(getString(R.string.card_progress, index + 1, cards.size()));
    }

    /** The side that is not the word: its definition, or its category as a fallback. */
    private String backOf(WordEntry card) {
        if (!card.definition.isEmpty()) {
            return card.definition;
        }
        if (!card.category.isEmpty()) {
            return card.category;
        }
        String fromDictionary = Definitions.of(this, card.word);
        return fromDictionary != null ? fromDictionary : getString(R.string.card_no_back);
    }

    private void speakCurrent() {
        if (speech == null || cards.isEmpty()) {
            return;
        }
        WordEntry card = cards.get(index);
        boolean wordFirst = Prefs.flashcardWordFirst(this);
        // Reads what is actually on screen, so pressing it twice after a flip reads
        // both sides rather than repeating one.
        String visible = flipped
                ? (wordFirst ? backOf(card) : card.word)
                : (wordFirst ? card.word : backOf(card));
        speech.say(visible);
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.menu_flashcard, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        Music.applyIcon(this, menu.findItem(R.id.action_music));
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_music) {
            Music.toggle(this);
            invalidateOptionsMenu();
            return true;
        }
        if (id == R.id.action_theme) {
            Themes next = Themes.cycle(this);
            Toast.makeText(this, getString(R.string.theme_switched,
                    getString(next.label)), Toast.LENGTH_SHORT).show();
            recreate();
            return true;
        }
        if (id == android.R.id.home) {
            finish();
            return true;
        }
        if (id == R.id.action_word_lists) {
            ListPicker.show(this, () -> {
                index = 0;
                load();
            });
            return true;
        }
        if (id == R.id.action_settings) {
            startActivity(new android.content.Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Settings may have changed the selection or the card direction.
        render();
    }
}
