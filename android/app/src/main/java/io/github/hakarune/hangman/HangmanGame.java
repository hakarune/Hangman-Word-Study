// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The rules of hangman, with no dependency on Android.
 *
 * <p>Keeping this class free of framework imports is deliberate: it means the rules
 * can be exercised by plain JVM unit tests in milliseconds, with no emulator.
 *
 * <p>A word may contain characters that are not lowercase letters - the bundled list
 * has entries with apostrophes, and user-supplied lists may contain spaces. Those
 * characters are revealed from the start and are never guessable, which matches the
 * behaviour of the original implementation.
 */
public final class HangmanGame {

    /** Wrong guesses allowed when the caller does not say. The traditional game. */
    public static final int DEFAULT_MAX_ERRORS = 6;

    public enum State { PLAYING, WON, LOST }

    private final String word;
    private final int maxErrors;
    private final Set<Character> guessed = new LinkedHashSet<>();
    private int errors;

    public HangmanGame(String word) {
        this(word, DEFAULT_MAX_ERRORS);
    }

    /**
     * @param maxErrors wrong guesses allowed before the round is lost. Varying this is
     *                  how the difficulty tiers work: more guesses means more of the
     *                  robot gets built before you run out.
     */
    public HangmanGame(String word, int maxErrors) {
        if (word == null || word.isEmpty()) {
            throw new IllegalArgumentException("word must be non-empty");
        }
        if (maxErrors < 1) {
            throw new IllegalArgumentException("maxErrors must be at least 1");
        }
        this.word = word.toLowerCase();
        this.maxErrors = maxErrors;
    }

    /** Wrong guesses this round allows. */
    public int maxErrors() {
        return maxErrors;
    }

    /** The word being guessed, in lowercase. */
    public String word() {
        return word;
    }

    /**
     * Applies a guess.
     *
     * <p>Repeated guesses and guesses made after the game is over are ignored rather
     * than penalised, so a mis-tap on an already-used key cannot cost a life.
     *
     * @return true if the letter appears in the word
     */
    public boolean guess(char letter) {
        char c = Character.toLowerCase(letter);
        if (isOver() || guessed.contains(c)) {
            return word.indexOf(c) >= 0;
        }
        guessed.add(c);
        if (word.indexOf(c) >= 0) {
            return true;
        }
        if (errors < maxErrors) {
            errors++;
        }
        return false;
    }

    /**
     * Reveals one letter the player has not tried, as if they had guessed it. Costs
     * nothing: a hint that spends a life is no help to someone who is stuck, which is
     * the only time anyone presses it.
     *
     * @return the letter revealed, or 0 when the game is over or nothing is left
     */
    public char revealLetter() {
        if (isOver()) {
            return 0;
        }
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (isGuessable(c) && !guessed.contains(c)) {
                guessed.add(c);
                return c;
            }
        }
        return 0;
    }

    /** True when at least one guessable letter is still hidden. */
    public boolean hasHiddenLetter() {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (isGuessable(c) && !guessed.contains(c)) {
                return true;
            }
        }
        return false;
    }

    public boolean alreadyGuessed(char letter) {
        return guessed.contains(Character.toLowerCase(letter));
    }

    /** Letters guessed that are not in the word, in the order they were guessed. */
    public String wrongLetters() {
        StringBuilder sb = new StringBuilder();
        for (char c : guessed) {
            if (word.indexOf(c) < 0) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * The word with unguessed letters replaced by underscores. Characters that are not
     * lowercase letters are always shown. No display spacing is applied here - that is
     * the UI's job.
     */
    public String maskedWord() {
        StringBuilder sb = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            sb.append(!isGuessable(c) || guessed.contains(c) ? c : '_');
        }
        return sb.toString();
    }

    public int errorCount() {
        return errors;
    }

    public State state() {
        if (isSolved()) {
            return State.WON;
        }
        return errors >= maxErrors ? State.LOST : State.PLAYING;
    }

    public boolean isOver() {
        return state() != State.PLAYING;
    }

    /** Unmodifiable view of every letter guessed so far, in guess order. */
    public Set<Character> guessedLetters() {
        return Collections.unmodifiableSet(guessed);
    }

    private boolean isSolved() {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (isGuessable(c) && !guessed.contains(c)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Any letter has to be guessed; anything else is shown from the start.
     *
     * <p>Deliberately not {@code isLowerCase}: Japanese kana, Han characters and
     * Hangul are letters with no concept of case, so a case test reported them as
     * punctuation and revealed them for free - an unguessable word. Accented Latin
     * and Cyrillic worked either way; these scripts did not.
     *
     * <p>Digits stay excluded. A list with "covid-19" in it should not ask anyone to
     * guess a 9.
     */
    private static boolean isGuessable(char c) {
        return Character.isLetter(c);
    }
}
