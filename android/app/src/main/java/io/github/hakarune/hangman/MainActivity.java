// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The whole game, on one screen.
 *
 * <p>Input is an on-screen letter grid rather than a text field. That is what makes the
 * app usable with a TV remote's D-pad and on e-readers, whose soft keyboards are slow
 * enough to be unusable for one-character-at-a-time play.
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_IMPORT = 1;

    private static final String STATE_WORD = "word";
    private static final String STATE_GUESSES = "guesses";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private RobotView robot;
    private TextView categoryView;
    private Button hintButton;
    private View gameOverPanel;
    private TextView gameOverText;
    private TextView definitionView;
    private TextView wordView;
    private TextView wrongView;
    private TextView statusView;
    private GridLayout keyboard;

    private WordBank bank;
    private HangmanGame game;
    private final List<Button> keys = new ArrayList<>();

    /**
     * The fewest keys a round is played with.
     *
     * <p>A small word list has few distinct letters - ten short sight words come to
     * about fifteen - and with the guess count set high there were more guesses
     * allowed than letters to spend them on, so the round could not be lost. The
     * grid is padded with letters the list does not use, which puts the wrong
     * answers back.
     */
    private static final int MIN_KEYS = 21;

    /** Hints per round. One is enough to unstick a word without solving it. */
    private static final int HINTS_PER_ROUND = 1;
    private int hintsLeft;
    /** Guards the end-of-round reading, which render() can reach more than once. */
    private boolean spokenResult;

    private Themes appliedTheme;
    @Nullable private Speech speech;
    private Button speakButton;
    /** The settings the loaded bank reflects, so onResume can spot a change. */
    private String loadedDifficulty;
    private Set<String> loadedSources;
    private int loadedMaxLength = -1;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        appliedTheme = Themes.active(this);
        setTheme(Themes.activeStyle(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        SystemInsets.pad(findViewById(R.id.game_root));

        robot = findViewById(R.id.robot);
        categoryView = findViewById(R.id.category);
        speakButton = findViewById(R.id.speak);
        speakButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speakNow();
            }
        });
        if (Prefs.ttsEnabled(this)) {
            speech = new Speech(this, available ->
                    speakButton.setVisibility(available ? View.VISIBLE : View.GONE));
        } else {
            speakButton.setVisibility(View.GONE);
        }
        hintButton = findViewById(R.id.hint);
        // Same state list as the keys, so a spent hint reads as spent rather than
        // as a live button that happens to do nothing.
        hintButton.setTextColor(keyTextColours());
        hintButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                useHint();
            }
        });
        gameOverPanel = findViewById(R.id.game_over_panel);
        gameOverText = findViewById(R.id.game_over_text);
        definitionView = findViewById(R.id.definition);
        findViewById(R.id.retry).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newGame();
            }
        });
        wordView = findViewById(R.id.the_word);
        wrongView = findViewById(R.id.wrongletters);
        statusView = findViewById(R.id.status);
        keyboard = findViewById(R.id.keyboard);

        // Tapping the drawing starts a new game.
        robot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newGame();
            }
        });

        loadWords(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedTheme != Themes.active(this)) {
            // A theme change rebuilds every view, so the activity restarts rather
            // than trying to repaint a tree that was inflated against the old one.
            recreate();
            return;
        }
        // Coming back from settings with a different list or length cap selected
        // should take effect now rather than after the current round.
        Set<String> sources = Prefs.selectedSources(this);
        int maxLength = Prefs.maxWordLength(this);
        boolean changed = loadedMaxLength != maxLength
                || (loadedSources != null && !loadedSources.equals(sources));
        if (changed) {
            loadWords(null);
        }
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        if (speech != null) {
            speech.release();
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (game != null) {
            outState.putString(STATE_WORD, game.word());
            StringBuilder guesses = new StringBuilder();
            for (char c : game.guessedLetters()) {
                guesses.append(c);
            }
            outState.putString(STATE_GUESSES, guesses.toString());
        }
    }

    /**
     * Reads the selected word list off the main thread. The full list is ~40,000
     * lines, which the original implementation parsed synchronously during view
     * creation.
     */
    private void loadWords(@Nullable final Bundle savedInstanceState) {
        statusView.setText(R.string.loading);
        final Set<String> sources = Prefs.selectedSources(this);
        final int maxLength = Prefs.maxWordLength(this);
        io.execute(new Runnable() {
            @Override
            public void run() {
                // One selection or several: combining is the same code path, which is
                // what lets a student study two subjects as one set.
                WordBank loaded = WordLists.loadCombined(MainActivity.this, sources);

                // A length cap can exclude everything in a short list - "sight words,
                // at most 3 letters" matches almost nothing. Fall back to the uncapped
                // bank and say so rather than failing to start a game at all.
                final boolean capDropped;
                WordBank limited = loaded.withMaxLength(maxLength);
                if (limited.isEmpty()) {
                    capDropped = maxLength > 0;
                } else {
                    capDropped = false;
                    loaded = limited;
                }

                final WordBank finalBank = loaded;
                final List<Character> alphabet = finalBank.alphabet(minimumKeys());
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        bank = finalBank;
                        loadedSources = sources;
                        loadedDifficulty = sources.size() == 1
                                ? sources.iterator().next() : null;
                        loadedMaxLength = maxLength;
                        buildKeyboard(alphabet);
                        if (capDropped) {
                            toast(getString(R.string.length_cap_too_strict, maxLength));
                        }
                        restoreOrStart(savedInstanceState);
                    }
                });
            }
        });
    }

    private void restoreOrStart(@Nullable Bundle savedInstanceState) {
        String word = savedInstanceState == null
                ? null : savedInstanceState.getString(STATE_WORD);
        if (word == null || word.isEmpty()) {
            newGame();
            return;
        }
        game = new HangmanGame(word,
                GuessTier.active(this, String.valueOf(loadedDifficulty)).guesses);
        String guesses = savedInstanceState.getString(STATE_GUESSES, "");
        for (int i = 0; i < guesses.length(); i++) {
            game.guess(guesses.charAt(i));
        }
        render();
    }

    private void newGame() {
        if (bank == null || bank.isEmpty()) {
            return;
        }
        GuessTier tier = GuessTier.active(this, String.valueOf(loadedDifficulty));
        game = new HangmanGame(bank.randomWord(), tier.guesses);
        hintsLeft = Prefs.hintsEnabled(this) ? HINTS_PER_ROUND : 0;
        spokenResult = false;
        robot.setGallowsMode(Prefs.gallowsMode(this, tier));
        render();
        if (Prefs.ttsAuto(this) && speech != null) {
            speakNow();
        }
    }

    /**
     * Reveals a letter the player has not tried. Deliberately free: a hint that costs
     * a life helps nobody at the only moment anyone reaches for one.
     */
    private void useHint() {
        if (game == null || game.isOver() || hintsLeft <= 0) {
            return;
        }
        char revealed = game.revealLetter();
        if (revealed != 0) {
            hintsLeft--;
            render();
        }
    }

    // ---- the letter grid ------------------------------------------------------

    /**
     * How many keys the grid should have at the least, rounded up to whole rows.
     *
     * <p>{@link #MIN_KEYS} is the floor; rounding to a multiple of the column count
     * is what stops the last row trailing off part-filled. On a phone in portrait
     * that is seven columns, so three complete rows.
     */
    private int minimumKeys() {
        int columns = Math.max(1, getResources().getInteger(R.integer.keyboard_columns));
        return ((MIN_KEYS + columns - 1) / columns) * columns;
    }

    private void buildKeyboard(List<Character> alphabet) {
        keyboard.removeAllViews();
        keys.clear();
        keyboard.setColumnCount(getResources().getInteger(R.integer.keyboard_columns));

        int margin = getResources().getDimensionPixelSize(R.dimen.key_margin);
        ColorStateList keyText = keyTextColours();
        for (final char letter : alphabet) {
            // defStyleRes (the 4th argument, API 21+) is the only way to apply a widget
            // style to a view built in code; a ContextThemeWrapper would apply KeyButton
            // as a theme overlay and silently ignore android:background.
            Button key = new Button(this, null, 0, R.style.KeyButton);
            key.setTextColor(keyText);
            key.setText(String.valueOf(letter).toUpperCase());
            key.setContentDescription(getString(R.string.guess_letter,
                    String.valueOf(letter).toUpperCase()));
            key.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onGuess(letter);
                }
            });

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = GridLayout.LayoutParams.WRAP_CONTENT;
            // Columns are weighted so the keys share the width evenly. Rows are not:
            // a row weight makes the grid claim whatever vertical space is going, and
            // the keys grew to fill it. Pressing Hint showed this plainly - the hint
            // button hides itself once used, and the grid ate the freed height and
            // swelled until a single key filled the screen.
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1, 1f);
            params.rowSpec = GridLayout.spec(GridLayout.UNDEFINED);
            params.setGravity(Gravity.FILL_HORIZONTAL);
            params.setMargins(margin, margin, margin, margin);
            keyboard.addView(key, params);
            keys.add(key);
        }

        // Give the remote/D-pad somewhere sensible to land on a TV or e-reader.
        if (!keys.isEmpty()) {
            keys.get(0).requestFocus();
        }
    }

    /**
     * Letter colours for the unused and used states, read from the theme.
     *
     * <p>Built here rather than as a ColorStateList resource because a colour selector
     * can only reference {@code ?attr} from API 23, and this app supports 21.
     */
    private ColorStateList keyTextColours() {
        TypedArray a = obtainStyledAttributes(
                new int[]{R.attr.hangmanKeyText, R.attr.hangmanKeyTextUsed});
        try {
            int normal = a.getColor(0, 0xFF000000);
            int used = a.getColor(1, 0xFF888888);
            return new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_activated}, new int[]{}},
                    new int[]{used, normal});
        } finally {
            a.recycle();
        }
    }

    private void onGuess(char letter) {
        if (game == null || game.isOver()) {
            return;
        }
        game.guess(letter);
        render();
    }

    // ---- rendering ------------------------------------------------------------

    private void render() {
        if (game == null) {
            return;
        }
        // One part per wrong guess, so the robot finishes exactly as the round is lost.
        robot.setRevealed(game.errorCount());
        robot.setLost(game.state() == HangmanGame.State.LOST);
        wrongView.setText(game.wrongLetters().toUpperCase());

        boolean over = game.isOver();
        gameOverPanel.setVisibility(over ? View.VISIBLE : View.GONE);

        // A themed list is the only hint a classic round gives; show it while playing.
        // The word's own category if the list gives one - which works for a combined
        // set too, where no single list name would make sense. Falls back to the list
        // name only when a single user list is in play and the word has no category.
        categoryView.setVisibility(View.GONE);
        if (!over && Prefs.showCategory(this)) {
            showClue(game.word());
        }
        // Spent hints mark the button activated rather than hiding it, for the same
        // reason used keys are marked rather than disabled: on a D-pad, a view that
        // vanishes under the cursor throws focus somewhere unpredictable, and the
        // space it frees reflows everything below it. useHint ignores a spent press.
        hintButton.setVisibility(over ? View.GONE : View.VISIBLE);
        hintButton.setActivated(!(hintsLeft > 0 && game.hasHiddenLetter()));
        switch (game.state()) {
            case WON:
                wordView.setText(spaced(game.word()));
                gameOverText.setText(R.string.game_win);
                statusView.setText("");
                break;
            case LOST:
                // Reveal the answer, which is the whole point of losing.
                wordView.setText(spaced(game.word()));
                gameOverText.setText(getString(R.string.game_over_word,
                        game.word().toUpperCase()));
                statusView.setText("");
                break;
            default:
                wordView.setText(spaced(game.maskedWord()));
                statusView.setText(getString(R.string.guesses_left,
                        game.maxErrors() - game.errorCount()));
                break;
        }
        if (over) {
            findViewById(R.id.retry).requestFocus();
            if (Prefs.ttsAuto(this) && speech != null && !spokenResult) {
                spokenResult = true;
                speech.say(game.word());
            }
            if (Prefs.showDefinition(this)) {
                showDefinition(game.word());
            } else {
                definitionView.setVisibility(View.GONE);
            }
        } else {
            definitionView.setVisibility(View.GONE);
        }

        for (Button key : keys) {
            char letter = Character.toLowerCase(key.getText().charAt(0));
            // Used keys are marked activated rather than disabled: View.setEnabled(false)
            // also makes a view unfocusable, which would punch holes in D-pad traversal
            // as the game went on. Repeat guesses are already a no-op in HangmanGame.
            key.setActivated(game.alreadyGuessed(letter));
        }
    }

    /**
     * Shows the clue line. The lookup can touch the definitions file, which is ~6,000
     * lines on first use, so it happens off the main thread like the rest.
     */
    private void showClue(final String word) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                final String clue = currentClue();
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || game == null || game.isOver()
                                || !word.equals(game.word())
                                || clue == null || clue.isEmpty()) {
                            return;
                        }
                        categoryView.setText(clue);
                        categoryView.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    /**
     * Looks the word up and shows what it meant. Parsing the file is a background job
     * the first time, so the panel appears immediately and the definition fills in.
     */
    private void showDefinition(final String word) {
        definitionView.setVisibility(View.GONE);
        io.execute(new Runnable() {
            @Override
            public void run() {
                String own = bank == null ? null : bank.definitionOf(word);
                final String meaning = own != null && !own.isEmpty()
                        ? own : Definitions.of(MainActivity.this, word);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        // The round may have moved on while the file was being read.
                        if (isFinishing() || game == null || !game.isOver()
                                || !word.equals(game.word()) || meaning == null) {
                            return;
                        }
                        definitionView.setText(meaning);
                        definitionView.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    /**
     * Reads the useful thing for where the round is: the clue while playing, the
     * answer once it is over. Reading the masked word mid-game would give it away
     * letter by letter.
     */
    private void speakNow() {
        if (speech == null || game == null) {
            return;
        }
        if (game.isOver()) {
            speech.say(game.word());
            return;
        }
        io.execute(new Runnable() {
            @Override
            public void run() {
                final String clue = currentClue();
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && speech != null) {
                            speech.say(clue);
                        }
                    }
                });
            }
        });
    }

    /**
     * The clue shown and read while playing: the word's category if the list gives
     * one, otherwise its definition.
     *
     * <p>Falling back to the definition matters more than it looks. The default list
     * is the full dictionary, which carries no categories at all, so without this the
     * clue line was empty for most players and the speaker button had nothing to say.
     */
    @Nullable
    private String currentClue() {
        if (bank == null || game == null) {
            return null;
        }
        String category = bank.categoryOf(game.word());
        if (category != null && !category.isEmpty()) {
            return category;
        }
        String own = bank.definitionOf(game.word());
        if (own != null && !own.isEmpty()) {
            return own;
        }
        return Definitions.of(this, game.word());
    }

    /** Renders "cat" as "c a t" so the blanks are legible at a distance. */
    private static String spaced(String word) {
        StringBuilder sb = new StringBuilder(word.length() * 2);
        for (int i = 0; i < word.length(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(word.charAt(i)));
        }
        return sb.toString();
    }

    // ---- menu -----------------------------------------------------------------

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        Music.applyIcon(this, menu.findItem(R.id.action_music));
        menu.findItem(R.id.action_reset_wordlist).setVisible(WordLists.hasCustom(this));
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
        if (id == R.id.action_new_game) {
            newGame();
            return true;
        }
        if (id == R.id.action_word_lists) {
            ListPicker.show(this, () -> loadWords(null));
            return true;
        }
        if (id == R.id.action_flashcards) {
            startActivity(new Intent(this, FlashcardActivity.class));
            return true;
        }
        if (id == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        if (id == R.id.action_about) {
            startActivity(new Intent(this, AboutActivity.class));
            return true;
        }
        if (id == R.id.action_import_wordlist) {
            startImport();
            return true;
        }
        if (id == R.id.action_reset_wordlist) {
            WordLists.clearCustom(this);
            toast(getString(R.string.wordlist_reset));
            loadWords(null);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * Uses the Storage Access Framework. The original implementation read
     * {@code /sdcard/wordlist.dat} directly, which scoped storage made impossible from
     * Android 10 onward. Going through the picker needs no permission at all.
     */
    private void startImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // A .dat file usually resolves to application/octet-stream rather than text/*,
        // so the filter has to be broad or the user's own file is greyed out.
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"text/plain", "text/*", "application/octet-stream"});
        try {
            startActivityForResult(intent, REQUEST_IMPORT);
        } catch (android.content.ActivityNotFoundException e) {
            toast(getString(R.string.import_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        io.execute(new Runnable() {
            @Override
            public void run() {
                String message;
                boolean ok;
                try {
                    int count = WordLists.importFrom(MainActivity.this, uri);
                    message = getResources().getQuantityString(
                            R.plurals.wordlist_imported, count, count);
                    ok = true;
                } catch (Exception e) {
                    message = getString(R.string.wordlist_import_failed,
                            String.valueOf(e.getMessage()));
                    ok = false;
                }
                final String finalMessage = message;
                final boolean reload = ok;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        toast(finalMessage);
                        if (reload) {
                            // Select what was just imported; choosing it is almost
                            // certainly why the user imported it.
                            Prefs.get(MainActivity.this).edit()
                                    .putString(Prefs.KEY_DIFFICULTY, "imported").apply();
                            loadWords(null);
                        }
                    }
                });
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
